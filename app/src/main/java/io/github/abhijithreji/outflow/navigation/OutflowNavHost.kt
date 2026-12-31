package io.github.abhijithreji.outflow.navigation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.OutflowEmptyState
import io.github.abhijithreji.outflow.core.designsystem.OutflowWordmark
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.repository.CommitmentWriteResult
import io.github.abhijithreji.outflow.domain.repository.ExpenseWriteResult
import io.github.abhijithreji.outflow.domain.repository.LinkedPaymentWriteResult
import io.github.abhijithreji.outflow.domain.schedule.GoldLoanEngine
import io.github.abhijithreji.outflow.feature.backup.BackupRestoreScreen
import io.github.abhijithreji.outflow.feature.backup.BackupScreenMode
import io.github.abhijithreji.outflow.feature.commitments.CardDetailScreen
import io.github.abhijithreji.outflow.feature.commitments.CardSettleSheet
import io.github.abhijithreji.outflow.feature.commitments.CardStatementEditDialog
import io.github.abhijithreji.outflow.feature.commitments.CommitmentDetailScreen
import io.github.abhijithreji.outflow.feature.commitments.CommitmentFormSheet
import io.github.abhijithreji.outflow.feature.commitments.CommitmentsScreen
import io.github.abhijithreji.outflow.feature.commitments.GoldLoanDetailScreen
import io.github.abhijithreji.outflow.feature.commitments.GoldPartPaymentSheet
import io.github.abhijithreji.outflow.feature.commitments.GoldRenewMaturitySheet
import io.github.abhijithreji.outflow.feature.commitments.OpeningCardBalanceSheet
import io.github.abhijithreji.outflow.feature.commitments.PaymentActionSheet
import io.github.abhijithreji.outflow.feature.home.HomeScreen
import io.github.abhijithreji.outflow.feature.ledger.LedgerScreen
import io.github.abhijithreji.outflow.feature.ledger.QuickAddSheet
import io.github.abhijithreji.outflow.feature.lock.AppLockSetupSheet
import io.github.abhijithreji.outflow.feature.lock.AppLockUiState
import io.github.abhijithreji.outflow.feature.lock.AppLockVerifyDialog
import io.github.abhijithreji.outflow.feature.lock.AppLockViewModel
import io.github.abhijithreji.outflow.feature.reports.ReportsScreen
import io.github.abhijithreji.outflow.feature.settings.AboutScreen
import io.github.abhijithreji.outflow.feature.settings.CategoriesScreen
import io.github.abhijithreji.outflow.feature.settings.SecuritySettingsScreen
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
private const val ROUTE_SECURITY = "settings/security"
private const val ROUTE_ABOUT = "settings/about"
private const val ROUTE_COMMITMENT_DETAIL = "commitments/{templateId}"

private fun tabIndexFor(route: String?): Int? =
    OutflowTab.entries.indexOfFirst { it.route == route }.takeIf { it >= 0 }

private fun isDetailRoute(route: String?): Boolean =
    route == ROUTE_SETTINGS ||
        route == ROUTE_CATEGORIES ||
        route == ROUTE_BACKUP ||
        route == ROUTE_SECURITY ||
        route == ROUTE_ABOUT ||
        route == ROUTE_COMMITMENT_DETAIL

private data class GoldPartSheetState(
    val template: CommitmentTemplate,
    val prefilledParentDueId: Long? = null,
    val editingPart: ScheduledPayment? = null,
    val initialMethod: PaymentMethod = PaymentMethod.UPI,
)

