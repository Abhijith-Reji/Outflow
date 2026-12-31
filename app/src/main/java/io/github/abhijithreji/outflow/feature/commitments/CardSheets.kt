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
import io.github.abhijithreji.outflow.core.designsystem.LocalScreenshotBlockingEnabled
import io.github.abhijithreji.outflow.core.designsystem.SecureDialog
import io.github.abhijithreji.outflow.core.designsystem.SecureModalBottomSheet
import io.github.abhijithreji.outflow.core.designsystem.currentSecureFlagPolicy
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.core.money.MoneyParseResult
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CARD_FMT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardStatementEditDialog(
    statement: ScheduledPayment,
    onDismiss: () -> Unit,
    onSave: (amountPaise: Long?, actualDueDate: LocalDate) -> Unit,
) {
    var amountText by remember { mutableStateOf(statement.amountPaise?.let(Money::formatEditableRupees) ?: "") }
    var dueDate by remember { mutableStateOf(statement.dueDate) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val blockingEnabled = LocalScreenshotBlockingEnabled.current

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = dueDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            properties = DialogProperties(securePolicy = currentSecureFlagPolicy(blockingEnabled)),
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { dueDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    SecureDialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Statement ${statement.cardStatementMonth?.displayLabel() ?: ""}", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorText = null },
                    label = { Text("Statement amount in ₹ (blank = unknown, 0 = nil)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true },
                ) {
                    Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Actual due date: ${dueDate.format(CARD_FMT)}", style = MaterialTheme.typography.bodyMedium.tabularNums())
                        Text("Change", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (errorText != null) Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.size(8.dp))
                    Button(onClick = {
                        val parsed = if (amountText.isBlank()) null else {
                            when (val r = Money.parseRupeesToPaise(amountText, allowZero = true)) {
                                is MoneyParseResult.Success -> r.paise
                                is MoneyParseResult.Error -> { errorText = "Enter a valid non-negative amount or leave blank."; return@Button }
                            }
                        }
                        onSave(parsed, dueDate)
                    }) { Text("Save") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CardSettleSheet(
    card: CommitmentTemplate,
    statement: ScheduledPayment,
    today: LocalDate,
    isSaving: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (paidDate: LocalDate, method: PaymentMethod) -> Unit,
) {
    val amount = statement.amountPaise ?: return
    var paidDate by remember { mutableStateOf(today) }
    var method by remember { mutableStateOf(PaymentMethod.BANK_TRANSFER) }
    var showDatePicker by remember { mutableStateOf(false) }
    val blockingEnabled = LocalScreenshotBlockingEnabled.current

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = paidDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            properties = DialogProperties(securePolicy = currentSecureFlagPolicy(blockingEnabled)),
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val picked = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        if (picked <= today) paidDate = picked
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    SecureModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Settle statement", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
            Text(
                text = "${card.title} · ${statement.cardStatementMonth?.displayLabel() ?: ""} · ${Money.formatInr(amount)}",
                style = MaterialTheme.typography.titleMedium.tabularNums(),
            )
            Text(
                text = if (amount == 0L) {
                    "A ₹0 statement marks settled with no Ledger entry."
                } else {
                    "Creates a Settlement row in Ledger and clears this statement's card cash due. Spent, Saved, Still due, category caps, and Safe to spend stay unchanged."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true },
            ) {
                Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text("Settlement date: ${paidDate.format(CARD_FMT)}", style = MaterialTheme.typography.bodyMedium.tabularNums(), modifier = Modifier.padding(start = 10.dp))
                    }
                    Text("Change", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (amount > 0L) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentMethod.entries.forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.label) })
                    }
                }
            }
            if (errorMessage != null) Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Button(
                enabled = !isSaving,
                onClick = { onConfirm(paidDate, method) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text(if (isSaving) "Settling..." else if (amount == 0L) "Mark ₹0 settled" else "Record settlement") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OpeningCardBalanceSheet(
    card: CommitmentTemplate,
    categories: List<Category>,
    showMalayalamLabels: Boolean,
    existing: ExpenseEntry?,
    defaultDate: LocalDate,
    isSaving: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onSave: (amountPaise: Long, categoryId: Long, date: LocalDate) -> Unit,
) {
    val expenseCategories = remember(categories) {
        categories.filter { !it.isArchived && it.type == CategoryType.EXPENSE }
    }
    var amountText by remember { mutableStateOf(existing?.amountPaise?.let(Money::formatEditableRupees) ?: "") }
    var categoryId by remember(expenseCategories) { mutableStateOf(existing?.categoryId ?: expenseCategories.firstOrNull()?.id) }
    var date by remember { mutableStateOf(existing?.date ?: defaultDate) }
    var showDatePicker by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val blockingEnabled = LocalScreenshotBlockingEnabled.current

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            properties = DialogProperties(securePolicy = currentSecureFlagPolicy(blockingEnabled)),
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    SecureModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Opening card balance", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
            Text(
                text = "For ${card.title}. Covers older purchases missing from Ledger; you still settle the full statement separately.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; localError = null },
                label = { Text("Missing purchases amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Expense category", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                expenseCategories.forEach { cat ->
                    FilterChip(
                        selected = categoryId == cat.id,
                        onClick = { categoryId = cat.id },
                        label = { Text(cat.displayName(showMalayalamLabels)) },
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true },
            ) {
                Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(date.format(CARD_FMT), style = MaterialTheme.typography.bodyMedium.tabularNums())
                    Text("Change", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            Text(
                text = "This amount counts as spending in ${MonthKey.fromDate(date).displayLabel()}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            val err = localError ?: errorMessage
            if (err != null) Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Button(
                enabled = !isSaving,
                onClick = {
                    val paise = (Money.parseRupeesToPaise(amountText, allowZero = false) as? MoneyParseResult.Success)?.paise
                        ?: run { localError = "Enter a positive rupee amount."; return@Button }
                    val cat = categoryId ?: run { localError = "Select an Expense category."; return@Button }
                    onSave(paise, cat, date)
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text(if (isSaving) "Saving..." else "Save opening balance") }
        }
    }
}
