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
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.schedule.EmiCalculator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PAY_DATE_FMT = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PaymentActionSheet(
    template: CommitmentTemplate,
    payment: ScheduledPayment,
    allTemplatePayments: List<ScheduledPayment>,
    isEditMode: Boolean,
    initialMethod: PaymentMethod = PaymentMethod.BANK_TRANSFER,
    today: LocalDate,
    isSaving: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        amountPaise: Long,
        paidDate: LocalDate,
        method: PaymentMethod,
        principalPaise: Long?,
        interestPaise: Long?,
        isEstimated: Boolean,
    ) -> Unit,
    onDeleteLinked: (() -> Unit)? = null,
) {
    val semantic = LocalOutflowColors.current
    var amountText by remember(payment.id) {
        mutableStateOf((payment.amountPaise ?: template.amountPaise).let(Money::formatEditableRupees))
    }
    var paidDate by remember(payment.id) { mutableStateOf(payment.paidDate ?: today) }
    var method by remember(payment.id) { mutableStateOf(initialMethod) }
    var useLenderOverride by remember(payment.id) {
        mutableStateOf(isEditMode && !payment.isEstimated && payment.principalPaise != null)
    }
    var lenderPrincipalText by remember(payment.id) {
        mutableStateOf(payment.principalPaise?.let(Money::formatEditableRupees) ?: "")
    }
    var lenderInterestText by remember(payment.id) {
        mutableStateOf(payment.interestPaise?.let(Money::formatEditableRupees) ?: "")
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val openingPrincipal = remember(template, allTemplatePayments, payment.id) {
        if (template.type == CommitmentType.LOAN_EMI) {
            EmiCalculator.currentOutstandingPrincipalPaise(template, allTemplatePayments, excludePaymentId = payment.id)
        } else 0L
    }
    val parsedAmount = (Money.parseRupeesToPaise(amountText, allowZero = false) as? MoneyParseResult.Success)?.paise
    val isFinal = template.tenureMonths != null && payment.installmentNumber == template.tenureMonths
    val estimate = remember(template, openingPrincipal, parsedAmount, isFinal) {
        if (template.type == CommitmentType.LOAN_EMI && parsedAmount != null) {
            EmiCalculator.estimateSplit(
                openingPrincipalPaise = openingPrincipal,
                paymentPaise = parsedAmount,
                annualRateBps = template.annualRateBps ?: 0,
                isFinalInstallment = isFinal,
            )
        } else null
    }

    if (showDeleteConfirm) {
        SecureDialog(onDismissRequest = { showDeleteConfirm = false }) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Delete linked payment?", style = MaterialTheme.typography.titleLarge, color = semantic.error)
                    Text(
                        "Deletes the ledger entry and reopens the ${payment.dueDate.format(PAY_DATE_FMT)} due in one transaction. Undo will be available right after.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
                        Spacer(Modifier.size(8.dp))
                        Button(
                            onClick = {
                                showDeleteConfirm = false
                                onDeleteLinked?.invoke()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = semantic.error),
                        ) { Text("Delete payment") }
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
                            if (picked <= today) {
                                paidDate = picked
                                localError = null
                            } else {
                                localError = "Payment date cannot be in the future."
                            }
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
                text = if (isEditMode) "Edit linked payment" else "Mark as paid",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            // Summary card matching Stitch 05-02
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val headerTitle = buildString {
                            append(template.title)
                            payment.installmentNumber?.let { append(" · #$it") }
                        }
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text(
                                text = template.type.label,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = parsedAmount?.let(Money::formatInr) ?: Money.formatInr(payment.amountPaise ?: template.amountPaise),
                        style = MaterialTheme.typography.headlineLarge.tabularNums().copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    val dueMeta = buildString {
                        append("Original due: ${payment.dueDate.format(PAY_DATE_FMT)}")
                        template.institution?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                    }
                    Text(
                        text = dueMeta,
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; localError = null },
                label = { Text("Payment amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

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
                            text = "Paid date: ${paidDate.format(PAY_DATE_FMT)}",
                            style = MaterialTheme.typography.bodyMedium.tabularNums(),
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                    Text("Change", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            Text("Payment method", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaymentMethod.entries.forEach { candidate ->
                    FilterChip(
                        selected = method == candidate,
                        onClick = { method = candidate },
                        label = { Text(candidate.label) },
                    )
                }
            }

            if (template.type == CommitmentType.LOAN_EMI && estimate != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (estimate.isInsufficientEmi || estimate.hasResidualAfterFinal) semantic.warningContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("Split preview", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                if (!useLenderOverride) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = semantic.warningContainer,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Default.Calculate, contentDescription = null, tint = semantic.warning, modifier = Modifier.size(12.dp))
                                            Text("Estimated", style = MaterialTheme.typography.labelSmall, color = semantic.warning)
                                        }
                                    }
                                }
                            }
                            TextButton(
                                onClick = {
                                    val checked = !useLenderOverride
                                    useLenderOverride = checked
                                    if (checked && lenderPrincipalText.isBlank()) {
                                        lenderPrincipalText = Money.formatEditableRupees(estimate.principalPaise)
                                        lenderInterestText = Money.formatEditableRupees(estimate.interestPaise)
                                    }
                                },
                            ) {
                                Text(if (useLenderOverride) "Use estimate" else "Edit lender figures")
                            }
                        }

                        if (!useLenderOverride) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Principal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = Money.formatInr(estimate.principalPaise),
                                        style = MaterialTheme.typography.titleSmall.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Interest", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = Money.formatInr(estimate.interestPaise),
                                        style = MaterialTheme.typography.titleSmall.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                            Text(
                                text = "Remaining principal: ${Money.formatInr(estimate.remainingPrincipalPaise)}",
                                style = MaterialTheme.typography.bodySmall.tabularNums(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = lenderPrincipalText,
                                    onValueChange = { lenderPrincipalText = it; localError = null },
                                    label = { Text("Principal (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = lenderInterestText,
                                    onValueChange = { lenderInterestText = it; localError = null },
                                    label = { Text("Interest (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        if (estimate.isInsufficientEmi || estimate.hasResidualAfterFinal) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = semantic.warning, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (estimate.isInsufficientEmi) {
                                        "EMI does not cover estimated interest (${Money.formatInr(estimate.rawInterestPaise)}). Enter lender figures if needed."
                                    } else {
                                        "Estimated balance remains after final installment (${Money.formatInr(estimate.remainingPrincipalPaise)})."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.warning,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Accounting note matching Stitch 05-02
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Spending counts on actual payment date; clears original due month.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val displayError = localError ?: errorMessage
            if (displayError != null) {
                Text(displayError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Button(
                enabled = !isSaving,
                onClick = {
                    val paise = (Money.parseRupeesToPaise(amountText, allowZero = false) as? MoneyParseResult.Success)?.paise
                        ?: run { localError = "Enter a valid positive payment amount."; return@Button }
                    if (paidDate > today) {
                        localError = "Payment date cannot be in the future."
                        return@Button
                    }
                    if (template.type == CommitmentType.LOAN_EMI) {
                        if (useLenderOverride) {
                            val p = (Money.parseRupeesToPaise(lenderPrincipalText, allowZero = true) as? MoneyParseResult.Success)?.paise
                                ?: run { localError = "Enter valid lender principal."; return@Button }
                            val i = (Money.parseRupeesToPaise(lenderInterestText, allowZero = true) as? MoneyParseResult.Success)?.paise
                                ?: run { localError = "Enter valid lender interest."; return@Button }
                            EmiCalculator.validateManualSplit(paise, p, i, openingPrincipal)?.let {
                                localError = it
                                return@Button
                            }
                            onSubmit(paise, paidDate, method, p, i, false)
                        } else {
                            val est = estimate ?: return@Button
                            onSubmit(paise, paidDate, method, est.principalPaise, est.interestPaise, true)
                        }
                    } else {
                        onSubmit(paise, paidDate, method, null, null, false)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(if (isSaving) "Saving..." else if (isEditMode) "Save payment" else "Confirm payment")
            }

            if (isEditMode && onDeleteLinked != null) {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    enabled = !isSaving,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Delete payment & reopen due")
                }
            }
        }
    }
}
