package io.github.abhijithreji.outflow.feature.commitments

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import io.github.abhijithreji.outflow.core.designsystem.LocalOutflowColors
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.SecureDialog
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.core.money.MoneyParseResult
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.model.TemplateStatus
import io.github.abhijithreji.outflow.domain.schedule.EmiCalculator
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DETAIL_DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/**
 * Commitment Detail screen following the stacked layout invariant in AGENTS.md / PRD §3:
 * 1) Due & Upcoming (soonest / overdue first)
 * 2) Payment History (newest first, collapsible)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitmentDetailScreen(
    template: CommitmentTemplate,
    payments: List<ScheduledPayment>,
    category: Category?,
    showMalayalamLabels: Boolean,
    today: LocalDate,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onArchiveToggle: (Boolean) -> Unit,
    onDeleteTemplate: () -> Unit,
    onMarkAsPaid: (ScheduledPayment) -> Unit,
    onEditLinkedPayment: (ScheduledPayment) -> Unit,
    onAdjustPendingAmount: (ScheduledPayment, Long) -> Unit,
) {
    val semantic = LocalOutflowColors.current
    var historyExpanded by remember { mutableStateOf(true) }
    var showArchiveConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var adjustingPayment by remember { mutableStateOf<ScheduledPayment?>(null) }

    val dueAndUpcoming = remember(payments) {
        payments.filter { it.status == PaymentStatus.PENDING }.sortedBy { it.dueDate }
    }
    val history = remember(payments) {
        payments
            .filter { it.status == PaymentStatus.PAID || it.status == PaymentStatus.CANCELLED }
            .sortedWith(compareByDescending<ScheduledPayment> { it.paidDate ?: it.dueDate }.thenByDescending { it.id })
    }
    val paidRows = remember(payments) { payments.filter { it.status == PaymentStatus.PAID } }
    val hasPostedRefs = paidRows.any { it.expenseId != null } || paidRows.isNotEmpty()
    val totalPaidCount = template.priorPaidCount + paidRows.size

    if (showArchiveConfirm) {
        SecureDialog(onDismissRequest = { showArchiveConfirm = false }) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (template.status == TemplateStatus.ARCHIVED) "Restore commitment?" else "Archive commitment?",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = if (template.status == TemplateStatus.ARCHIVED) {
                            "Resumes future scheduled dues based on current terms."
                        } else {
                            "Cancels ${dueAndUpcoming.size} open pending due(s) while preserving all posted payment history."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showArchiveConfirm = false }) { Text("Cancel") }
                        Spacer(Modifier.size(8.dp))
                        Button(
                            onClick = {
                                showArchiveConfirm = false
                                onArchiveToggle(template.status != TemplateStatus.ARCHIVED)
                            },
                        ) {
                            Text(if (template.status == TemplateStatus.ARCHIVED) "Restore" else "Archive")
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        SecureDialog(onDismissRequest = { showDeleteConfirm = false }) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Delete unused template?", style = MaterialTheme.typography.titleLarge, color = semantic.error)
                    Text(
                        "This commitment has no posted payments. Deleting it removes its pending schedule permanently.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
                        Spacer(Modifier.size(8.dp))
                        Button(
                            onClick = {
                                showDeleteConfirm = false
                                onDeleteTemplate()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = semantic.error),
                        ) { Text("Delete") }
                    }
                }
            }
        }
    }

    adjustingPayment?.let { target ->
        AdjustPendingAmountDialog(
            payment = target,
            onDismiss = { adjustingPayment = null },
            onSave = { newPaise ->
                adjustingPayment = null
                onAdjustPendingAmount(target, newPaise)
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
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(template.title) },
                actions = {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit commitment")
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .animateContentSize(animationSpec = tween(220, easing = FastOutSlowInEasing)),
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutflowCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = template.type.label + (template.institution?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = category?.displayName(showMalayalamLabels) ?: "Unknown category",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = Money.formatInr(template.amountPaise),
                            style = MaterialTheme.typography.headlineSmall.tabularNums().copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    val terms = buildString {
                        append(template.cadence.label)
                        if (template.intervalDays != null) append(" (${template.intervalDays}d)")
                        if (template.nominalDueDay != null) append(" · Day ${template.nominalDueDay}")
                        template.annualRateBps?.let { bps ->
                            append(" · ${bps / 100.0}% p.a.")
                        }
                        append(" · ${template.status.label}")
                    }
                    Text(terms, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    if (template.tenureMonths != null) {
                        Spacer(Modifier.height(10.dp))
                        val frac = (totalPaidCount.toFloat() / template.tenureMonths.toFloat()).coerceIn(0f, 1f)
                        val animatedFrac by animateFloatAsState(
                            targetValue = frac,
                            animationSpec = tween(420, easing = FastOutSlowInEasing),
                            label = "detail_progress",
                        )
                        LinearProgressIndicator(
                            progress = { animatedFrac },
                            color = if (template.status == TemplateStatus.COMPLETED) semantic.savings else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "$totalPaidCount of ${template.tenureMonths} installments paid",
                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (template.type == CommitmentType.LOAN_EMI) {
                        val opening = EmiCalculator.resolveTrackedOpeningPrincipalPaise(template)
                        val remaining = EmiCalculator.currentOutstandingPrincipalPaise(template, payments)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Est. outstanding principal: ${Money.formatInr(remaining)} (tracked start ${Money.formatInr(opening)})",
                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showArchiveConfirm = true }) {
                            Icon(
                                imageVector = if (template.status == TemplateStatus.ARCHIVED) Icons.Default.Unarchive else Icons.Default.Archive,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(if (template.status == TemplateStatus.ARCHIVED) "Restore" else "Archive")
                        }
                        if (!hasPostedRefs) {
                            OutlinedButton(
                                onClick = { showDeleteConfirm = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.error),
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Delete")
                            }
                        }
                    }
                }
            }

            // Stacked section 1: Due & Upcoming (soonest / overdue first)
            item {
                Text(
                    text = "Due & Upcoming (${dueAndUpcoming.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (dueAndUpcoming.isEmpty()) {
                item {
                    OutflowCard {
                        Text(
                            text = "No pending dues right now.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(dueAndUpcoming, key = { "due_${it.id}" }) { payment ->
                    val overdue = payment.dueDate < today
                    OutflowCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val titleLabel = buildString {
                                    if (payment.installmentNumber != null && template.tenureMonths != null) {
                                        append("#${payment.installmentNumber}/${template.tenureMonths} · ")
                                    }
                                    append(payment.dueDate.format(DETAIL_DATE))
                                }
                                Text(
                                    text = titleLabel,
                                    style = MaterialTheme.typography.titleSmall.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                                    color = if (overdue) semantic.error else MaterialTheme.colorScheme.onSurface,
                                )
                                val meta = buildList {
                                    add(if (overdue) "Overdue" else "Pending")
                                    if (payment.isOverridden) add("Adjusted")
                                }.joinToString(" · ")
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (overdue) semantic.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = payment.amountPaise?.let(Money::formatInr) ?: "Unknown",
                                style = MaterialTheme.typography.titleMedium.tabularNums().copy(fontWeight = FontWeight.Bold),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onMarkAsPaid(payment) },
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text("Mark as paid")
                            }
                            OutlinedButton(
                                onClick = { adjustingPayment = payment },
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text("Adjust")
                            }
                        }
                    }
                }
            }

            // Stacked section 2: Payment History (newest first, collapsible)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { historyExpanded = !historyExpanded }
                        .padding(top = 8.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Payment History (${history.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Icon(
                        imageVector = if (historyExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (historyExpanded) "Collapse history" else "Expand history",
                    )
                }
            }
            if (historyExpanded) {
                if (history.isEmpty()) {
                    item {
                        OutflowCard {
                            Text(
                                text = "Posted payments will appear here newest first.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(history, key = { "hist_${it.id}" }) { payment ->
                        OutflowCard(
                            modifier = if (payment.status == PaymentStatus.PAID && payment.expenseId != null) {
                                Modifier.clickable { onEditLinkedPayment(payment) }
                            } else Modifier,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val label = buildString {
                                        if (payment.installmentNumber != null && template.tenureMonths != null) {
                                            append("#${payment.installmentNumber}/${template.tenureMonths} · ")
                                        }
                                        append(payment.status.label)
                                    }
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                        color = if (payment.status == PaymentStatus.PAID) semantic.savings else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = buildString {
                                            payment.paidDate?.let { append("Paid ${it.format(DETAIL_DATE)} · ") }
                                            append("Due ${payment.dueDate.format(DETAIL_DATE)}")
                                        },
                                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (payment.principalPaise != null && payment.interestPaise != null) {
                                        val estTag = if (payment.isEstimated) " (Estimated)" else ""
                                        Text(
                                            text = "Principal ${Money.formatInr(payment.principalPaise)} · Interest ${Money.formatInr(payment.interestPaise)}$estTag",
                                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(
                                    text = payment.amountPaise?.let(Money::formatInr) ?: "—",
                                    style = MaterialTheme.typography.titleSmall.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdjustPendingAmountDialog(
    payment: ScheduledPayment,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
) {
    var input by remember {
        mutableStateOf(payment.amountPaise?.let(Money::formatEditableRupees) ?: "")
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    SecureDialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Adjust due amount", style = MaterialTheme.typography.titleLarge)
                Text(
                    "For ${payment.dueDate.format(DETAIL_DATE)}. Marks this occurrence as overridden so future schedule edits preserve it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        errorText = null
                    },
                    label = { Text("Amount (₹)") },
                    isError = errorText != null,
                    supportingText = errorText?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.size(8.dp))
                    Button(
                        onClick = {
                            when (val parsed = Money.parseRupeesToPaise(input, allowZero = false)) {
                                is MoneyParseResult.Success -> onSave(parsed.paise)
                                is MoneyParseResult.Error -> errorText = "Enter a valid positive rupee amount."
                            }
                        },
                    ) { Text("Save") }
                }
            }
        }
    }
}
