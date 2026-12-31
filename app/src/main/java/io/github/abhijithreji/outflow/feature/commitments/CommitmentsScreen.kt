package io.github.abhijithreji.outflow.feature.commitments

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhijithreji.outflow.core.designsystem.LocalOutflowColors
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.OutflowEmptyState
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CommitmentSummaryItem
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.model.TemplateStatus
import io.github.abhijithreji.outflow.domain.schedule.EmiCalculator
import io.github.abhijithreji.outflow.domain.schedule.GoldLoanEngine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DUE_DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

@Composable
fun CommitmentsScreen(
    templates: List<CommitmentTemplate>,
    payments: List<ScheduledPayment>,
    categories: List<Category>,
    showMalayalamLabels: Boolean,
    today: LocalDate,
    onAddCommitment: () -> Unit,
    onOpenDetail: (Long) -> Unit,
    onMarkAsPaid: (CommitmentTemplate, ScheduledPayment) -> Unit,
) {
    var selectedStatus by remember { mutableStateOf(TemplateStatus.ACTIVE) }
    val categoriesById = remember(categories) { categories.associateBy { it.id } }
    val paymentsByTemplate = remember(payments) { payments.groupBy { it.templateId } }

    val summaries = remember(templates, paymentsByTemplate, categoriesById, today) {
        templates.map { template ->
            val tPayments = paymentsByTemplate[template.id].orEmpty()
            val pending = if (template.type == CommitmentType.GOLD_LOAN) {
                GoldLoanEngine.summarizeInterestDues(tPayments)
                    .filter { it.effectiveStatus == PaymentStatus.PENDING }
                    .map { it.scheduledDue.copy(amountPaise = it.remainingInterestPaise) }
                    .sortedBy { it.dueDate }
            } else {
                tPayments.filter { it.status == PaymentStatus.PENDING }.sortedBy { it.dueDate }
            }
            val overdue = pending.filter { it.dueDate < today }
            val paid = if (template.type == CommitmentType.GOLD_LOAN) {
                tPayments.filter { GoldLoanEngine.isPartPayment(it) && it.status == PaymentStatus.PAID }
            } else {
                tPayments.filter { it.status == PaymentStatus.PAID }
            }
            val totalPaidCount = template.priorPaidCount + paid.size
            val remaining = template.tenureMonths?.let { (it - totalPaidCount).coerceAtLeast(0) }
            val estPrincipal = when (template.type) {
                CommitmentType.LOAN_EMI -> EmiCalculator.currentOutstandingPrincipalPaise(template, tPayments)
                CommitmentType.GOLD_LOAN -> GoldLoanEngine.outstandingPrincipalPaise(template, tPayments)
                else -> null
            }
            CommitmentSummaryItem(
                template = template,
                category = categoriesById[template.categoryId],
                nextDue = pending.firstOrNull(),
                overdueCount = overdue.size,
                overdueTotalPaise = overdue.sumOf { it.amountPaise ?: 0L },
                paidCount = totalPaidCount,
                paidTotalPaise = paid.sumOf { it.amountPaise ?: 0L },
                remainingInstallments = remaining,
                estimatedOutstandingPrincipalPaise = estPrincipal,
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Commitments",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                TemplateStatus.entries.forEach { status ->
                    val count = summaries.count { it.template.status == status }
                    FilterChip(
                        selected = selectedStatus == status,
                        onClick = { selectedStatus = status },
                        label = {
                            Text(
                                text = "${status.label} ($count)",
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                    )
                }
            }

            AnimatedContent(
                targetState = selectedStatus,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val slideSpec = tween<androidx.compose.ui.unit.IntOffset>(220, easing = FastOutSlowInEasing)
                    val fadeSpec = tween<Float>(180)
                    if (forward) {
                        (slideInHorizontally(slideSpec) { it / 3 } + fadeIn(fadeSpec))
                            .togetherWith(slideOutHorizontally(slideSpec) { -it / 3 } + fadeOut(fadeSpec))
                    } else {
                        (slideInHorizontally(slideSpec) { -it / 3 } + fadeIn(fadeSpec))
                            .togetherWith(slideOutHorizontally(slideSpec) { it / 3 } + fadeOut(fadeSpec))
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "commitments_status_transition",
            ) { statusTab ->
                val tabItems = summaries.filter { it.template.status == statusTab }
                if (tabItems.isEmpty()) {
                    OutflowEmptyState(
                        title = "No ${statusTab.label.lowercase()} commitments",
                        body = when (statusTab) {
                            TemplateStatus.ACTIVE -> "Track loan EMIs, gold loans, recurring deposits, credit cards, and custom bills here."
                            TemplateStatus.COMPLETED -> "Finished EMIs and RDs move here automatically once all installments are paid."
                            TemplateStatus.ARCHIVED -> "Archived commitments keep their payment history while stopping future dues."
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp),
                            )
                        },
                        action = if (statusTab == TemplateStatus.ACTIVE) {
                            {
                                Button(onClick = onAddCommitment) {
                                    Text("Add commitment")
                                }
                            }
                        } else null,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(tabItems, key = { it.template.id }) { item ->
                            CommitmentSummaryCard(
                                item = item,
                                showMalayalamLabels = showMalayalamLabels,
                                today = today,
                                onClick = { onOpenDetail(item.template.id) },
                                onMarkPaid = item.nextDue?.let { due ->
                                    { onMarkAsPaid(item.template, due) }
                                },
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onAddCommitment,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add commitment")
        }
    }
}

@Composable
private fun CommitmentSummaryCard(
    item: CommitmentSummaryItem,
    showMalayalamLabels: Boolean,
    today: LocalDate,
    onClick: () -> Unit,
    onMarkPaid: (() -> Unit)?,
) {
    val semantic = LocalOutflowColors.current
    val template = item.template

    OutflowCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = template.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                val subtitle = buildList {
                    add(template.type.label)
                    template.institution?.let { add(it) }
                    item.category?.let { add(it.displayName(showMalayalamLabels)) }
                }.joinToString(" · ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val headerAmount = when (template.type) {
                CommitmentType.CREDIT_CARD -> item.nextDue?.amountPaise?.let(Money::formatInr) ?: "Unknown"
                CommitmentType.GOLD_LOAN -> item.estimatedOutstandingPrincipalPaise?.let(Money::formatInr) ?: Money.formatInr(template.amountPaise)
                else -> Money.formatInr(template.amountPaise)
            }
            Text(
                text = headerAmount,
                style = MaterialTheme.typography.titleMedium.tabularNums().copy(fontWeight = FontWeight.Bold),
            )
        }

        if (item.overdueCount > 0) {
            Spacer(Modifier.height(8.dp))
            Surface(shape = RoundedCornerShape(999.dp), color = semantic.errorContainer) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = semantic.error, modifier = Modifier.size(14.dp))
                    Text(
                        text = "${item.overdueCount} overdue · ${Money.formatInr(item.overdueTotalPaise)}",
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        color = semantic.error,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }

        if (template.tenureMonths != null) {
            Spacer(Modifier.height(10.dp))
            val fraction = (item.paidCount.toFloat() / template.tenureMonths.toFloat()).coerceIn(0f, 1f)
            val animatedFraction by animateFloatAsState(
                targetValue = fraction,
                animationSpec = tween(420, easing = FastOutSlowInEasing),
                label = "commitment_progress",
            )
            LinearProgressIndicator(
                progress = { animatedFraction },
                color = if (template.status == TemplateStatus.COMPLETED) semantic.savings else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
            )
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "${item.paidCount}/${template.tenureMonths} paid · ${item.remainingInstallments ?: 0} left",
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                item.estimatedOutstandingPrincipalPaise?.let { principal ->
                    Text(
                        text = "Est. ${Money.formatInr(principal)} left",
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (template.type == CommitmentType.GOLD_LOAN && item.estimatedOutstandingPrincipalPaise != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Outstanding principal: ${Money.formatInr(item.estimatedOutstandingPrincipalPaise)}",
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item.nextDue?.let { due ->
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val isOverdue = due.dueDate < today
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isOverdue) "Due (overdue)" else "Next due",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOverdue) semantic.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${due.dueDate.format(DUE_DATE_FORMAT)} · ${due.amountPaise?.let(Money::formatInr) ?: "Unknown"}",
                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                        color = if (isOverdue) semantic.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (onMarkPaid != null && template.status == TemplateStatus.ACTIVE) {
                    val ctaLabel = when (template.type) {
                        CommitmentType.CREDIT_CARD -> if (due.amountPaise == null) "Enter bill" else "Settle"
                        CommitmentType.GOLD_LOAN -> "Pay interest"
                        else -> "Mark as paid"
                    }
                    Button(
                        onClick = onMarkPaid,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(ctaLabel)
                    }
                }
            }
        } ?: if (template.status == TemplateStatus.COMPLETED) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = semantic.savings, modifier = Modifier.size(16.dp))
                Text(
                    text = "All installments completed",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.savings,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        } else Unit
    }
}