@Composable
fun OutflowNavHost(
    uiState: AppRootUiState,
    viewModel: AppRootViewModel,
    appLockViewModel: AppLockViewModel,
    appLockState: AppLockUiState,
    initialTemplateId: Long? = null,
    onConsumedTemplateId: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = OutflowTab.entries.any { it.route == currentRoute }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialTemplateId) {
        if (initialTemplateId != null && initialTemplateId > 0L) {
            navController.navigate("commitments/$initialTemplateId") {
                launchSingleTop = true
            }
            onConsumedTemplateId()
        }
    }

    var showQuickAdd by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<ExpenseEntry?>(null) }
    var isSavingEntry by remember { mutableStateOf(false) }
    var quickAddError by remember { mutableStateOf<String?>(null) }

    var showCommitmentForm by remember { mutableStateOf(false) }
    var editingTemplate by remember { mutableStateOf<CommitmentTemplate?>(null) }
    var commitmentFormError by remember { mutableStateOf<String?>(null) }
    var isSavingCommitment by remember { mutableStateOf(false) }

    var activePaymentSheet by remember { mutableStateOf<Triple<CommitmentTemplate, ScheduledPayment, Boolean>?>(null) }
    var paymentInitialMethod by remember { mutableStateOf(PaymentMethod.BANK_TRANSFER) }
    var isSavingPayment by remember { mutableStateOf(false) }
    var paymentError by remember { mutableStateOf<String?>(null) }

    var editingCardStatement by remember { mutableStateOf<ScheduledPayment?>(null) }
    var settlingCardStatement by remember { mutableStateOf<Pair<CommitmentTemplate, ScheduledPayment>?>(null) }
    var openingBalanceCard by remember { mutableStateOf<Pair<CommitmentTemplate, ExpenseEntry?>?>(null) }
    var openingBalanceRefreshTick by remember { mutableStateOf(0) }
    var isSavingCard by remember { mutableStateOf(false) }
    var cardError by remember { mutableStateOf<String?>(null) }

    var goldPartSheet by remember { mutableStateOf<GoldPartSheetState?>(null) }
    var goldRenewTemplate by remember { mutableStateOf<CommitmentTemplate?>(null) }
    var isSavingGold by remember { mutableStateOf(false) }
    var goldError by remember { mutableStateOf<String?>(null) }

    var showAppLockSetup by remember { mutableStateOf(false) }
    var appLockSetupTitle by remember { mutableStateOf("Set up App Lock") }
    var appLockVerifyPurpose by remember { mutableStateOf<String?>(null) }

    if (showAppLockSetup) {
        AppLockSetupSheet(
            title = appLockSetupTitle,
            defaultBiometric = appLockState.biometricEnabled,
            onDismiss = { showAppLockSetup = false },
            onSave = { pin, bio ->
                val ok = appLockViewModel.saveNewPin(pin, bio)
                if (ok) {
                    snackbarHostState.showSnackbar("App Lock PIN saved", duration = SnackbarDuration.Short)
                }
                ok
            },
        )
    }

    appLockVerifyPurpose?.let { purpose ->
        AppLockVerifyDialog(
            title = if (purpose == "CHANGE") "Verify PIN to change" else "Verify PIN to disable lock",
            pinLength = appLockState.pinLength,
            lockoutRemainingSec = appLockState.lockoutRemainingSec,
            onDismiss = { appLockVerifyPurpose = null },
            onVerifyPin = appLockViewModel::verifyCurrentPinForSettings,
            onVerified = {
                appLockVerifyPurpose = null
                if (purpose == "CHANGE") {
                    appLockSetupTitle = "Change Outflow PIN"
                    showAppLockSetup = true
                } else {
                    appLockViewModel.disableLock()
                    scope.launch {
                        snackbarHostState.showSnackbar("App Lock disabled", duration = SnackbarDuration.Short)
                    }
                }
            },
        )
    }

    editingCardStatement?.let { stmt ->
        CardStatementEditDialog(
            statement = stmt,
            onDismiss = { editingCardStatement = null },
            onSave = { amountPaise, dueDate ->
                editingCardStatement = null
                scope.launch {
                    when (val res = viewModel.updateCardStatement(stmt.id, amountPaise, dueDate)) {
                        is CommitmentWriteResult.Success ->
                            snackbarHostState.showSnackbar("Statement updated", duration = SnackbarDuration.Short)
                        is CommitmentWriteResult.Error ->
                            snackbarHostState.showSnackbar(res.message, duration = SnackbarDuration.Short)
                    }
                }
            },
        )
    }

    settlingCardStatement?.let { (card, stmt) ->
        CardSettleSheet(
            card = card,
            statement = stmt,
            today = viewModel.today(),
            isSaving = isSavingCard,
            errorMessage = cardError,
            onDismiss = {
                if (!isSavingCard) {
                    settlingCardStatement = null
                    cardError = null
                }
            },
            onConfirm = { paidDate, method ->
                if (isSavingCard) return@CardSettleSheet
                isSavingCard = true
                cardError = null
                scope.launch {
                    val res = viewModel.settleCardStatement(stmt.id, paidDate, method)
                    isSavingCard = false
                    when (res) {
                        is LinkedPaymentWriteResult.Success -> {
                            settlingCardStatement = null
                            val msg = if ((stmt.amountPaise ?: 0L) == 0L) {
                                "Zero balance statement settled"
                            } else {
                                "Statement settlement recorded"
                            }
                            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                        }
                        is LinkedPaymentWriteResult.Error -> cardError = res.message
                        is LinkedPaymentWriteResult.Deleted -> Unit
                    }
                }
            },
        )
    }

    openingBalanceCard?.let { (card, existing) ->
        OpeningCardBalanceSheet(
            card = card,
            categories = uiState.categories,
            showMalayalamLabels = uiState.settings.showMalayalamLabels,
            existing = existing,
            defaultDate = viewModel.today(),
            isSaving = isSavingCard,
            errorMessage = cardError,
            onDismiss = {
                if (!isSavingCard) {
                    openingBalanceCard = null
                    cardError = null
                }
            },
            onSave = { amountPaise, categoryId, date ->
                if (isSavingCard) return@OpeningCardBalanceSheet
                isSavingCard = true
                cardError = null
                scope.launch {
                    val res = viewModel.upsertOpeningCardBalance(card.id, amountPaise, categoryId, date)
                    isSavingCard = false
                    when (res) {
                        is CommitmentWriteResult.Success -> {
                            openingBalanceCard = null
                            openingBalanceRefreshTick++
                            snackbarHostState.showSnackbar("Opening balance saved", duration = SnackbarDuration.Short)
                        }
                        is CommitmentWriteResult.Error -> cardError = res.message
                    }
                }
            },
        )
    }

    goldPartSheet?.let { sheetState ->
        val tmpl = sheetState.template
        val tPayments = uiState.allPayments.filter { it.templateId == tmpl.id }
        val basePayments = if (sheetState.editingPart != null) {
            tPayments.filterNot { it.id == sheetState.editingPart.id }
        } else tPayments
        val openDues = GoldLoanEngine.summarizeInterestDues(basePayments).filter {
            it.effectiveStatus == PaymentStatus.PENDING ||
                it.scheduledDue.id == sheetState.editingPart?.parentInterestPaymentId
        }
        val outstanding = GoldLoanEngine.outstandingPrincipalPaise(
            tmpl,
            tPayments,
            excludePaymentId = sheetState.editingPart?.id,
        )
        GoldPartPaymentSheet(
            template = tmpl,
            outstandingPrincipalPaise = outstanding,
            openDues = openDues,
            prefilledParentDueId = sheetState.prefilledParentDueId,
            editingPart = sheetState.editingPart,
            initialMethod = sheetState.initialMethod,
            today = viewModel.today(),
            isSaving = isSavingGold,
            errorMessage = goldError,
            onDismiss = {
                if (!isSavingGold) {
                    goldPartSheet = null
                    goldError = null
                }
            },
            onSubmit = { totalPaise, interestPaise, principalPaise, parentDueId, paidDate, method ->
                if (isSavingGold) return@GoldPartPaymentSheet
                isSavingGold = true
                goldError = null
                scope.launch {
                    val res = if (sheetState.editingPart != null) {
                        viewModel.updateGoldPartPayment(
                            partPaymentId = sheetState.editingPart.id,
                            totalAmountPaise = totalPaise,
                            interestPaise = interestPaise,
                            principalPaise = principalPaise,
                            parentInterestPaymentId = parentDueId,
                            paidDate = paidDate,
                            method = method,
                        )
                    } else {
                        viewModel.recordGoldPartPayment(
                            templateId = tmpl.id,
                            totalAmountPaise = totalPaise,
                            interestPaise = interestPaise,
                            principalPaise = principalPaise,
                            parentInterestPaymentId = parentDueId,
                            paidDate = paidDate,
                            method = method,
                        )
                    }
                    isSavingGold = false
                    when (res) {
                        is LinkedPaymentWriteResult.Success -> {
                            goldPartSheet = null
                            snackbarHostState.showSnackbar(
                                if (sheetState.editingPart != null) "Gold payment updated" else "Gold payment posted",
                                duration = SnackbarDuration.Short,
                            )
                        }
                        is LinkedPaymentWriteResult.Error -> goldError = res.message
                        is LinkedPaymentWriteResult.Deleted -> Unit
                    }
                }
            },
            onDeletePart = if (sheetState.editingPart != null) {
                {
                    if (!isSavingGold) {
                        isSavingGold = true
                        goldError = null
                        scope.launch {
                            val res = viewModel.deleteGoldPartPayment(sheetState.editingPart.id)
                            isSavingGold = false
                            when (res) {
                                is LinkedPaymentWriteResult.Deleted -> {
                                    goldPartSheet = null
                                    val action = snackbarHostState.showSnackbar(
                                        message = "Gold payment deleted · balance recomputed",
                                        actionLabel = "Undo",
                                        duration = SnackbarDuration.Long,
                                    )
                                    if (action == SnackbarResult.ActionPerformed) {
                                        val undoRes = viewModel.undoDeleteLinkedPayment(res.undoToken)
                                        if (undoRes is LinkedPaymentWriteResult.Error) {
                                            snackbarHostState.showSnackbar(undoRes.message, duration = SnackbarDuration.Short)
                                        }
                                    }
                                }
                                is LinkedPaymentWriteResult.Error -> goldError = res.message
                                is LinkedPaymentWriteResult.Success -> Unit
                            }
                        }
                    }
                }
            } else null,
        )
    }

    goldRenewTemplate?.let { tmpl ->
        val tPayments = uiState.allPayments.filter { it.templateId == tmpl.id }
        GoldRenewMaturitySheet(
            template = tmpl,
            payments = tPayments,
            isSaving = isSavingGold,
            errorMessage = goldError,
            onDismiss = {
                if (!isSavingGold) {
                    goldRenewTemplate = null
                    goldError = null
                }
            },
            onConfirm = { newMaturity, renewedFirstDue ->
                if (isSavingGold) return@GoldRenewMaturitySheet
                isSavingGold = true
                goldError = null
                scope.launch {
                    val res = viewModel.renewGoldMaturity(tmpl.id, newMaturity, renewedFirstDue)
                    isSavingGold = false
                    when (res) {
                        is CommitmentWriteResult.Success -> {
                            goldRenewTemplate = null
                            snackbarHostState.showSnackbar("Maturity renewed", duration = SnackbarDuration.Short)
                        }
                        is CommitmentWriteResult.Error -> goldError = res.message
                    }
                }
            },
        )
    }

    if (showCommitmentForm) {
        val tPayments = editingTemplate?.let { tmpl -> uiState.allPayments.filter { it.templateId == tmpl.id } }.orEmpty()
        CommitmentFormSheet(
            categories = uiState.categories,
            showMalayalamLabels = uiState.settings.showMalayalamLabels,
            defaultDate = viewModel.today(),
            editingTemplate = editingTemplate,
            existingPayments = tPayments,
            errorMessage = commitmentFormError,
            isSaving = isSavingCommitment,
            onDismiss = {
                showCommitmentForm = false
                editingTemplate = null
                commitmentFormError = null
            },
            onCreate = { type, title, categoryId, institution, firstDue, firstStmtMonth, cadence, intervalDays, dueDay, stmtDay, amountPaise, principal, rateBps, tenure, priorPaid, openingOverride, maturity ->
                isSavingCommitment = true
                commitmentFormError = null
                scope.launch {
                    val res = viewModel.createCommitment(
                        type = type,
                        title = title,
                        categoryId = categoryId,
                        institution = institution,
                        firstTrackedDate = firstDue,
                        firstStatementMonth = firstStmtMonth,
                        cadence = cadence,
                        intervalDays = intervalDays,
                        nominalDueDay = dueDay,
                        nominalStatementDay = stmtDay,
                        amountPaise = amountPaise,
                        originalPrincipalPaise = principal,
                        annualRateBps = rateBps,
                        tenureMonths = tenure,
                        priorPaidCount = priorPaid,
                        openingPrincipalOverridePaise = openingOverride,
                        maturityDate = maturity,
                    )
                    isSavingCommitment = false
                    when (res) {
                        is CommitmentWriteResult.Success -> {
                            showCommitmentForm = false
                            snackbarHostState.showSnackbar("Commitment created", duration = SnackbarDuration.Short)
                        }
                        is CommitmentWriteResult.Error -> commitmentFormError = res.message
                    }
                }
            },
            onUpdateExisting = { templateId, title, institution, newAmountPaise, newCadence, newDueDay, newInterval ->
                isSavingCommitment = true
                commitmentFormError = null
                scope.launch {
                    val res = viewModel.updateCommitment(templateId, title, institution, newAmountPaise, newCadence, newDueDay, newInterval)
                    isSavingCommitment = false
                    when (res) {
                        is CommitmentWriteResult.Success -> {
                            showCommitmentForm = false
                            editingTemplate = null
                            snackbarHostState.showSnackbar("Commitment updated", duration = SnackbarDuration.Short)
                        }
                        is CommitmentWriteResult.Error -> commitmentFormError = res.message
                    }
                }
            },
        )
    }

    activePaymentSheet?.let { (tmpl, payment, isEdit) ->
        val tPayments = uiState.allPayments.filter { it.templateId == tmpl.id }
        PaymentActionSheet(
            template = tmpl,
            payment = payment,
            allTemplatePayments = tPayments,
            isEditMode = isEdit,
            initialMethod = paymentInitialMethod,
            today = viewModel.today(),
            isSaving = isSavingPayment,
            errorMessage = paymentError,
            onDismiss = {
                activePaymentSheet = null
                paymentError = null
            },
            onSubmit = { amountPaise, paidDate, method, principalPaise, interestPaise, isEstimated ->
                if (isSavingPayment) return@PaymentActionSheet
                isSavingPayment = true
                paymentError = null
                scope.launch {
                    val res = if (isEdit) {
                        viewModel.updateLinkedPayment(payment.id, amountPaise, paidDate, method, principalPaise, interestPaise, isEstimated)
                    } else {
                        viewModel.markDuePaid(payment.id, amountPaise, paidDate, method, principalPaise, interestPaise, isEstimated)
                    }
                    isSavingPayment = false
                    when (res) {
                        is LinkedPaymentWriteResult.Success -> {
                            activePaymentSheet = null
                            snackbarHostState.showSnackbar(
                                if (isEdit) "Linked payment updated" else "Payment posted to Ledger",
                                duration = SnackbarDuration.Short,
                            )
                        }
                        is LinkedPaymentWriteResult.Error -> paymentError = res.message
                        is LinkedPaymentWriteResult.Deleted -> Unit
                    }
                }
            },
            onDeleteLinked = if (isEdit) {
                {
                    if (!isSavingPayment) {
                        isSavingPayment = true
                        paymentError = null
                        scope.launch {
                            val res = viewModel.deleteLinkedPayment(payment.id)
                            isSavingPayment = false
                            when (res) {
                                is LinkedPaymentWriteResult.Deleted -> {
                                    activePaymentSheet = null
                                    val action = snackbarHostState.showSnackbar(
                                        message = "Payment deleted · due reopened",
                                        actionLabel = "Undo",
                                        duration = SnackbarDuration.Long,
                                    )
                                    if (action == SnackbarResult.ActionPerformed) {
                                        val undoRes = viewModel.undoDeleteLinkedPayment(res.undoToken)
                                        if (undoRes is LinkedPaymentWriteResult.Error) {
                                            snackbarHostState.showSnackbar(undoRes.message, duration = SnackbarDuration.Short)
                                        }
                                    }
                                }
                                is LinkedPaymentWriteResult.Error -> paymentError = res.message
                                is LinkedPaymentWriteResult.Success -> Unit
                            }
                        }
                    }
                }
            } else null,
        )
    }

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
                val baseDensity = LocalDensity.current
                val navDensity = remember(baseDensity.density, baseDensity.fontScale) {
                    Density(
                        density = baseDensity.density,
                        fontScale = baseDensity.fontScale.coerceAtMost(1.12f),
                    )
                }
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    CompositionLocalProvider(LocalDensity provides navDensity) {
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
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        letterSpacing = (-0.2).sp,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        val navSlideSpec = tween<androidx.compose.ui.unit.IntOffset>(280, easing = FastOutSlowInEasing)
        val navFadeSpec = tween<Float>(220)
        NavHost(
            navController = navController,
            startDestination = OutflowTab.HOME.route,
            modifier = Modifier.padding(innerPadding),
            enterTransition = {
                val fromTab = tabIndexFor(initialState.destination.route)
                val toTab = tabIndexFor(targetState.destination.route)
                when {
                    fromTab != null && toTab != null -> {
                        if (toTab > fromTab) {
                            slideInHorizontally(navSlideSpec) { it } + fadeIn(navFadeSpec)
                        } else {
                            slideInHorizontally(navSlideSpec) { -it } + fadeIn(navFadeSpec)
                        }
                    }
                    isDetailRoute(targetState.destination.route) -> {
                        slideInHorizontally(navSlideSpec) { it } + fadeIn(navFadeSpec)
                    }
                    else -> fadeIn(tween(180))
                }
            },
            exitTransition = {
                val fromTab = tabIndexFor(initialState.destination.route)
                val toTab = tabIndexFor(targetState.destination.route)
                when {
                    fromTab != null && toTab != null -> {
                        if (toTab > fromTab) {
                            slideOutHorizontally(navSlideSpec) { -it } + fadeOut(navFadeSpec)
                        } else {
                            slideOutHorizontally(navSlideSpec) { it } + fadeOut(navFadeSpec)
                        }
                    }
                    isDetailRoute(targetState.destination.route) -> {
                        slideOutHorizontally(navSlideSpec) { -it / 4 } + fadeOut(navFadeSpec)
                    }
                    else -> fadeOut(tween(180))
                }
            },
            popEnterTransition = {
                val fromTab = tabIndexFor(initialState.destination.route)
                val toTab = tabIndexFor(targetState.destination.route)
                when {
                    fromTab != null && toTab != null -> {
                        if (toTab > fromTab) {
                            slideInHorizontally(navSlideSpec) { it } + fadeIn(navFadeSpec)
                        } else {
                            slideInHorizontally(navSlideSpec) { -it } + fadeIn(navFadeSpec)
                        }
                    }
                    isDetailRoute(initialState.destination.route) -> {
                        slideInHorizontally(navSlideSpec) { -it / 4 } + fadeIn(navFadeSpec)
                    }
                    else -> fadeIn(tween(180))
                }
            },
            popExitTransition = {
                val fromTab = tabIndexFor(initialState.destination.route)
                val toTab = tabIndexFor(targetState.destination.route)
                when {
                    fromTab != null && toTab != null -> {
                        if (toTab > fromTab) {
                            slideOutHorizontally(navSlideSpec) { -it } + fadeOut(navFadeSpec)
                        } else {
                            slideOutHorizontally(navSlideSpec) { it } + fadeOut(navFadeSpec)
                        }
                    }
                    isDetailRoute(initialState.destination.route) -> {
                        slideOutHorizontally(navSlideSpec) { it } + fadeOut(navFadeSpec)
                    }
                    else -> fadeOut(tween(180))
                }
            },
        ) {
            composable(OutflowTab.HOME.route) {
                HomeScreen(
                    summary = uiState.monthlySummary,
                    showMalayalamLabels = uiState.settings.showMalayalamLabels,
                    upcomingDues = uiState.upcomingDuesInMonth,
                    earlierOverdueDues = uiState.earlierOverdueDues,
                    onPreviousMonth = viewModel::selectPreviousMonth,
                    onNextMonth = viewModel::selectNextMonth,
                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                    onSaveSalary = viewModel::setSalaryForSelectedMonth,
                    onOpenCommitment = { templateId ->
                        navController.navigate("commitments/$templateId")
                    },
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
                    linkedExpenseIds = uiState.linkedExpenseIds,
                    showMalayalamLabels = uiState.settings.showMalayalamLabels,
                    onPreviousMonth = viewModel::selectPreviousMonth,
                    onNextMonth = viewModel::selectNextMonth,
                    onQuickAdd = {
                        editingEntry = null
                        quickAddError = null
                        showQuickAdd = true
                    },
                    onEditEntry = { entry ->
                        val linkedPayment = uiState.allPayments.firstOrNull { it.expenseId == entry.id }
                        if (linkedPayment != null) {
                            val tmpl = uiState.templates.firstOrNull { it.id == linkedPayment.templateId }
                            if (tmpl != null) {
                                if (tmpl.type == CommitmentType.GOLD_LOAN && GoldLoanEngine.isPartPayment(linkedPayment)) {
                                    goldError = null
                                    goldPartSheet = GoldPartSheetState(
                                        template = tmpl,
                                        editingPart = linkedPayment,
                                        initialMethod = entry.paymentMethod,
                                    )
                                    return@LedgerScreen
                                }
                                paymentInitialMethod = entry.paymentMethod
                                paymentError = null
                                activePaymentSheet = Triple(tmpl, linkedPayment, true)
                                return@LedgerScreen
                            }
                        }
                        editingEntry = entry
                        quickAddError = null
                        showQuickAdd = true
                    },
                )
            }

            composable(OutflowTab.COMMITMENTS.route) {
                CommitmentsScreen(
                    templates = uiState.templates,
                    payments = uiState.allPayments,
                    categories = uiState.categories,
                    showMalayalamLabels = uiState.settings.showMalayalamLabels,
                    today = viewModel.today(),
                    onAddCommitment = {
                        editingTemplate = null
                        commitmentFormError = null
                        showCommitmentForm = true
                    },
                    onOpenDetail = { templateId ->
                        navController.navigate("commitments/$templateId")
                    },
                    onMarkAsPaid = { tmpl, payment ->
                        when (tmpl.type) {
                            CommitmentType.GOLD_LOAN -> {
                                goldError = null
                                goldPartSheet = GoldPartSheetState(
                                    template = tmpl,
                                    prefilledParentDueId = payment.id,
                                )
                            }
                            CommitmentType.CREDIT_CARD -> {
                                if (payment.amountPaise == null) {
                                    editingCardStatement = payment
                                } else {
                                    cardError = null
                                    settlingCardStatement = tmpl to payment
                                }
                            }
                            else -> {
                                paymentInitialMethod = PaymentMethod.BANK_TRANSFER
                                paymentError = null
                                activePaymentSheet = Triple(tmpl, payment, false)
                            }
                        }
                    },
                )
            }

            composable(
                route = ROUTE_COMMITMENT_DETAIL,
                arguments = listOf(navArgument("templateId") { type = NavType.LongType }),
            ) { entry ->
                val templateId = entry.arguments?.getLong("templateId") ?: return@composable
                val tmpl = uiState.templates.firstOrNull { it.id == templateId }
                if (tmpl == null) {
                    OutflowEmptyState(
                        title = "Commitment not found",
                        body = "It may have been deleted.",
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    val tPayments = uiState.allPayments.filter { it.templateId == templateId }
                    val cat = uiState.categories.firstOrNull { it.id == tmpl.categoryId }
                    when (tmpl.type) {
                        CommitmentType.CREDIT_CARD -> {
                            var openingBalance by remember(tmpl.id) { mutableStateOf<ExpenseEntry?>(null) }
                            LaunchedEffect(tmpl.id, openingBalanceRefreshTick) {
                                openingBalance = viewModel.getOpeningCardBalance(tmpl.id)
                            }
                            CardDetailScreen(
                                card = tmpl,
                                statements = tPayments,
                                category = cat,
                                openingBalance = openingBalance,
                                today = viewModel.today(),
                                onBack = { navController.popBackStack() },
                                onEditStatement = { stmt -> editingCardStatement = stmt },
                                onSettleStatement = { stmt ->
                                    cardError = null
                                    settlingCardStatement = tmpl to stmt
                                },
                                onOpenOpeningBalance = {
                                    cardError = null
                                    openingBalanceCard = tmpl to openingBalance
                                },
                            )
                        }
                        CommitmentType.GOLD_LOAN -> {
                            GoldLoanDetailScreen(
                                template = tmpl,
                                payments = tPayments,
                                category = cat,
                                today = viewModel.today(),
                                onBack = { navController.popBackStack() },
                                onRecordPartPayment = {
                                    goldError = null
                                    goldPartSheet = GoldPartSheetState(template = tmpl)
                                },
                                onMarkInterestPaid = { due ->
                                    goldError = null
                                    goldPartSheet = GoldPartSheetState(
                                        template = tmpl,
                                        prefilledParentDueId = due.id,
                                    )
                                },
                                onEditPartPayment = { part ->
                                    scope.launch {
                                        val linkedExp = part.expenseId?.let { viewModel.getExpenseById(it) }
                                        goldError = null
                                        goldPartSheet = GoldPartSheetState(
                                            template = tmpl,
                                            editingPart = part,
                                            initialMethod = linkedExp?.paymentMethod ?: PaymentMethod.UPI,
                                        )
                                    }
                                },
                                onCorrectScheduledInterest = { due, newPaise ->
                                    scope.launch {
                                        when (val res = viewModel.correctGoldScheduledInterest(due.id, newPaise)) {
                                            is CommitmentWriteResult.Success ->
                                                snackbarHostState.showSnackbar("Interest updated", duration = SnackbarDuration.Short)
                                            is CommitmentWriteResult.Error ->
                                                snackbarHostState.showSnackbar(res.message, duration = SnackbarDuration.Short)
                                        }
                                    }
                                },
                                onRenewMaturity = {
                                    goldError = null
                                    goldRenewTemplate = tmpl
                                },
                            )
                        }
                        else -> {
                            CommitmentDetailScreen(
                                template = tmpl,
                                payments = tPayments,
                                category = cat,
                                showMalayalamLabels = uiState.settings.showMalayalamLabels,
                                today = viewModel.today(),
                                onBack = { navController.popBackStack() },
                                onEdit = {
                                    editingTemplate = tmpl
                                    commitmentFormError = null
                                    showCommitmentForm = true
                                },
                                onArchiveToggle = { archive -> viewModel.setCommitmentArchived(tmpl.id, archive) },
                                onDeleteTemplate = {
                                    scope.launch {
                                        when (val res = viewModel.deleteUnusedTemplate(tmpl.id)) {
                                            is CommitmentWriteResult.Success -> navController.popBackStack()
                                            is CommitmentWriteResult.Error ->
                                                snackbarHostState.showSnackbar(res.message, duration = SnackbarDuration.Short)
                                        }
                                    }
                                },
                                onMarkAsPaid = { payment ->
                                    paymentInitialMethod = PaymentMethod.BANK_TRANSFER
                                    paymentError = null
                                    activePaymentSheet = Triple(tmpl, payment, false)
                                },
                                onEditLinkedPayment = { payment ->
                                    scope.launch {
                                        val linkedExp = payment.expenseId?.let { viewModel.getExpenseById(it) }
                                        paymentInitialMethod = linkedExp?.paymentMethod ?: PaymentMethod.BANK_TRANSFER
                                        paymentError = null
                                        activePaymentSheet = Triple(tmpl, payment, true)
                                    }
                                },
                                onAdjustPendingAmount = { payment, newPaise ->
                                    viewModel.adjustPendingAmount(payment.id, newPaise)
                                },
                            )
                        }
                    }
                }
            }

            composable(OutflowTab.REPORTS.route) {
                ReportsScreen(
                    selectedMonth = uiState.selectedMonth,
                    salaries = uiState.salaries,
                    categories = uiState.categories,
                    monthEntries = uiState.monthEntries,
                    allEntries = uiState.allEntries,
                    templates = uiState.templates,
                    allPayments = uiState.allPayments,
                    showMalayalamLabels = uiState.settings.showMalayalamLabels,
                    onPreviousMonth = viewModel::selectPreviousMonth,
                    onNextMonth = viewModel::selectNextMonth,
                    onExportFeedback = { msg ->
                        scope.launch {
                            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                        }
                    },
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
                    onRemindersToggle = viewModel::setRemindersEnabled,
                    onReminderLeadDaysChange = viewModel::setReminderLeadDays,
                    appLockState = appLockState,
                    onAutoLockTimeoutChange = viewModel::setAutoLockTimeoutKey,
                    onEnableAppLock = {
                        appLockSetupTitle = "Set up App Lock"
                        showAppLockSetup = true
                    },
                    onChangeAppLockPin = { appLockVerifyPurpose = "CHANGE" },
                    onDisableAppLock = { appLockVerifyPurpose = "DISABLE" },
                    onAppLockBiometricToggle = { enabled ->
                        if (enabled) appLockViewModel.setBiometricEnabled(true)
                        else appLockViewModel.setBiometricEnabled(false)
                    },
                    onOpenReportsExport = {
                        navController.navigate(OutflowTab.REPORTS.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenAbout = { navController.navigate(ROUTE_ABOUT) },
                    onOpenSecurity = { navController.navigate(ROUTE_SECURITY) },
                )
            }

            composable(ROUTE_SECURITY) {
                SecuritySettingsScreen(
                    settings = uiState.settings,
                    appLockState = appLockState,
                    onBack = { navController.popBackStack() },
                    onEnableAppLock = {
                        appLockSetupTitle = "Set up App Lock"
                        showAppLockSetup = true
                    },
                    onChangeAppLockPin = { appLockVerifyPurpose = "CHANGE" },
                    onDisableAppLock = { appLockVerifyPurpose = "DISABLE" },
                    onBiometricToggle = { enabled ->
                        appLockViewModel.setBiometricEnabled(enabled)
                    },
                    onScreenshotBlockingToggle = viewModel::setScreenshotBlockingEnabled,
                    onAutoLockTimeoutChange = viewModel::setAutoLockTimeoutKey,
                )
            }

            composable(ROUTE_ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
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
