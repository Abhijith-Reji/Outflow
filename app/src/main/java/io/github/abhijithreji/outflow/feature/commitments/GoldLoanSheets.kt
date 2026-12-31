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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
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
import io.github.abhijithreji.outflow.core.designsystem.SecureDialog
import io.github.abhijithreji.outflow.core.designsystem.SecureModalBottomSheet
import io.github.abhijithreji.outflow.core.designsystem.currentSecureFlagPolicy
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.core.money.MoneyParseResult
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.schedule.GoldInterestDueSummary
import io.github.abhijithreji.outflow.domain.schedule.GoldLoanEngine
import io.github.abhijithreji.outflow.domain.schedule.ScheduleEngine
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val GOLD_FMT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GoldPartPaymentSheet(
    template: CommitmentTemplate,
    outstandingPrincipalPaise: Long,
    openDues: List<GoldInterestDueSummary>,
    prefilledParentDueId: Long? = null,
    editingPart: ScheduledPayment? = null,
    initialMethod: PaymentMethod = PaymentMethod.UPI,
    today: LocalDate,
    isSaving: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        totalAmountPaise: Long,
        interestPaise: Long,
        principalPaise: Long,
        parentDueId: Long?,
        paidDate: LocalDate,
        method: PaymentMethod,
    ) -> Unit,
    onDeletePart: (() -> Unit)? = null,
) {
    val semantic = LocalOutflowColors.current
    val prefillSummary = openDues.firstOrNull { it.scheduledDue.id == (editingPart?.parentInterestPaymentId ?: prefilledParentDueId) }
    var selectedParentId by remember(editingPart?.id, prefilledParentDueId) {
        mutableStateOf(editingPart?.parentInterestPaymentId ?: prefilledParentDueId)
    }
    var interestText by remember(editingPart?.id, prefilledParentDueId) {
        mutableStateOf(
            when {
                editingPart != null -> Money.formatEditableRupees(editingPart.interestPaise ?: 0L)
                prefillSummary != null -> Money.formatEditableRupees(prefillSummary.remainingInterestPaise)
                else -> "0"
            },
        )
    }
    var principalText by remember(editingPart?.id) {
        mutableStateOf(
            editingPart?.principalPaise?.let(Money::formatEditableRupees) ?: "0",
        )
    }
    var paidDate by remember(editingPart?.id) { mutableStateOf(editingPart?.paidDate ?: today) }
    var method by remember(editingPart?.id) { mutableStateOf(initialMethod) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val parsedInterest = (Money.parseRupeesToPaise(interestText, allowZero = true) as? MoneyParseResult.Success)?.paise ?: 0L
    val parsedPrincipal = (Money.parseRupeesToPaise(principalText, allowZero = true) as? MoneyParseResult.Success)?.paise ?: 0L
    val totalPaise = runCatching { Money.checkedAdd(parsedInterest, parsedPrincipal) }.getOrDefault(0L)
    val projectedPrincipal = (outstandingPrincipalPaise - parsedPrincipal).coerceAtLeast(0L)
    val selectedSummary = openDues.firstOrNull { it.scheduledDue.id == selectedParentId }

    if (showDeleteConfirm) {
        SecureDialog(onDismissRequest = { showDeleteConfirm = false }) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Delete gold part-payment?", style = MaterialTheme.typography.titleLarge, color = semantic.error)
                    Text(
                        "Removes the linked ledger entry, reopens allocated interest, and recomputes outstanding principal.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
                        Spacer(Modifier.size(8.dp))
                        Button(
                            onClick = {
                                showDeleteConfirm = false
                                onDeletePart?.invoke()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = semantic.error),
                        ) { Text("Delete") }
                    }
                }
            }
        }
    }

    val blockingEnabled = LocalScreenshotBlockingEnabled.current
    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = paidDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            properties = DialogProperties(securePolicy = currentSecureFlagPolicy(blockingEnabled)),
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            if (picked <= today) paidDate = picked else localError = "Payment date cannot be in the future."
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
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
                text = when {
                    editingPart != null -> "Edit gold payment"
                    prefilledParentDueId != null -> "Pay gold loan interest"
                    else -> "Record gold part-payment"
                },
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = "If one bank payment covers multiple interest dues, record one allocation per due with the same date and method.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Total payment", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Money.formatInr(totalPaise), style = MaterialTheme.typography.titleLarge.tabularNums().copy(fontWeight = FontWeight.Bold))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Principal after payment", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${Money.formatInr(outstandingPrincipalPaise)} → ${Money.formatInr(projectedPrincipal)}",
                            style = MaterialTheme.typography.bodyMedium.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = interestText,
                    onValueChange = { interestText = it; localError = null },
                    label = { Text("Interest (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = principalText,
                    onValueChange = { principalText = it; localError = null },
                    label = { Text("Principal (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Text("Scheduled interest due (for interest portion)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = selectedParentId == null,
                    onClick = { selectedParentId = null; interestText = "0" },
                    label = { Text("None (principal only)") },
                )
                openDues.forEach { summary ->
                    FilterChip(
                        selected = selectedParentId == summary.scheduledDue.id,
                        onClick = {
                            selectedParentId = summary.scheduledDue.id
                            if (parsedInterest == 0L) {
                                interestText = Money.formatEditableRupees(summary.remainingInterestPaise)
                            }
                        },
                        label = {
                            Text("${summary.scheduledDue.dueDate.format(GOLD_FMT)} · ${Money.formatInr(summary.remainingInterestPaise)} left")
                        },
                    )
                }
            }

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
                        Text("Paid date: ${paidDate.format(GOLD_FMT)}", style = MaterialTheme.typography.bodyMedium.tabularNums(), modifier = Modifier.padding(start = 10.dp))
                    }
                    Text("Change", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaymentMethod.entries.forEach { candidate ->
                    FilterChip(selected = method == candidate, onClick = { method = candidate }, label = { Text(candidate.label) })
                }
            }

            val displayError = localError ?: errorMessage
            if (displayError != null) {
                Text(displayError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Button(
                enabled = !isSaving,
                onClick = {
                    val iRes = Money.parseRupeesToPaise(interestText, allowZero = true)
                    val pRes = Money.parseRupeesToPaise(principalText, allowZero = true)
                    if (iRes !is MoneyParseResult.Success || pRes !is MoneyParseResult.Success) {
                        localError = "Enter valid non-negative interest and principal amounts."
                        return@Button
                    }
                    val total = Money.checkedAdd(iRes.paise, pRes.paise)
                    val validation = GoldLoanEngine.validatePartPaymentAmounts(
                        totalAmountPaise = total,
                        interestPaise = iRes.paise,
                        principalPaise = pRes.paise,
                        outstandingPrincipalPaise = outstandingPrincipalPaise,
                        selectedDueRemainingPaise = if (iRes.paise > 0L) selectedSummary?.remainingInterestPaise else null,
                    )
                    if (validation != null) {
                        localError = validation
                        return@Button
                    }
                    onSubmit(
                        total,
                        iRes.paise,
                        pRes.paise,
                        if (iRes.paise > 0L) selectedParentId else null,
                        paidDate,
                        method,
                    )
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (isSaving) "Saving..." else if (editingPart != null) "Save changes" else "Post payment")
            }

            if (editingPart != null && onDeletePart != null) {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    enabled = !isSaving,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.error),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Delete payment")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoldRenewMaturitySheet(
    template: CommitmentTemplate,
    payments: List<ScheduledPayment>,
    isSaving: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (newMaturity: LocalDate, renewedFirstDue: LocalDate) -> Unit,
) {
    val oldMaturity = template.maturityDate ?: return
    val outstanding = remember(template, payments) { GoldLoanEngine.outstandingPrincipalPaise(template, payments) }
    val openInterestCount = remember(payments) {
        GoldLoanEngine.summarizeInterestDues(payments).count { it.effectiveStatus == PaymentStatus.PENDING }
    }
    var newMaturity by remember { mutableStateOf(oldMaturity.plusYears(1)) }
    var renewedFirstDue by remember {
        mutableStateOf(
            if (template.cadence == RecurrenceCadence.CUSTOM_DAYS) {
                oldMaturity.plusDays((template.intervalDays ?: 30).toLong()).coerceAtMost(newMaturity)
            } else {
                val nominalDay = template.nominalDueDay ?: template.firstTrackedDate.dayOfMonth
                val nextYm = java.time.YearMonth.from(oldMaturity).plusMonths(1)
                ScheduleEngine.clampDayToMonth(nextYm, nominalDay)
            },
        )
    }
    var pickingMaturity by remember { mutableStateOf(false) }
    var pickingFirstDue by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val blockingEnabled = LocalScreenshotBlockingEnabled.current

    if (pickingMaturity) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = newMaturity.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    return d > oldMaturity
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingMaturity = false },
            properties = DialogProperties(securePolicy = currentSecureFlagPolicy(blockingEnabled)),
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        newMaturity = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    pickingMaturity = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingMaturity = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    if (pickingFirstDue) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = renewedFirstDue.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    // For calendar cadences, offer ONLY dates matching existing nominal dueDay clamped to month-end.
                    return GoldLoanEngine.isValidRenewedFirstDue(template, d, newMaturity)
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingFirstDue = false },
            properties = DialogProperties(securePolicy = currentSecureFlagPolicy(blockingEnabled)),
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        renewedFirstDue = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        localError = null
                    }
                    pickingFirstDue = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingFirstDue = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    val previewDates = remember(renewedFirstDue, newMaturity, template) {
        if (GoldLoanEngine.isValidRenewedFirstDue(template, renewedFirstDue, newMaturity)) {
            (0..2).mapNotNull { step ->
                val d = ScheduleEngine.dateAtStep(renewedFirstDue, template.cadence, template.nominalDueDay, template.intervalDays, step)
                if (d <= newMaturity) d else null
            }
        } else emptyList()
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
            Text("Renew maturity", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
            Text(
                text = "Extends this template in place while preserving ${Money.formatInr(outstanding)} principal, $openInterestCount open interest due(s), and payment history.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Previous maturity: ${oldMaturity.format(GOLD_FMT)} · Cadence: ${template.cadence.label}",
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable { pickingMaturity = true },
            ) {
                Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("New maturity: ${newMaturity.format(GOLD_FMT)}", style = MaterialTheme.typography.bodyMedium.tabularNums())
                    Text("Change", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable { pickingFirstDue = true },
            ) {
                Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("First renewed due: ${renewedFirstDue.format(GOLD_FMT)}", style = MaterialTheme.typography.bodyMedium.tabularNums())
                    Text("Change", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            Text(
                text = if (template.cadence == RecurrenceCadence.CUSTOM_DAYS) {
                    "Any date in range is allowed; keeps the ${template.intervalDays}-day interval."
                } else {
                    "Only nominal due day ${template.nominalDueDay ?: template.firstTrackedDate.dayOfMonth} (clamped to month-end) is enabled. Use Edit Schedule to change the due day."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (previewDates.isNotEmpty()) {
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Renewed schedule preview: ${previewDates.joinToString(" → ") { it.format(GOLD_FMT) }}",
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            val err = localError ?: errorMessage
            if (err != null) Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)

            Button(
                enabled = !isSaving,
                onClick = {
                    val v = GoldLoanEngine.validateRenewal(template, payments, newMaturity, renewedFirstDue)
                    if (v != null) { localError = v; return@Button }
                    onConfirm(newMaturity, renewedFirstDue)
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (isSaving) "Renewing..." else "Confirm renewal")
            }
        }
    }
}
