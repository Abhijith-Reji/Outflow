package io.github.abhijithreji.outflow.feature.ledger

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.abhijithreji.outflow.core.designsystem.CategoryIcons
import io.github.abhijithreji.outflow.core.designsystem.LocalOutflowColors
import io.github.abhijithreji.outflow.core.designsystem.LocalScreenshotBlockingEnabled
import io.github.abhijithreji.outflow.core.designsystem.MonthSelectorBar
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.OutflowEmptyState
import io.github.abhijithreji.outflow.core.designsystem.SecureModalBottomSheet
import io.github.abhijithreji.outflow.core.designsystem.currentSecureFlagPolicy
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.accounting.LedgerFilter
import io.github.abhijithreji.outflow.domain.accounting.MonthlySummaryCalculator
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY_HEADER_FORMAT = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val SHORT_RANGE_FORMAT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

@Composable
fun LedgerScreen(
    month: MonthKey,
    entries: List<ExpenseEntry>,
    categories: List<Category>,
    linkedExpenseIds: Set<Long> = emptySet(),
    showMalayalamLabels: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onQuickAdd: () -> Unit,
    onEditEntry: (ExpenseEntry) -> Unit,
) {
    val semantic = LocalOutflowColors.current
    val categoriesById = remember(categories) { categories.associateBy { it.id } }
    var filter by remember(month) { mutableStateOf(LedgerFilter()) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val filtered = remember(month, entries, categoriesById, filter) {
        MonthlySummaryCalculator.filterEntries(month, entries, categoriesById, filter)
    }
    val groups = remember(filtered, categoriesById) {
        MonthlySummaryCalculator.groupByDateNewestFirst(filtered, categoriesById)
    }
    val displayedSpent = remember(groups) { groups.sumOf { it.spentPaise } }
    val displayedSaved = remember(groups) { groups.sumOf { it.savedPaise } }
    val activeFilterCount = listOf(
        filter.startDate != null || filter.endDate != null,
        filter.categoryIds.isNotEmpty(),
        filter.categoryTypes.isNotEmpty(),
        filter.paymentMethods.isNotEmpty(),
        !filter.includeSettlements,
    ).count { it }

    if (showFilterSheet) {
        LedgerFilterSheet(
            month = month,
            allMonthEntries = entries,
            categories = categories,
            showMalayalamLabels = showMalayalamLabels,
            initialFilter = filter,
            onDismiss = { showFilterSheet = false },
            onApply = {
                filter = it
                showFilterSheet = false
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            MonthSelectorBar(
                monthKey = month,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
                trailing = {
                    Text(
                        text = if (filtered.size == 1) "1 entry" else "${filtered.size} entries",
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { filter = filter.copy(query = it) },
                    placeholder = { Text("Search title or note") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (filter.query.isNotEmpty()) {
                            IconButton(onClick = { filter = filter.copy(query = "") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (activeFilterCount > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .size(56.dp)
                        .clickable { showFilterSheet = true },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (activeFilterCount > 0) {
                            BadgedBox(badge = { Badge { Text("$activeFilterCount") } }) {
                                Icon(Icons.Default.FilterList, contentDescription = "Filter entries")
                            }
                        } else {
                            Icon(Icons.Default.FilterList, contentDescription = "Filter entries")
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = Triple(month, entries, groups),
                contentKey = { it.first },
                transitionSpec = {
                    val forward = targetState.first > initialState.first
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
                label = "ledger_month_transition",
            ) { (animMonth, animEntries, animGroups) ->
                if (animEntries.isEmpty()) {
                    OutflowEmptyState(
                        title = "Nothing recorded yet",
                        body = "Entries you add for ${animMonth.displayLabel()} will appear here grouped by day.",
                        modifier = Modifier.fillMaxSize(),
                        action = {
                            Button(onClick = onQuickAdd) {
                                Text("Add first entry")
                            }
                        },
                    )
                } else if (animGroups.isEmpty()) {
                    OutflowEmptyState(
                        title = "No matching entries",
                        body = "Try adjusting your search or clearing active filters.",
                        modifier = Modifier.fillMaxSize(),
                        action = {
                            OutlinedButton(onClick = { filter = LedgerFilter() }) {
                                Text("Clear all filters")
                            }
                        },
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Spent ${Money.formatInr(displayedSpent)}",
                                        style = MaterialTheme.typography.labelLarge.tabularNums(),
                                    )
                                    Text(
                                        text = "Saved ${Money.formatInr(displayedSaved)}",
                                        style = MaterialTheme.typography.labelLarge.tabularNums(),
                                        color = semantic.savings,
                                    )
                                }
                            }
                        }

                        items(animGroups, key = { it.date.toString() }) { group ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = group.date.format(DAY_HEADER_FORMAT),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                val dayTotals = buildList {
                                    if (group.spentPaise > 0L) add("Spent ${Money.formatInr(group.spentPaise)}")
                                    if (group.savedPaise > 0L) add("Saved ${Money.formatInr(group.savedPaise)}")
                                }.joinToString(" · ")
                                if (dayTotals.isNotEmpty()) {
                                    Text(
                                        text = dayTotals,
                                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                                        color = if (group.savedPaise > 0L && group.spentPaise == 0L) semantic.savings else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            OutflowCard {
                                group.entries.forEachIndexed { idx, entry ->
                                    val category = categoriesById[entry.categoryId]
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onEditEntry(entry) }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = CategoryIcons.resolve(category?.iconKey ?: "category"),
                                            contentDescription = null,
                                            tint = category?.let { Color(it.colorHex) } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 12.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = entry.title,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                                )
                                                if (entry.kind == EntryKind.SETTLEMENT) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                                    ) {
                                                        Text(
                                                            text = "Settlement",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                } else if (entry.id in linkedExpenseIds) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer,
                                                    ) {
                                                        Text(
                                                            text = "Linked",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                } else if (category?.type == CategoryType.SAVINGS) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = semantic.savingsContainer,
                                                    ) {
                                                        Text(
                                                            text = "Savings",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = semantic.savings,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            val catLabel = category?.displayName(showMalayalamLabels) ?: "Unknown"
                                            Text(
                                                text = "$catLabel · ${entry.paymentMethod.label}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        // Plain positive amounts on Ledger standard rows (no − prefix per PRD §3).
                                        Text(
                                            text = Money.formatInrPlainPositive(entry.amountPaise),
                                            style = MaterialTheme.typography.titleSmall.tabularNums().copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = if (category?.type == CategoryType.SAVINGS && entry.kind == EntryKind.STANDARD) {
                                                semantic.savings
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                    }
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LedgerFilterSheet(
    month: MonthKey,
    allMonthEntries: List<ExpenseEntry>,
    categories: List<Category>,
    showMalayalamLabels: Boolean,
    initialFilter: LedgerFilter,
    onDismiss: () -> Unit,
    onApply: (LedgerFilter) -> Unit,
) {
    var draft by remember { mutableStateOf(initialFilter) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    val categoriesById = remember(categories) { categories.associateBy { it.id } }
    val previewCount = remember(month, allMonthEntries, categoriesById, draft) {
        MonthlySummaryCalculator.filterEntries(month, allMonthEntries, categoriesById, draft).size
    }

    val blockingEnabled = LocalScreenshotBlockingEnabled.current
    if (pickingStart || pickingEnd) {
        val current = if (pickingStart) draft.startDate ?: month.startDate() else draft.endDate ?: month.endDate()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = current.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = {
                pickingStart = false
                pickingEnd = false
            },
            properties = DialogProperties(securePolicy = currentSecureFlagPolicy(blockingEnabled)),
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                                .coerceIn(month.startDate(), month.endDate())
                            draft = if (pickingStart) draft.copy(startDate = picked) else draft.copy(endDate = picked)
                        }
                        pickingStart = false
                        pickingEnd = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pickingStart = false
                        pickingEnd = false
                    },
                ) { Text("Cancel") }
            },
        ) { DatePicker(state = state) }
    }

    SecureModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Filter ledger",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                TextButton(onClick = { draft = LedgerFilter(query = draft.query) }) {
                    Text("Clear all")
                }
            }

            Text(
                text = "Date range (${month.displayLabel()})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { pickingStart = true },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("From: ${(draft.startDate ?: month.startDate()).format(SHORT_RANGE_FORMAT)}")
                }
                OutlinedButton(
                    onClick = { pickingEnd = true },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("To: ${(draft.endDate ?: month.endDate()).format(SHORT_RANGE_FORMAT)}")
                }
            }

            Text(
                text = "Category type",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryType.entries.forEach { type ->
                    FilterChip(
                        selected = type in draft.categoryTypes,
                        onClick = {
                            val updated = if (type in draft.categoryTypes) draft.categoryTypes - type else draft.categoryTypes + type
                            draft = draft.copy(categoryTypes = updated)
                        },
                        label = { Text(type.label) },
                    )
                }
            }

            Text(
                text = "Category",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = cat.id in draft.categoryIds,
                        onClick = {
                            val updated = if (cat.id in draft.categoryIds) draft.categoryIds - cat.id else draft.categoryIds + cat.id
                            draft = draft.copy(categoryIds = updated)
                        },
                        label = { Text(cat.displayName(showMalayalamLabels)) },
                    )
                }
            }

            Text(
                text = "Payment method",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaymentMethod.entries.forEach { method ->
                    FilterChip(
                        selected = method in draft.paymentMethods,
                        onClick = {
                            val updated = if (method in draft.paymentMethods) draft.paymentMethods - method else draft.paymentMethods + method
                            draft = draft.copy(paymentMethods = updated)
                        },
                        label = { Text(method.label) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Include card settlements", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Show statement payments tagged Settlement",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = draft.includeSettlements,
                    onCheckedChange = { draft = draft.copy(includeSettlements = it) },
                )
            }

            Button(
                onClick = { onApply(draft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (previewCount == 1) "Show 1 entry" else "Show $previewCount entries")
            }
        }
    }
}
