package io.github.abhijithreji.outflow.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhijithreji.outflow.core.designsystem.CategoryIcons
import io.github.abhijithreji.outflow.core.designsystem.LocalOutflowColors
import io.github.abhijithreji.outflow.core.designsystem.MonthSelectorBar
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.CapStatus
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.domain.accounting.CategoryCapSummary
import io.github.abhijithreji.outflow.domain.accounting.MonthlySummary
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.feature.settings.SalaryEditDialog
import io.github.abhijithreji.outflow.navigation.HomeDueItem
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HOME_DUE_DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

@Composable
fun HomeScreen(
    summary: MonthlySummary,
    showMalayalamLabels: Boolean,
    upcomingDues: List<HomeDueItem>,
    earlierOverdueDues: List<HomeDueItem>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenSettings: () -> Unit,
    onSaveSalary: (Long) -> Unit,
    onOpenCommitment: (Long) -> Unit,
    onQuickAdd: () -> Unit,
) {
    var showSalaryDialog by remember { mutableStateOf(false) }
    val semantic = LocalOutflowColors.current

    if (showSalaryDialog) {
        SalaryEditDialog(
            month = summary.monthKey,
            currentPaise = summary.salaryPaise,
            onDismiss = { showSalaryDialog = false },
            onSave = {
                onSaveSalary(it)
                showSalaryDialog = false
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            MonthSelectorBar(
                monthKey = summary.monthKey,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
                trailing = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Open settings")
                    }
                },
            )

            AnimatedContent(
                targetState = Triple(summary, upcomingDues, earlierOverdueDues),
                contentKey = { it.first.monthKey },
                transitionSpec = {
                    val forward = targetState.first.monthKey > initialState.first.monthKey
                    val slideSpec = tween<androidx.compose.ui.unit.IntOffset>(260, easing = FastOutSlowInEasing)
                    val fadeSpec = tween<Float>(200)
                    if (forward) {
                        (slideInHorizontally(slideSpec) { it / 2 } + fadeIn(fadeSpec))
                            .togetherWith(slideOutHorizontally(slideSpec) { -it / 2 } + fadeOut(fadeSpec))
                    } else {
                        (slideInHorizontally(slideSpec) { -it / 2 } + fadeIn(fadeSpec))
                            .togetherWith(slideOutHorizontally(slideSpec) { it / 2 } + fadeOut(fadeSpec))
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "home_month_transition",
            ) { (monthSummary, monthUpcoming, monthEarlierOverdue) ->
                val summary = monthSummary
                val upcomingDues = monthUpcoming
                val earlierOverdueDues = monthEarlierOverdue
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                // Salary row
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (summary.isSalaryMissing) semantic.warning else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showSalaryDialog = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = if (summary.isSalaryMissing) semantic.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.padding(start = 12.dp)) {
                                    Text(
                                        text = "Salary",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (summary.isSalaryMissing) {
                                        Text(
                                            text = "Not set",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = semantic.warning,
                                        )
                                    }
                                }
                            }
                            if (summary.isSalaryMissing) {
                                Button(
                                    onClick = { showSalaryDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Set salary")
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = Money.formatInr(summary.salaryPaise!!),
                                        style = MaterialTheme.typography.titleMedium.tabularNums().copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit salary",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(start = 8.dp)
                                            .size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Safe to spend hero card
                item {
                    val borderColor = when {
                        summary.isNegativeBudget -> semantic.error
                        summary.isSalaryMissing -> MaterialTheme.colorScheme.outlineVariant
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Safe to spend",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                StatusPill(
                                    label = when {
                                        summary.isSalaryMissing -> "Salary needed"
                                        summary.isNegativeBudget -> "Over budget"
                                        else -> "On track"
                                    },
                                    fg = when {
                                        summary.isSalaryMissing -> semantic.warning
                                        summary.isNegativeBudget -> semantic.error
                                        else -> semantic.savings
                                    },
                                    bg = when {
                                        summary.isSalaryMissing -> semantic.warningContainer
                                        summary.isNegativeBudget -> semantic.errorContainer
                                        else -> semantic.savingsContainer
                                    },
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (summary.safeToSpendPaise == null) {
                                Text(
                                    text = "Set salary to calculate",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                )
                            } else {
                                Text(
                                    text = Money.formatInr(summary.safeToSpendPaise),
                                    style = MaterialTheme.typography.displaySmall.tabularNums().copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = if (summary.isNegativeBudget) semantic.error else semantic.savings,
                                )
                                if (summary.isNegativeBudget) {
                                    Row(
                                        modifier = Modifier.padding(top = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = semantic.error,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "Outflows exceed this month's salary",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = semantic.error,
                                            modifier = Modifier.padding(start = 6.dp),
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Salary − Spent − Saved − Still due (omits card cash dues and earlier overdue)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                MetricMini("Spent", Money.formatInr(summary.spentPaise), MaterialTheme.colorScheme.onSurface)
                                MetricMini("Saved", Money.formatInr(summary.savedPaise), semantic.savings)
                                MetricMini("Still due", Money.formatInr(summary.stillDuePaise), MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }

                // Category caps
                if (summary.capSummaries.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Category caps",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "${summary.capSummaries.size} tracked",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(summary.capSummaries, key = { it.category.id }) { capSummary ->
                        CapCard(capSummary = capSummary, showMalayalamLabels = showMalayalamLabels)
                    }
                }

                // Upcoming dues included in Still due / Safe to spend
                if (upcomingDues.isNotEmpty()) {
                    item {
                        Text(
                            text = "Upcoming this month (${upcomingDues.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    items(upcomingDues, key = { "up_${it.payment.id}" }) { item ->
                        OutflowCard(modifier = Modifier.clickable { onOpenCommitment(item.template.id) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.template.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = "Due ${item.payment.dueDate.format(HOME_DUE_DATE)} · Included in Still due",
                                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = item.payment.amountPaise?.let(Money::formatInr) ?: "Unknown",
                                    style = MaterialTheme.typography.titleSmall.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                }

                // Earlier overdue obligations outside Safe to spend
                item {
                    OutflowCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Outside Safe to spend",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            if (earlierOverdueDues.isNotEmpty()) {
                                Text(
                                    text = Money.formatInr(summary.earlierOverduePaise),
                                    style = MaterialTheme.typography.titleSmall.tabularNums().copy(fontWeight = FontWeight.Bold),
                                    color = semantic.error,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        if (earlierOverdueDues.isEmpty() && summary.cardDueKnownPaise == 0L && summary.cardUnknownCount == 0) {
                            Text(
                                text = "No earlier overdue or unpaid card statements.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            if (summary.cardDueKnownPaise > 0L || summary.cardUnknownCount > 0) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = buildString {
                                            append("Card statements due")
                                            if (summary.cardUnknownCount > 0) {
                                                append(" (${summary.cardUnknownCount} unknown)")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = Money.formatInr(summary.cardDueKnownPaise),
                                        style = MaterialTheme.typography.bodySmall.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                            earlierOverdueDues.forEach { due ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenCommitment(due.template.id) }
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${due.template.title} (due ${due.payment.dueDate.format(HOME_DUE_DATE)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semantic.error,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = due.payment.amountPaise?.let(Money::formatInr) ?: "Unknown",
                                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                                        color = semantic.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        FloatingActionButton(
            onClick = onQuickAdd,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = "Quick add transaction")
        }
    }
}

@Composable
private fun MetricMini(label: String, value: String, valueColor: Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.tabularNums().copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun StatusPill(label: String, fg: Color, bg: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun CapCard(
    capSummary: CategoryCapSummary,
    showMalayalamLabels: Boolean,
) {
    val semantic = LocalOutflowColors.current
    val usage = capSummary.usage
    val isSavings = capSummary.category.type == CategoryType.SAVINGS

    val (barColor, badgeBg, badgeText, badgeIcon) = when (usage.status) {
        CapStatus.OVER_CAP -> Quadruple(
            semantic.error,
            semantic.errorContainer,
            "Over cap · ${usage.displayPercent}",
            Icons.Default.ErrorOutline,
        )
        CapStatus.WARNING -> Quadruple(
            semantic.warning,
            semantic.warningContainer,
            "${usage.displayPercent} used",
            Icons.Default.WarningAmber,
        )
        CapStatus.NORMAL -> Quadruple(
            if (isSavings) semantic.savings else MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.surfaceVariant,
            "${usage.displayPercent} ${if (isSavings) "saved" else "used"}",
            Icons.Default.CheckCircle,
        )
    }

    val diffPaise = Money.checkedSubtract(usage.capPaise, usage.actualPaise)
    val diffText = if (diffPaise >= 0L) {
        "${Money.formatInr(diffPaise)} left"
    } else {
        "${Money.formatInr(-diffPaise)} over"
    }

    OutflowCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = CategoryIcons.resolve(capSummary.category.iconKey),
                    contentDescription = null,
                    tint = Color(capSummary.category.colorHex),
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.padding(start = 8.dp)) {
                    Text(
                        text = capSummary.category.displayName(showMalayalamLabels),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    if (isSavings) {
                        Text(
                            text = "Savings goal",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.savings,
                        )
                    }
                }
            }
            Surface(shape = RoundedCornerShape(999.dp), color = badgeBg) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = barColor,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        color = barColor,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        val animatedProgress by animateFloatAsState(
            targetValue = usage.progressFraction,
            animationSpec = tween(420, easing = FastOutSlowInEasing),
            label = "cap_progress",
        )
        LinearProgressIndicator(
            progress = { animatedProgress },
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp)),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${Money.formatInr(usage.actualPaise)} of ${Money.formatInr(usage.capPaise)}",
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = diffText,
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = if (usage.status == CapStatus.OVER_CAP) semantic.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
