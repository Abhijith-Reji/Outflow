package io.github.abhijithreji.outflow.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.OutflowEmptyState
import io.github.abhijithreji.outflow.core.designsystem.OutflowWordmark
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.repository.ExpenseWriteResult
import io.github.abhijithreji.outflow.feature.backup.BackupRestoreScreen
import io.github.abhijithreji.outflow.feature.backup.BackupScreenMode
import io.github.abhijithreji.outflow.feature.home.HomeScreen
import io.github.abhijithreji.outflow.feature.ledger.LedgerScreen
import io.github.abhijithreji.outflow.feature.ledger.QuickAddSheet
import io.github.abhijithreji.outflow.feature.settings.CategoriesScreen
import io.github.abhijithreji.outflow.feature.settings.SettingsScreen
import kotlinx.coroutines.launch

enum class OutflowTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME("home", "Home", Icons.Default.Home),
    LEDGER("ledger", "Ledger", Icons.AutoMirrored.Filled.ReceiptLong),
    COMMITMENTS("commitments", "Commitments", Icons.Default.CalendarMonth),
    REPORTS("reports", "Reports", Icons.Default.PieChart),
}

private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_CATEGORIES = "settings/categories"
private const val ROUTE_BACKUP = "settings/backup"

@Composable
fun OutflowNavHost(
    uiState: AppRootUiState,
    viewModel: AppRootViewModel,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = OutflowTab.entries.any { it.route == currentRoute }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showQuickAdd by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<ExpenseEntry?>(null) }
    var isSavingEntry by remember { mutableStateOf(false) }
    var quickAddError by remember { mutableStateOf<String?>(null) }

    if (showQuickAdd) {
        QuickAddSheet(
            categories = uiState.categories,
            showMalayalamLabels = uiState.settings.showMalayalamLabels,
            defaultDate = viewModel.today(),
            editingEntry = editingEntry,
            isSaving = isSavingEntry,
            errorMessage = quickAddError,
            onDismiss = {
                if (!isSavingEntry) {
                    showQuickAdd = false
                    editingEntry = null
                    quickAddError = null
                }
            },
            onSave = { amountPaise, title, categoryId, method, date, note ->
                if (isSavingEntry) return@QuickAddSheet
                val target = editingEntry
                isSavingEntry = true
                quickAddError = null
                scope.launch {
                    val result = if (target == null) {
                        viewModel.createExpense(amountPaise, title, categoryId, method, date, note)
                    } else {
                        viewModel.updateExpense(target.id, amountPaise, title, categoryId, method, date, note)
                    }
                    isSavingEntry = false
                    when (result) {
                        is ExpenseWriteResult.Success -> {
                            showQuickAdd = false
                            editingEntry = null
                            val savedMonth = MonthKey.fromDate(result.entry.date)
                            val msg = when {
                                savedMonth != uiState.selectedMonth -> "Saved to ${savedMonth.displayLabel()}"
                                target == null -> "Entry saved"
                                else -> "Entry updated"
                            }
                            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                        }
                        is ExpenseWriteResult.Error -> {
                            quickAddError = result.message
                        }
                    }
                }
            },
            onDelete = { target ->
                if (isSavingEntry) return@QuickAddSheet
                isSavingEntry = true
                quickAddError = null
                scope.launch {
                    val deleted = viewModel.deleteExpense(target.id)
                    isSavingEntry = false
                    if (deleted != null) {
                        showQuickAdd = false
                        editingEntry = null
                        val action = snackbarHostState.showSnackbar(
                            message = "Entry deleted",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Long,
                        )
                        if (action == SnackbarResult.ActionPerformed) {
                            when (val restored = viewModel.undoDeleteExpense(deleted)) {
                                is ExpenseWriteResult.Error -> {
                                    snackbarHostState.showSnackbar(
                                        message = "Could not restore entry: ${restored.message}",
                                        duration = SnackbarDuration.Short,
                                    )
                                }
                                is ExpenseWriteResult.Success -> Unit
                            }
                        }
                    } else {
                        quickAddError = "Entry could not be deleted."
                    }
                }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    OutflowTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = OutflowTab.HOME.route,
            modifier = Modifier.padding(innerPadding),
            enterTransition = { fadeIn(animationSpec = tween(120)) },
            exitTransition = { fadeOut(animationSpec = tween(120)) },
            popEnterTransition = { fadeIn(animationSpec = tween(120)) },
            popExitTransition = { fadeOut(animationSpec = tween(120)) },
        ) {
            composable(OutflowTab.HOME.route) {
                HomeScreen(
                    summary = uiState.monthlySummary,
                    showMalayalamLabels = uiState.settings.showMalayalamLabels,
                    onPreviousMonth = viewModel::selectPreviousMonth,
                    onNextMonth = viewModel::selectNextMonth,
                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                    onSaveSalary = viewModel::setSalaryForSelectedMonth,
                    onQuickAdd = {
                        editingEntry = null
                        quickAddError = null
                        showQuickAdd = true
                    },
                )
            }

            composable(OutflowTab.LEDGER.route) {
                LedgerScreen(
                    month = uiState.selectedMonth,
                    entries = uiState.monthEntries,
                    categories = uiState.categories,
                    showMalayalamLabels = uiState.settings.showMalayalamLabels,
                    onPreviousMonth = viewModel::selectPreviousMonth,
                    onNextMonth = viewModel::selectNextMonth,
                    onQuickAdd = {
                        editingEntry = null
                        quickAddError = null
                        showQuickAdd = true
                    },
                    onEditEntry = { entry ->
                        editingEntry = entry
                        quickAddError = null
                        showQuickAdd = true
                    },
                )
            }

            composable(OutflowTab.COMMITMENTS.route) {
                OutflowEmptyState(
                    title = "Commitments arrive in Phase 3",
                    body = "Loan EMIs, recurring deposits, custom bills (Phase 3A), credit cards, gold loans, and local reminders (Phase 3B).",
                    icon = {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            composable(OutflowTab.REPORTS.route) {
                OutflowEmptyState(
                    title = "Reports arrive in Phase 4",
                    body = "Spending donut, six-month comparison, cap utilization, and Excel (.xlsx) / CSV exports via SAF.",
                    icon = {
                        Icon(
                            imageVector = Icons.Default.PieChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            composable(ROUTE_SETTINGS) {
                SettingsScreen(
                    selectedMonth = uiState.selectedMonth,
                    salaryPaise = uiState.selectedSalaryPaise,
                    activeCategoryCount = uiState.activeCategoryCount,
                    settings = uiState.settings,
                    onBack = { navController.popBackStack() },
                    onOpenCategories = { navController.navigate(ROUTE_CATEGORIES) },
                    onOpenBackup = { navController.navigate(ROUTE_BACKUP) },
                    onSaveSalary = viewModel::setSalaryForSelectedMonth,
                    onThemeModeChange = viewModel::setThemeMode,
                    onFontScaleChange = viewModel::setFontScale,
                    onMalayalamToggle = viewModel::setShowMalayalamLabels,
                    onScreenshotBlockingToggle = viewModel::setScreenshotBlockingEnabled,
                )
            }

            composable(ROUTE_CATEGORIES) {
                CategoriesScreen(
                    categories = uiState.categories,
                    onBack = { navController.popBackStack() },
                    loadReferencedIds = viewModel::getReferencedCategoryIds,
                    checkDuplicateActive = viewModel::hasDuplicateActiveCategory,
                    onSave = viewModel::saveCategory,
                    onSetArchived = viewModel::setCategoryArchived,
                    onSwapOrder = viewModel::swapCategoryOrder,
                    onDeleteUnused = viewModel::deleteUnusedCategory,
                )
            }

            composable(ROUTE_BACKUP) {
                BackupRestoreScreen(
                    mode = BackupScreenMode.SETTINGS,
                    onBack = { navController.popBackStack() },
                    onRestoreComplete = { navController.popBackStack() },
                    onClearedToOnboarding = {
                        navController.popBackStack(OutflowTab.HOME.route, inclusive = false)
                    },
                )
            }
        }
    }
}

@Composable
fun StartupLoadingScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OutflowWordmark()
    }
}

@Composable
fun DatabaseRecoveryScreen(
    reason: String,
    onOpenRecoveryRestore: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(40.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Local data needs recovery",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = reason,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        OutflowCard {
            Text(
                text = "Your existing encrypted database file has not been modified or erased. You can restore from a portable .etbackup or .json file; the unreadable file will be archived untouched before recovery begins.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onOpenRecoveryRestore,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Restore from portable backup")
        }
    }
}
