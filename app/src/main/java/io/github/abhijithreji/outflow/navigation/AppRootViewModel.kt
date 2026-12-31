package io.github.abhijithreji.outflow.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.abhijithreji.outflow.core.time.DateProvider
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.data.local.DatabaseOpenState
import io.github.abhijithreji.outflow.data.local.OutflowDatabaseHolder
import io.github.abhijithreji.outflow.data.reminder.ReminderScheduler
import io.github.abhijithreji.outflow.domain.accounting.MonthlySummary
import io.github.abhijithreji.outflow.domain.accounting.MonthlySummaryCalculator
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.FontScaleOption
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.model.ThemeMode
import io.github.abhijithreji.outflow.domain.repository.CategoryRepository
import io.github.abhijithreji.outflow.domain.repository.CategoryWriteResult
import io.github.abhijithreji.outflow.domain.repository.CommitmentRepository
import io.github.abhijithreji.outflow.domain.repository.CommitmentWriteResult
import io.github.abhijithreji.outflow.domain.repository.ExpenseRepository
import io.github.abhijithreji.outflow.domain.repository.ExpenseWriteResult
import io.github.abhijithreji.outflow.domain.repository.LinkedPaymentUndoToken
import io.github.abhijithreji.outflow.domain.repository.LinkedPaymentWriteResult
import io.github.abhijithreji.outflow.domain.repository.SalaryRepository
import io.github.abhijithreji.outflow.domain.repository.SettingsRepository
import io.github.abhijithreji.outflow.domain.schedule.GoldLoanEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

sealed interface AppStartupState {
    data object Loading : AppStartupState
    data class RecoveryRequired(val reason: String) : AppStartupState
    data object Ready : AppStartupState
}

data class HomeDueItem(
    val template: CommitmentTemplate,
    val payment: ScheduledPayment,
)

