package io.github.abhijithreji.outflow.feature.commitments

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import io.github.abhijithreji.outflow.core.designsystem.LocalOutflowColors
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.SecureDialog
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.core.money.MoneyParseResult
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.schedule.GoldLoanEngine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CG_FMT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDetailScreen(
    card: CommitmentTemplate,
    statements: List<ScheduledPayment>,
    category: Category?,
    openingBalance: ExpenseEntry?,
    today: LocalDate,
    onBack: () -> Unit,
    onEditStatement: (ScheduledPayment) -> Unit,
    onSettleStatement: (ScheduledPayment) -> Unit,
    onOpenOpeningBalance: () -> Unit,
) {
    val semantic = LocalOutflowColors.current
    var historyExpanded by remember { mutableStateOf(true) }
    val unpaid = remember(statements) { statements.filter { it.status == PaymentStatus.PENDING }.sortedBy { it.dueDate } }
    val paid = remember(statements) { statements.filter { it.status == PaymentStatus.PAID }.sortedByDescending { it.paidDate ?: it.dueDate } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text(card.title) },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp).animateContentSize(tween(220, easing = FastOutSlowInEasing)),
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutflowCard {
                    Text(card.institution ?: "Credit Card", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Statement day ${card.nominalStatementDay ?: "—"} · Due day ${card.nominalDueDay ?: "—"} · ${category?.name ?: "Credit Card"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Card statements and settlements stay outside Safe to spend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onOpenOpeningBalance, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            if (openingBalance != null) "Edit opening balance (${Money.formatInr(openingBalance.amountPaise)})"
                            else "Add opening card balance",
                        )
                    }
                }
            }

            item { Text("Due & Upcoming (${unpaid.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)) }
            items(unpaid, key = { "c_due_${it.id}" }) { stmt ->
                val overdue = stmt.dueDate < today
                OutflowCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stmt.cardStatementMonth?.displayLabel() ?: "Statement", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                            Text(
                                text = "Due ${stmt.dueDate.format(CG_FMT)}" + if (overdue) " · Overdue" else "",
                                style = MaterialTheme.typography.bodySmall.tabularNums(),
                                color = if (overdue) semantic.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = when {
                                stmt.amountPaise == null -> "Unknown"
                                stmt.amountPaise == 0L -> "₹0"
                                else -> Money.formatInr(stmt.amountPaise)
                            },
                            style = MaterialTheme.typography.titleMedium.tabularNums().copy(fontWeight = FontWeight.Bold),
                            color = if (stmt.amountPaise == null) semantic.warning else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onEditStatement(stmt) }, shape = RoundedCornerShape(10.dp)) {
                            Text(if (stmt.amountPaise == null) "Enter amount" else "Edit")
                        }
                        if (stmt.amountPaise != null) {
                            Button(onClick = { onSettleStatement(stmt) }, shape = RoundedCornerShape(10.dp)) {
                                Text(if (stmt.amountPaise == 0L) "Mark ₹0 settled" else "Settle")
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { historyExpanded = !historyExpanded }.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Payment History (${paid.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Icon(if (historyExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                }
            }
            if (historyExpanded) {
                items(paid, key = { "c_paid_${it.id}" }) { stmt ->
                    OutflowCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("${stmt.cardStatementMonth?.displayLabel() ?: ""} · Settled", style = MaterialTheme.typography.titleSmall, color = semantic.savings)
                                Text(
                                    text = buildString {
                                        stmt.paidDate?.let { append("Paid ${it.format(CG_FMT)} · ") }
                                        append(if (stmt.amountPaise == 0L) "Zero balance (no Ledger row)" else "Settlement")
                                    },
                                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(stmt.amountPaise?.let(Money::formatInr) ?: "₹0", style = MaterialTheme.typography.titleSmall.tabularNums())
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoldLoanDetailScreen(
    template: CommitmentTemplate,
    payments: List<ScheduledPayment>,
    category: Category?,
    today: LocalDate,
    onBack: () -> Unit,
    onRecordPartPayment: () -> Unit,
    onMarkInterestPaid: (ScheduledPayment) -> Unit,
    onEditPartPayment: (ScheduledPayment) -> Unit,
    onCorrectScheduledInterest: (ScheduledPayment, Long) -> Unit,
    onRenewMaturity: () -> Unit,
) {
    val semantic = LocalOutflowColors.current
    var historyExpanded by remember { mutableStateOf(true) }
    var correctingDue by remember { mutableStateOf<ScheduledPayment?>(null) }

    val outstanding = remember(template, payments) { GoldLoanEngine.outstandingPrincipalPaise(template, payments) }
    val dueSummaries = remember(payments) { GoldLoanEngine.summarizeInterestDues(payments) }
    val openDues = remember(dueSummaries) { dueSummaries.filter { it.effectiveStatus == PaymentStatus.PENDING } }
    val partHistory = remember(payments) {
        payments.filter { GoldLoanEngine.isPartPayment(it) && it.status == PaymentStatus.PAID }
            .sortedWith(compareByDescending<ScheduledPayment> { it.paidDate ?: it.dueDate }.thenByDescending { it.id })
    }
    val canRenew = GoldLoanEngine.isEligibleForRenewal(template, payments)

    correctingDue?.let { due ->
        CorrectGoldInterestDialog(
            due = due,
            onDismiss = { correctingDue = null },
            onSave = { newPaise ->
                correctingDue = null
                onCorrectScheduledInterest(due, newPaise)
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text(template.title) },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp).animateContentSize(tween(220, easing = FastOutSlowInEasing)),
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutflowCard {
                    Text(template.institution ?: "Gold Loan", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    Text("Outstanding principal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Money.formatInr(outstanding), style = MaterialTheme.typography.headlineMedium.tabularNums().copy(fontWeight = FontWeight.Bold))
                    val orig = template.originalPrincipalPaise ?: 0L
                    val meta = buildList {
                        add("Original ${Money.formatInr(orig)}")
                        template.annualRateBps?.let { add("${it / 100.0}% p.a.") }
                        template.maturityDate?.let { add("Maturity ${it.format(CG_FMT)}") }
                        if (template.renewalCount > 0) add("Renewed ${template.renewalCount}×")
                        category?.let { add(it.name) }
                    }.joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.bodySmall.tabularNums(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRecordPartPayment, shape = RoundedCornerShape(10.dp)) {
                            Text("Record part-payment")
                        }
                        if (canRenew) {
                            OutlinedButton(onClick = onRenewMaturity, shape = RoundedCornerShape(10.dp)) {
                                Icon(Icons.Default.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Renew maturity")
                            }
                        }
                    }
                }
            }

            item { Text("Due & Upcoming (${openDues.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)) }
            items(openDues, key = { "g_due_${it.scheduledDue.id}" }) { summary ->
                val due = summary.scheduledDue
                val overdue = due.dueDate < today
                OutflowCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = due.dueDate.format(CG_FMT),
                                style = MaterialTheme.typography.titleSmall.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                                color = if (overdue) semantic.error else MaterialTheme.colorScheme.onSurface,
                            )
                            val tag = buildList {
                                if (overdue) add("Overdue")
                                if (due.isEstimated) add("Estimated")
                                if (summary.isPartiallyPaid) add("Paid ${Money.formatInr(summary.paidInterestPaise)}")
                            }.joinToString(" · ").ifEmpty { "Scheduled interest" }
                            Text(tag, style = MaterialTheme.typography.bodySmall.tabularNums(), color = if (overdue) semantic.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(Money.formatInr(summary.remainingInterestPaise), style = MaterialTheme.typography.titleMedium.tabularNums().copy(fontWeight = FontWeight.Bold))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onMarkInterestPaid(due) }, shape = RoundedCornerShape(10.dp)) { Text("Mark interest paid") }
                        OutlinedButton(onClick = { correctingDue = due }, shape = RoundedCornerShape(10.dp)) { Text("Correct") }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { historyExpanded = !historyExpanded }.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Payment History (${partHistory.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Icon(if (historyExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                }
            }
            if (historyExpanded) {
                items(partHistory, key = { "g_part_${it.id}" }) { part ->
                    OutflowCard(modifier = Modifier.clickable { onEditPartPayment(part) }) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Paid ${(part.paidDate ?: part.dueDate).format(CG_FMT)}", style = MaterialTheme.typography.titleSmall.tabularNums(), color = semantic.savings)
                                Text(
                                    text = "Interest ${Money.formatInr(part.interestPaise ?: 0L)} · Principal ${Money.formatInr(part.principalPaise ?: 0L)}",
                                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(part.amountPaise?.let(Money::formatInr) ?: "₹0", style = MaterialTheme.typography.titleSmall.tabularNums().copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CorrectGoldInterestDialog(
    due: ScheduledPayment,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
) {
    var input by remember { mutableStateOf(due.amountPaise?.let(Money::formatEditableRupees) ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    SecureDialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Correct lender interest", style = MaterialTheme.typography.titleLarge)
                Text("For ${due.dueDate.format(CG_FMT)}. Must be at least the already-paid interest.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; error = null },
                    label = { Text("Lender interest (₹)") },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.size(8.dp))
                    Button(onClick = {
                        when (val r = Money.parseRupeesToPaise(input, allowZero = false)) {
                            is MoneyParseResult.Success -> onSave(r.paise)
                            is MoneyParseResult.Error -> error = "Enter a valid positive amount."
                        }
                    }) { Text("Save") }
                }
            }
        }
    }
}
