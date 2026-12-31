package io.github.abhijithreji.outflow.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.abhijithreji.outflow.core.time.DateProvider
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.data.local.DatabaseOpenState
import io.github.abhijithreji.outflow.data.local.OutflowDatabaseHolder
import io.github.abhijithreji.outflow.domain.accounting.MonthlySummaryCalculator
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.FontScaleOption
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.model.ThemeMode
import io.github.abhijithreji.outflow.domain.repository.CategoryRepository
import io.github.abhijithreji.outflow.domain.repository.SalaryRepository
import io.github.abhijithreji.outflow.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AppStartupState {
    data object Loading : AppStartupState
    data class RecoveryRequired(val reason: String) : AppStartupState
    data object Ready : AppStartupState
}

data class AppRootUiState(
    val startupState: AppStartupState = AppStartupState.Loading,
    val settings: PortableSettings = PortableSettings(),
    val selectedMonth: MonthKey,
    val salaries: List<MonthlySalary> = emptyList(),
    val categories: List<Category> = emptyList(),
) {
    val selectedSalaryPaise: Long?
        get() = MonthlySummaryCalculator.resolveSalaryPaise(selectedMonth, salaries)

    val activeCategoryCount: Int
        get() = categories.count { !it.isArchived }
}

@HiltViewModel
class AppRootViewModel @Inject constructor(
    private val databaseHolder: OutflowDatabaseHolder,
    private val settingsRepository: SettingsRepository,
    private val salaryRepository: SalaryRepository,
    private val categoryRepository: CategoryRepository,
    dateProvider: DateProvider,
) : ViewModel() {

    private val initialMonth = MonthKey.fromDate(dateProvider.today())
    private val _selectedMonth = MutableStateFlow(initialMonth)
    private val _uiState = MutableStateFlow(AppRootUiState(selectedMonth = initialMonth))
    val uiState: StateFlow<AppRootUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            when (val openState = databaseHolder.open()) {
                is DatabaseOpenState.RecoveryRequired -> {
                    _uiState.update {
                        it.copy(startupState = AppStartupState.RecoveryRequired(openState.reason))
                    }
                }
                is DatabaseOpenState.Ready -> {
                    salaryRepository.ensureInitialized(initialMonth)
                    _uiState.update { it.copy(startupState = AppStartupState.Ready) }
                    combine(
                        settingsRepository.observe(),
                        salaryRepository.observeAll(),
                        categoryRepository.observeAll(),
                        _selectedMonth,
                    ) { settings, salaries, categories, month ->
                        AppRootUiState(
                            startupState = AppStartupState.Ready,
                            settings = settings,
                            selectedMonth = month,
                            salaries = salaries,
                            categories = categories,
                        )
                    }.collect { combined ->
                        _uiState.value = combined
                    }
                }
            }
        }
    }

    fun selectPreviousMonth() {
        changeMonth(_selectedMonth.value.previous())
    }

    fun selectNextMonth() {
        changeMonth(_selectedMonth.value.next())
    }

    private fun changeMonth(month: MonthKey) {
        _selectedMonth.value = month
        if (_uiState.value.startupState is AppStartupState.Ready) {
            viewModelScope.launch {
                salaryRepository.ensureInitialized(month)
            }
        }
    }

    fun setSalaryForSelectedMonth(amountPaise: Long) {
        val month = _selectedMonth.value
        viewModelScope.launch {
            salaryRepository.setSalary(month, amountPaise)
        }
    }

    fun completeOnboarding(initialSalaryPaise: Long?) {
        val month = _selectedMonth.value
        viewModelScope.launch {
            if (initialSalaryPaise != null) {
                salaryRepository.setSalary(month, initialSalaryPaise)
            }
            settingsRepository.update { it.copy(onboardingCompleted = true) }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.update { it.copy(themeMode = mode) } }
    }

    fun setFontScale(scale: FontScaleOption) {
        viewModelScope.launch { settingsRepository.update { it.copy(fontScale = scale) } }
    }

    fun setShowMalayalamLabels(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(showMalayalamLabels = enabled) } }
    }

    fun setScreenshotBlockingEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(screenshotBlockingEnabled = enabled) } }
    }
}