data class AppRootUiState(
    val startupState: AppStartupState = AppStartupState.Loading,
    val settings: PortableSettings = PortableSettings(),
    val selectedMonth: MonthKey,
    val salaries: List<MonthlySalary> = emptyList(),
    val categories: List<Category> = emptyList(),
    val monthEntries: List<ExpenseEntry> = emptyList(),
    val allEntries: List<ExpenseEntry> = emptyList(),
    val templates: List<CommitmentTemplate> = emptyList(),
    val allPayments: List<ScheduledPayment> = emptyList(),
    val upcomingDuesInMonth: List<HomeDueItem> = emptyList(),
    val earlierOverdueDues: List<HomeDueItem> = emptyList(),
    val linkedExpenseIds: Set<Long> = emptySet(),
    val selectedSalaryPaise: Long? = null,
    val activeCategoryCount: Int = 0,
    val monthlySummary: MonthlySummary = MonthlySummaryCalculator.calculate(
        month = selectedMonth,
        salaryPaise = null,
        entries = emptyList(),
        categoriesById = emptyMap(),
    ),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AppRootViewModel @Inject constructor(
    private val databaseHolder: OutflowDatabaseHolder,
    private val settingsRepository: SettingsRepository,
    private val salaryRepository: SalaryRepository,
    private val categoryRepository: CategoryRepository,
    private val expenseRepository: ExpenseRepository,
    private val commitmentRepository: CommitmentRepository,
    private val reminderScheduler: ReminderScheduler,
    private val dateProvider: DateProvider,
) : ViewModel() {

    private val initialMonth = MonthKey.fromDate(dateProvider.today())
    private val _selectedMonth = MutableStateFlow(initialMonth)
    private val _uiState = MutableStateFlow(AppRootUiState(selectedMonth = initialMonth))
    val uiState: StateFlow<AppRootUiState> = _uiState.asStateFlow()
    private var observeJob: Job? = null
    private var lastReminderSyncState: Boolean? = null

    init {
        startStartupAndObserve()
    }

    fun startStartupAndObserve() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            when (val openState = databaseHolder.open()) {
                is DatabaseOpenState.RecoveryRequired -> {
                    _uiState.update {
                        it.copy(startupState = AppStartupState.RecoveryRequired(openState.reason))
                    }
                }
                is DatabaseOpenState.Ready -> {
                    val today = dateProvider.today()
                    salaryRepository.ensureInitialized(initialMonth)
                    commitmentRepository.materializeThrough(initialMonth, today)
                    val entriesFlow = _selectedMonth.flatMapLatest { month ->
                        expenseRepository.observeByMonth(month)
                    }
                    combine(
                        combine(
                            settingsRepository.observe(),
                            salaryRepository.observeAll(),
                            categoryRepository.observeAll(),
                        ) { settings, salaries, categories -> Triple(settings, salaries, categories) },
                        combine(
                            commitmentRepository.observeTemplates(),
                            commitmentRepository.observeAllPayments(),
                        ) { templates, payments -> templates to payments },
                        _selectedMonth,
                        entriesFlow,
                        expenseRepository.observeAll(),
                    ) { base, commitments, month, entries, allEntries ->
                        val (settings, salaries, categories) = base
                        val (templates, payments) = commitments
                        val templatesById = templates.associateBy { it.id }
                        val monthStart = month.startDate()

                        val pendingNonCard = buildList {
                            val paymentsByTemplate = payments.groupBy { it.templateId }
                            for (t in templates) {
                                if (t.type == CommitmentType.CREDIT_CARD) continue
                                val tPayments = paymentsByTemplate[t.id].orEmpty()
                                if (t.type == CommitmentType.GOLD_LOAN) {
                                    // Subtract paid child interest & exclude part-payment rows.
                                    for (summary in GoldLoanEngine.summarizeInterestDues(tPayments)) {
                                        if (summary.effectiveStatus == PaymentStatus.PENDING) {
                                            add(HomeDueItem(t, summary.scheduledDue.copy(amountPaise = summary.remainingInterestPaise)))
                                        }
                                    }
                                } else {
                                    for (p in tPayments) {
                                        if (p.status == PaymentStatus.PENDING) {
                                            add(HomeDueItem(t, p))
                                        }
                                    }
                                }
                            }
                        }.sortedBy { it.payment.dueDate }

                        val inMonthDues = pendingNonCard.filter { MonthKey.fromDate(it.payment.dueDate) == month }
                        val earlierDues = pendingNonCard.filter { it.payment.dueDate < monthStart }
                        val stillDuePaise = inMonthDues.sumOf { it.payment.amountPaise ?: 0L }
                        val earlierOverduePaise = earlierDues.sumOf { it.payment.amountPaise ?: 0L }

                        val pendingCardInMonth = payments.filter { p ->
                            val t = templatesById[p.templateId]
                            t != null &&
                                t.type == CommitmentType.CREDIT_CARD &&
                                p.status == PaymentStatus.PENDING &&
                                MonthKey.fromDate(p.dueDate) == month
                        }
                        val cardDueKnownPaise = pendingCardInMonth.sumOf { it.amountPaise ?: 0L }
                        val cardUnknownCount = pendingCardInMonth.count { it.amountPaise == null }

                        val salaryPaise = MonthlySummaryCalculator.resolveSalaryPaise(month, salaries)
                        val summary = MonthlySummaryCalculator.calculate(
                            month = month,
                            salaryPaise = salaryPaise,
                            entries = entries,
                            categoriesById = categories.associateBy { it.id },
                            stillDuePaise = stillDuePaise,
                            cardDueKnownPaise = cardDueKnownPaise,
                            cardUnknownCount = cardUnknownCount,
                            earlierOverduePaise = earlierOverduePaise,
                        )
                        AppRootUiState(
                            startupState = AppStartupState.Ready,
                            settings = settings,
                            selectedMonth = month,
                            salaries = salaries,
                            categories = categories,
                            monthEntries = entries,
                            allEntries = allEntries,
                            templates = templates,
                            allPayments = payments,
                            upcomingDuesInMonth = inMonthDues,
                            earlierOverdueDues = earlierDues,
                            linkedExpenseIds = payments.mapNotNull { it.expenseId }.toSet(),
                            selectedSalaryPaise = salaryPaise,
                            activeCategoryCount = categories.count { !it.isArchived },
                            monthlySummary = summary,
                        )
                    }.flowOn(Dispatchers.Default).collect { combined ->
                        _uiState.value = combined
                        val shouldRunReminders = combined.settings.onboardingCompleted && combined.settings.remindersEnabled
                        if (lastReminderSyncState != shouldRunReminders) {
                            lastReminderSyncState = shouldRunReminders
                            if (shouldRunReminders) {
                                reminderScheduler.scheduleDailyChecks()
                                reminderScheduler.refreshNow()
                            } else {
                                reminderScheduler.cancelAll()
                            }
                        }
                    }
                }
            }
        }
    }

    fun today(): LocalDate = dateProvider.today()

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
                commitmentRepository.materializeThrough(month, dateProvider.today())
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

    suspend fun createExpense(
        amountPaise: Long,
        title: String,
        categoryId: Long,
        method: PaymentMethod,
        date: LocalDate,
        note: String?,
    ): ExpenseWriteResult = viewModelScope.async {
        expenseRepository.createStandard(
            amountPaise = amountPaise,
            title = title,
            categoryId = categoryId,
            paymentMethod = method,
            date = date,
            note = note,
        )
    }.await()

    suspend fun updateExpense(
        id: Long,
        amountPaise: Long,
        title: String,
        categoryId: Long,
        method: PaymentMethod,
        date: LocalDate,
        note: String?,
    ): ExpenseWriteResult = viewModelScope.async {
        expenseRepository.updateStandard(
            id = id,
            amountPaise = amountPaise,
            title = title,
            categoryId = categoryId,
            paymentMethod = method,
            date = date,
            note = note,
        )
    }.await()

    suspend fun deleteExpense(id: Long): ExpenseEntry? = viewModelScope.async {
        expenseRepository.deleteById(id)
    }.await()

    suspend fun getExpenseById(id: Long): ExpenseEntry? =
        expenseRepository.getById(id)

    suspend fun undoDeleteExpense(entry: ExpenseEntry): ExpenseWriteResult = viewModelScope.async {
        expenseRepository.restoreExact(entry)
    }.await()

    suspend fun getReferencedCategoryIds(): Set<Long> =
        categoryRepository.getReferencedCategoryIds()

    suspend fun isCategoryReferenced(categoryId: Long): Boolean =
        categoryRepository.isReferenced(categoryId)

    suspend fun hasDuplicateActiveCategory(
        type: CategoryType,
        name: String,
        excludeId: Long? = null,
    ): Boolean = categoryRepository.hasDuplicateActiveName(type, name, excludeId)

    suspend fun saveCategory(
        id: Long?,
        name: String,
        type: CategoryType,
        malayalamLabel: String?,
        iconKey: String,
        colorHex: Long,
        capPaise: Long?,
    ): CategoryWriteResult = viewModelScope.async {
        categoryRepository.save(
            id = id,
            name = name,
            type = type,
            malayalamLabel = malayalamLabel,
            iconKey = iconKey,
            colorHex = colorHex,
            capPaise = capPaise,
        )
    }.await()

    fun setCategoryArchived(categoryId: Long, archived: Boolean) {
        viewModelScope.launch {
            categoryRepository.setArchived(categoryId, archived)
        }
    }

    fun swapCategoryOrder(firstId: Long, secondId: Long) {
        viewModelScope.launch {
            categoryRepository.swapOrder(firstId, secondId)
        }
    }

    fun deleteUnusedCategory(categoryId: Long) {
        viewModelScope.launch {
            categoryRepository.deleteUnused(categoryId)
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

    fun setAutoLockTimeoutKey(timeoutKey: String) {
        viewModelScope.launch { settingsRepository.update { it.copy(autoLockTimeoutKey = timeoutKey) } }
    }

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(remindersEnabled = enabled) }
            lastReminderSyncState = enabled
            if (enabled) {
                reminderScheduler.scheduleDailyChecks()
                reminderScheduler.refreshNow()
            } else {
                reminderScheduler.cancelAll()
            }
        }
    }

    fun setReminderLeadDays(days: Int) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(reminderLeadDays = days) }
            if (_uiState.value.settings.remindersEnabled) {
                reminderScheduler.refreshNow()
            }
        }
    }

    suspend fun createCommitment(
        type: CommitmentType,
        title: String,
        categoryId: Long,
        institution: String?,
        firstTrackedDate: LocalDate,
        firstStatementMonth: MonthKey? = null,
        cadence: RecurrenceCadence,
        intervalDays: Int?,
        nominalDueDay: Int?,
        nominalStatementDay: Int? = null,
        amountPaise: Long,
        originalPrincipalPaise: Long?,
        annualRateBps: Int?,
        tenureMonths: Int?,
        priorPaidCount: Int,
        openingPrincipalOverridePaise: Long?,
        maturityDate: LocalDate?,
    ): CommitmentWriteResult = viewModelScope.async {
        commitmentRepository.createTemplate(
            type = type,
            title = title,
            categoryId = categoryId,
            institution = institution,
            firstTrackedDate = firstTrackedDate,
            firstStatementMonth = firstStatementMonth,
            cadence = cadence,
            intervalDays = intervalDays,
            nominalDueDay = nominalDueDay,
            nominalStatementDay = nominalStatementDay,
            amountPaise = amountPaise,
            originalPrincipalPaise = originalPrincipalPaise,
            annualRateBps = annualRateBps,
            tenureMonths = tenureMonths,
            priorPaidCount = priorPaidCount,
            openingPrincipalOverridePaise = openingPrincipalOverridePaise,
            priorPrincipalPaidPaise = null,
            priorInterestPaidPaise = null,
            maturityDate = maturityDate,
            today = dateProvider.today(),
        )
    }.await()

    suspend fun updateCommitment(
        templateId: Long,
        title: String,
        institution: String?,
        newAmountPaise: Long,
        newCadence: RecurrenceCadence,
        newNominalDueDay: Int?,
        newIntervalDays: Int?,
    ): CommitmentWriteResult = viewModelScope.async {
        val metaResult = commitmentRepository.updateMetadata(templateId, title, institution)
        if (metaResult is CommitmentWriteResult.Error) return@async metaResult
        commitmentRepository.updateTermsWithPreview(
            templateId = templateId,
            newAmountPaise = newAmountPaise,
            newCadence = newCadence,
            newNominalDueDay = newNominalDueDay,
            newIntervalDays = newIntervalDays,
            today = dateProvider.today(),
        )
    }.await()

    fun setCommitmentArchived(templateId: Long, archived: Boolean) {
        viewModelScope.launch {
            commitmentRepository.setArchived(templateId, archived, dateProvider.today())
        }
    }

    suspend fun deleteUnusedTemplate(templateId: Long): CommitmentWriteResult = viewModelScope.async {
        commitmentRepository.deleteUnusedTemplate(templateId)
    }.await()

    fun adjustPendingAmount(paymentId: Long, newAmountPaise: Long) {
        viewModelScope.launch {
            commitmentRepository.overridePendingAmount(paymentId, newAmountPaise)
        }
    }

    suspend fun markDuePaid(
        paymentId: Long,
        amountPaise: Long,
        paidDate: LocalDate,
        method: PaymentMethod,
        principalPaise: Long?,
        interestPaise: Long?,
        isEstimated: Boolean,
    ): LinkedPaymentWriteResult = viewModelScope.async {
        commitmentRepository.markAsPaid(
            paymentId = paymentId,
            amountPaise = amountPaise,
            paidDate = paidDate,
            paymentMethod = method,
            principalPaise = principalPaise,
            interestPaise = interestPaise,
            isEstimated = isEstimated,
            today = dateProvider.today(),
        )
    }.await()

    suspend fun updateLinkedPayment(
        paymentId: Long,
        amountPaise: Long,
        paidDate: LocalDate,
        method: PaymentMethod,
        principalPaise: Long?,
        interestPaise: Long?,
        isEstimated: Boolean,
    ): LinkedPaymentWriteResult = viewModelScope.async {
        commitmentRepository.updateLinkedPayment(
            paymentId = paymentId,
            amountPaise = amountPaise,
            paidDate = paidDate,
            paymentMethod = method,
            principalPaise = principalPaise,
            interestPaise = interestPaise,
            isEstimated = isEstimated,
            today = dateProvider.today(),
        )
    }.await()

    suspend fun deleteLinkedPayment(paymentId: Long): LinkedPaymentWriteResult = viewModelScope.async {
        commitmentRepository.deleteLinkedPayment(paymentId)
    }.await()

    suspend fun undoDeleteLinkedPayment(token: LinkedPaymentUndoToken): LinkedPaymentWriteResult = viewModelScope.async {
        commitmentRepository.undoDeleteLinkedPayment(token)
    }.await()

    suspend fun updateCardStatement(
        paymentId: Long,
        amountPaise: Long?,
        actualDueDate: LocalDate?,
    ): CommitmentWriteResult = viewModelScope.async {
        commitmentRepository.updateCardStatement(paymentId, amountPaise, actualDueDate)
    }.await()

    suspend fun settleCardStatement(
        paymentId: Long,
        paidDate: LocalDate,
        method: PaymentMethod,
    ): LinkedPaymentWriteResult = viewModelScope.async {
        commitmentRepository.settleCardStatement(paymentId, paidDate, method, dateProvider.today())
    }.await()

    suspend fun getOpeningCardBalance(templateId: Long): ExpenseEntry? =
        commitmentRepository.getOpeningCardBalance(templateId)

    suspend fun upsertOpeningCardBalance(
        templateId: Long,
        amountPaise: Long,
        categoryId: Long,
        date: LocalDate,
    ): CommitmentWriteResult = viewModelScope.async {
        commitmentRepository.upsertOpeningCardBalance(templateId, amountPaise, categoryId, date)
    }.await()

    suspend fun recordGoldPartPayment(
        templateId: Long,
        totalAmountPaise: Long,
        interestPaise: Long,
        principalPaise: Long,
        parentInterestPaymentId: Long?,
        paidDate: LocalDate,
        method: PaymentMethod,
    ): LinkedPaymentWriteResult = viewModelScope.async {
        commitmentRepository.recordGoldPartPayment(
            templateId = templateId,
            totalAmountPaise = totalAmountPaise,
            interestPaise = interestPaise,
            principalPaise = principalPaise,
            parentInterestPaymentId = parentInterestPaymentId,
            paidDate = paidDate,
            paymentMethod = method,
            today = dateProvider.today(),
        )
    }.await()

    suspend fun updateGoldPartPayment(
        partPaymentId: Long,
        totalAmountPaise: Long,
        interestPaise: Long,
        principalPaise: Long,
        parentInterestPaymentId: Long?,
        paidDate: LocalDate,
        method: PaymentMethod,
    ): LinkedPaymentWriteResult = viewModelScope.async {
        commitmentRepository.updateGoldPartPayment(
            partPaymentId = partPaymentId,
            totalAmountPaise = totalAmountPaise,
            interestPaise = interestPaise,
            principalPaise = principalPaise,
            parentInterestPaymentId = parentInterestPaymentId,
            paidDate = paidDate,
            paymentMethod = method,
            today = dateProvider.today(),
        )
    }.await()

    suspend fun deleteGoldPartPayment(partPaymentId: Long): LinkedPaymentWriteResult = viewModelScope.async {
        commitmentRepository.deleteGoldPartPayment(partPaymentId)
    }.await()

    suspend fun correctGoldScheduledInterest(
        paymentId: Long,
        newAmountPaise: Long,
    ): CommitmentWriteResult = viewModelScope.async {
        commitmentRepository.correctGoldScheduledInterest(paymentId, newAmountPaise)
    }.await()

    suspend fun renewGoldMaturity(
        templateId: Long,
        newMaturityDate: LocalDate,
        renewedFirstDueDate: LocalDate,
    ): CommitmentWriteResult = viewModelScope.async {
        commitmentRepository.renewGoldMaturity(templateId, newMaturityDate, renewedFirstDueDate, dateProvider.today())
    }.await()
}
