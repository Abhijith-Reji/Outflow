package io.github.abhijithreji.outflow.feature.commitments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.abhijithreji.outflow.core.designsystem.LocalOutflowColors
import io.github.abhijithreji.outflow.core.designsystem.LocalScreenshotBlockingEnabled
import io.github.abhijithreji.outflow.core.designsystem.SecureModalBottomSheet
import io.github.abhijithreji.outflow.core.designsystem.currentSecureFlagPolicy
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.core.money.MoneyParseResult
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.schedule.ScheduleEngine
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FORM_DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CommitmentFormSheet(
    categories: List<Category>,
    showMalayalamLabels: Boolean,
    defaultDate: LocalDate,
    editingTemplate: CommitmentTemplate? = null,
    existingPayments: List<ScheduledPayment> = emptyList(),
    errorMessage: String? = null,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onCreate: (
        type: CommitmentType,
        title: String,
        categoryId: Long,
        institution: String?,
        firstTrackedDate: LocalDate,
        firstStatementMonth: MonthKey?,
        cadence: RecurrenceCadence,
        intervalDays: Int?,
        nominalDueDay: Int?,
        nominalStatementDay: Int?,
        amountPaise: Long,
        originalPrincipalPaise: Long?,
        annualRateBps: Int?,
        tenureMonths: Int?,
        priorPaidCount: Int,
        openingPrincipalOverridePaise: Long?,
        maturityDate: LocalDate?,
    ) -> Unit,
    onUpdateExisting: (
        templateId: Long,
        title: String,
        institution: String?,
        newAmountPaise: Long,
        newCadence: RecurrenceCadence,
        newNominalDueDay: Int?,
        newIntervalDays: Int?,
    ) -> Unit,
) {
    val isEditing = editingTemplate != null
    val supportedTypes = CommitmentType.entries
    var type by remember { mutableStateOf(editingTemplate?.type ?: CommitmentType.LOAN_EMI) }
    var title by remember { mutableStateOf(editingTemplate?.title ?: "") }
    var institution by remember { mutableStateOf(editingTemplate?.institution ?: "") }
    var amountText by remember { mutableStateOf(editingTemplate?.amountPaise?.let(Money::formatEditableRupees) ?: "") }
    var cadence by remember { mutableStateOf(editingTemplate?.cadence ?: RecurrenceCadence.MONTHLY) }
    var intervalText by remember { mutableStateOf(editingTemplate?.intervalDays?.toString() ?: "30") }
    var firstDueDate by remember { mutableStateOf(editingTemplate?.firstTrackedDate ?: defaultDate) }
    var dueDayText by remember {
        mutableStateOf((editingTemplate?.nominalDueDay ?: defaultDate.dayOfMonth).toString())
    }
    var statementDayText by remember {
        mutableStateOf((editingTemplate?.nominalStatementDay ?: defaultDate.dayOfMonth).toString())
    }
    var firstStatementMonthText by remember {
        mutableStateOf(editingTemplate?.firstStatementMonth?.value ?: MonthKey.fromDate(defaultDate).value)
    }
    var maturityDate by remember { mutableStateOf(editingTemplate?.maturityDate) }
    var pickingMaturity by remember { mutableStateOf(false) }
    var principalText by remember {
        mutableStateOf(editingTemplate?.originalPrincipalPaise?.let(Money::formatEditableRupees) ?: "")
    }
    var ratePercentText by remember {
        mutableStateOf(editingTemplate?.annualRateBps?.let { BigDecimal(it).movePointLeft(2).stripTrailingZeros().toPlainString() } ?: "")
    }
    var tenureText by remember { mutableStateOf(editingTemplate?.tenureMonths?.toString() ?: "") }
    var priorPaidText by remember { mutableStateOf(editingTemplate?.priorPaidCount?.toString() ?: "0") }
    var openingOverrideText by remember {
        mutableStateOf(editingTemplate?.openingPrincipalOverridePaise?.let(Money::formatEditableRupees) ?: "")
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val eligibleCategories = remember(categories, type) {
        categories.filter { cat ->
            !cat.isArchived && when (type) {
                CommitmentType.LOAN_EMI, CommitmentType.GOLD_LOAN, CommitmentType.CREDIT_CARD ->
                    cat.type == CategoryType.COMMITMENT
                CommitmentType.RD -> cat.type == CategoryType.SAVINGS
                CommitmentType.CUSTOM -> cat.type == CategoryType.COMMITMENT || cat.type == CategoryType.SAVINGS
            }
        }
    }
    var selectedCategoryId by remember(eligibleCategories, editingTemplate) {
        mutableStateOf(editingTemplate?.categoryId ?: eligibleCategories.firstOrNull()?.id)
    }

    val effectiveCadence = if (type == CommitmentType.CUSTOM || type == CommitmentType.GOLD_LOAN) cadence else RecurrenceCadence.MONTHLY
    val blockingEnabled = LocalScreenshotBlockingEnabled.current
    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = firstDueDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            properties = DialogProperties(securePolicy = currentSecureFlagPolicy(blockingEnabled)),
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            firstDueDate = picked
                            dueDayText = picked.dayOfMonth.toString()
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    if (pickingMaturity) {
        val initDate = maturityDate ?: firstDueDate.plusYears(1)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickingMaturity = false },
            properties = DialogProperties(securePolicy = currentSecureFlagPolicy(blockingEnabled)),
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        maturityDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    pickingMaturity = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingMaturity = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    val parsedAmountForPreview = (Money.parseRupeesToPaise(amountText, allowZero = false) as? MoneyParseResult.Success)?.paise
    val parsedDueDay = dueDayText.toIntOrNull()?.takeIf { it in 1..31 }
    val parsedInterval = intervalText.toIntOrNull()?.takeIf { it > 0 }
    val termsPreview = remember(editingTemplate, existingPayments, parsedAmountForPreview, effectiveCadence, parsedDueDay, parsedInterval) {
        if (editingTemplate != null && parsedAmountForPreview != null) {
            ScheduleEngine.previewTermsEdit(
                current = editingTemplate,
                existing = existingPayments,
                newAmountPaise = parsedAmountForPreview,
                newCadence = effectiveCadence,
                newNominalDueDay = if (effectiveCadence == RecurrenceCadence.CUSTOM_DAYS) null else parsedDueDay,
                newIntervalDays = if (effectiveCadence == RecurrenceCadence.CUSTOM_DAYS) parsedInterval else null,
                today = defaultDate,
            )
        } else null
    }

    SecureModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (isEditing) "Edit ${editingTemplate.title}" else "New commitment",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            )

            if (!isEditing) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    supportedTypes.forEach { candidate ->
                        FilterChip(
                            selected = type == candidate,
                            onClick = {
                                type = candidate
                                if (candidate != CommitmentType.CUSTOM) cadence = RecurrenceCadence.MONTHLY
                                localError = null
                            },
                            label = { Text(candidate.label) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it; localError = null },
                label = { Text("Title") },
                placeholder = { Text(if (type == CommitmentType.LOAN_EMI) "e.g. Car Loan" else "e.g. Monthly RD") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = institution,
                onValueChange = { institution = it },
                label = { Text("Institution (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (!isEditing) {
                Text("Category", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    eligibleCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text("${cat.displayName(showMalayalamLabels)} · ${cat.type.label}") },
                        )
                    }
                }
            }

            if (type != CommitmentType.CREDIT_CARD) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; localError = null },
                    label = {
                        Text(
                            when (type) {
                                CommitmentType.LOAN_EMI -> "Monthly EMI (₹)"
                                CommitmentType.GOLD_LOAN -> "Lender periodic interest (₹)"
                                CommitmentType.RD -> "Monthly contribution (₹)"
                                else -> "Amount (₹)"
                            },
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (!isEditing) {
                OutlinedTextField(
                    value = firstStatementMonthText,
                    onValueChange = { firstStatementMonthText = it; localError = null },
                    label = { Text("First statement month (YYYY-MM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = statementDayText,
                    onValueChange = { statementDayText = it; localError = null },
                    label = { Text("Statement day (1–31)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (type == CommitmentType.CUSTOM || type == CommitmentType.GOLD_LOAN) {
                Text("Cadence", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecurrenceCadence.entries.forEach { c ->
                        FilterChip(
                            selected = cadence == c,
                            onClick = { cadence = c },
                            label = { Text(c.label) },
                        )
                    }
                }
                if (cadence == RecurrenceCadence.CUSTOM_DAYS) {
                    OutlinedTextField(
                        value = intervalText,
                        onValueChange = { intervalText = it },
                        label = { Text("Interval (days)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (effectiveCadence != RecurrenceCadence.CUSTOM_DAYS) {
                OutlinedTextField(
                    value = dueDayText,
                    onValueChange = { dueDayText = it },
                    label = { Text("Nominal due day (1–31)") },
                    supportingText = {
                        Text("Day 31 clamps to Feb 28/29 and returns to Mar 31 in longer months.")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (!isEditing) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(
                                text = "First tracked due: ${firstDueDate.format(FORM_DATE_FORMAT)}",
                                style = MaterialTheme.typography.bodyMedium.tabularNums(),
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        }
                        Text("Change", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            if (!isEditing && (type == CommitmentType.LOAN_EMI || type == CommitmentType.GOLD_LOAN)) {
                OutlinedTextField(
                    value = principalText,
                    onValueChange = { principalText = it },
                    label = { Text(if (type == CommitmentType.GOLD_LOAN) "Original gold loan principal (₹)" else "Original loan principal (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = ratePercentText,
                    onValueChange = { ratePercentText = it },
                    label = { Text("Annual interest rate (%)") },
                    placeholder = { Text("e.g. 9.50") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (type == CommitmentType.LOAN_EMI) {
                    OutlinedTextField(
                        value = openingOverrideText,
                        onValueChange = { openingOverrideText = it },
                        label = { Text("Lender opening balance ₹ (optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickingMaturity = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Maturity date (optional): ${maturityDate?.format(FORM_DATE_FORMAT) ?: "Not set"}",
                                style = MaterialTheme.typography.bodyMedium.tabularNums(),
                            )
                            Text("Set", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            if (!isEditing && (type == CommitmentType.LOAN_EMI || type == CommitmentType.RD)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tenureText,
                        onValueChange = { tenureText = it },
                        label = { Text("Tenure (months)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = priorPaidText,
                        onValueChange = { priorPaidText = it },
                        label = { Text("Already paid") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (isEditing && termsPreview != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LocalOutflowColors.current.warningContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Schedule edit preview",
                            style = MaterialTheme.typography.labelLarge,
                            color = LocalOutflowColors.current.warning,
                        )
                        Text(
                            text = "Keeps ${termsPreview.preservedOccurrencesCount} past/paid/adjusted row(s). Replaces ${termsPreview.replacedPendingIds.size} future pending row(s).",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalOutflowColors.current.onWarningContainer,
                        )
                        if (termsPreview.previewDates.isNotEmpty()) {
                            Text(
                                text = "Next dates: " + termsPreview.previewDates.joinToString(", ") { it.format(FORM_DATE_FORMAT) },
                                style = MaterialTheme.typography.bodySmall.tabularNums(),
                                color = LocalOutflowColors.current.onWarningContainer,
                            )
                        }
                    }
                }
            }

            val displayError = localError ?: errorMessage
            if (displayError != null) {
                Text(displayError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Button(
                enabled = !isSaving,
                onClick = {
                    val amountPaise = if (type == CommitmentType.CREDIT_CARD) 0L else {
                        (Money.parseRupeesToPaise(amountText, allowZero = false) as? MoneyParseResult.Success)?.paise
                            ?: run { localError = "Enter a positive rupee amount."; return@Button }
                    }
                    if (title.isBlank()) {
                        localError = "Title cannot be blank."
                        return@Button
                    }
                    val dueDay = if (effectiveCadence == RecurrenceCadence.CUSTOM_DAYS) null else {
                        dueDayText.toIntOrNull()?.takeIf { it in 1..31 }
                            ?: run { localError = "Due day must be between 1 and 31."; return@Button }
                    }
                    val interval = if (effectiveCadence == RecurrenceCadence.CUSTOM_DAYS) {
                        intervalText.toIntOrNull()?.takeIf { it > 0 }
                            ?: run { localError = "Enter a positive day interval."; return@Button }
                    } else null

                    if (editingTemplate != null) {
                        onUpdateExisting(
                            editingTemplate.id,
                            title.trim(),
                            institution.trim().ifEmpty { null },
                            amountPaise,
                            effectiveCadence,
                            dueDay,
                            interval,
                        )
                    } else {
                        val catId = selectedCategoryId ?: run { localError = "Select a category."; return@Button }
                        if (type != CommitmentType.CREDIT_CARD &&
                            !ScheduleEngine.isValidInitialFirstDue(firstDueDate, effectiveCadence, dueDay)
                        ) {
                            localError = "First due date must match nominal due day $dueDay (clamped for short months)."
                            return@Button
                        }
                        val stmtMonth = if (type == CommitmentType.CREDIT_CARD) {
                            runCatching { MonthKey.parse(firstStatementMonthText) }.getOrNull()
                                ?: run { localError = "Statement month must be YYYY-MM."; return@Button }
                        } else null
                        val stmtDay = if (type == CommitmentType.CREDIT_CARD) {
                            statementDayText.toIntOrNull()?.takeIf { it in 1..31 }
                                ?: run { localError = "Statement day must be between 1 and 31."; return@Button }
                        } else null
                        val tenure = if (type == CommitmentType.LOAN_EMI || type == CommitmentType.RD) {
                            tenureText.toIntOrNull()?.takeIf { it > 0 }
                                ?: run { localError = "Enter a positive tenure in months."; return@Button }
                        } else null
                        val priorPaid = if (type == CommitmentType.LOAN_EMI || type == CommitmentType.RD) {
                            priorPaidText.toIntOrNull()?.takeIf { tenure != null && it in 0..tenure }
                                ?: run { localError = "Already paid must be between 0 and $tenure."; return@Button }
                        } else 0
                        val originalPrincipal = if (type == CommitmentType.LOAN_EMI || type == CommitmentType.GOLD_LOAN) {
                            (Money.parseRupeesToPaise(principalText, allowZero = false) as? MoneyParseResult.Success)?.paise
                                ?: run { localError = "Enter a positive original principal."; return@Button }
                        } else null
                        val rateBps = if (type == CommitmentType.LOAN_EMI || type == CommitmentType.GOLD_LOAN) {
                            runCatching { BigDecimal(ratePercentText.trim()).movePointRight(2).intValueExact() }
                                .getOrNull()?.takeIf { it >= 0 }
                                ?: run { localError = "Enter a valid annual interest rate (e.g. 9.5)."; return@Button }
                        } else null
                        val openingOverride = if (type == CommitmentType.LOAN_EMI && openingOverrideText.isNotBlank()) {
                            (Money.parseRupeesToPaise(openingOverrideText, allowZero = false) as? MoneyParseResult.Success)?.paise
                                ?: run { localError = "Opening balance must be positive."; return@Button }
                        } else null

                        onCreate(
                            type,
                            title.trim(),
                            catId,
                            institution.trim().ifEmpty { null },
                            firstDueDate,
                            stmtMonth,
                            effectiveCadence,
                            interval,
                            dueDay,
                            stmtDay,
                            amountPaise,
                            originalPrincipal,
                            rateBps,
                            tenure,
                            priorPaid,
                            openingOverride,
                            if (type == CommitmentType.GOLD_LOAN) maturityDate else null,
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (isSaving) "Saving..." else if (isEditing) "Save changes" else "Create commitment")
            }
        }
    }
}
