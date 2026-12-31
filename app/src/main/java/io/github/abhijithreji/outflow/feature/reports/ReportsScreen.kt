package io.github.abhijithreji.outflow.feature.reports

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.pie.PieChart
import com.patrykandpatrick.vico.compose.pie.PieChartHost
import com.patrykandpatrick.vico.compose.pie.PieSize
import com.patrykandpatrick.vico.compose.pie.data.PieChartModelProducer
import com.patrykandpatrick.vico.compose.pie.data.pieModel
import com.patrykandpatrick.vico.compose.pie.rememberPieChart
import io.github.abhijithreji.outflow.BuildConfig
import io.github.abhijithreji.outflow.core.designsystem.LocalOutflowColors
import io.github.abhijithreji.outflow.core.designsystem.MonthSelectorBar
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.OutflowEmptyState
import io.github.abhijithreji.outflow.core.designsystem.SecureDialog
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.CapStatus
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.data.export.CsvExporter
import io.github.abhijithreji.outflow.data.export.ExcelExporter
import io.github.abhijithreji.outflow.data.export.ReportSnapshotBuilder
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode

private enum class ExportFormat { XLSX, CSV }

/**
 * Reports screen matching Stitch `07-01` hierarchy:
 * 1. Spending by category donut (center total) + accessible list
 * 2. 6-month comparison (Salary / Spent / Saved 3-series Vico bar chart)
 * 3. Monthly totals (with Cap utilization & separate Card amount due)
 * 4. Side-by-side Excel / CSV export pill buttons
 */
@Composable
fun ReportsScreen(
    selectedMonth: MonthKey,
    salaries: List<MonthlySalary>,
    categories: List<Category>,
    monthEntries: List<ExpenseEntry>,
    allEntries: List<ExpenseEntry>,
    templates: List<CommitmentTemplate>,
    allPayments: List<ScheduledPayment>,
    showMalayalamLabels: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onExportFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semantic = LocalOutflowColors.current

    val snapshot = remember(selectedMonth, salaries, categories, monthEntries, templates, allPayments, showMalayalamLabels) {
        ReportSnapshotBuilder.buildExportSnapshot(
            month = selectedMonth,
            salaries = salaries,
            categories = categories,
            monthEntries = monthEntries,
            templates = templates,
            allPayments = allPayments,
            showMalayalamLabels = showMalayalamLabels,
        )
    }
    val sixMonthPoints = remember(selectedMonth, salaries, categories, allEntries, templates, allPayments) {
        ReportSnapshotBuilder.buildSixMonthComparison(
            selectedMonth = selectedMonth,
            salaries = salaries,
            categories = categories,
            allEntries = allEntries,
            templates = templates,
            allPayments = allPayments,
        )
    }
    val spendingBreakdown = remember(snapshot) {
        ReportSnapshotBuilder.spendingBreakdownByCategory(snapshot.summary, snapshot.categoriesById)
    }

    var pendingNoticeFormat by remember { mutableStateOf<ExportFormat?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val xlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isExporting = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: error("Could not open destination file.")
                    stream.use { ExcelExporter.write(snapshot, BuildConfig.VERSION_NAME, it) }
                }
            }
            isExporting = false
            onExportFeedback(
                if (result.isSuccess) "Excel report saved for ${selectedMonth.displayLabel()}"
                else "Export failed: ${result.exceptionOrNull()?.message ?: "try again"}",
            )
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isExporting = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: error("Could not open destination file.")
                    stream.use { CsvExporter.write(snapshot, it) }
                }
            }
            isExporting = false
            onExportFeedback(
                if (result.isSuccess) "CSV report saved for ${selectedMonth.displayLabel()}"
                else "Export failed: ${result.exceptionOrNull()?.message ?: "try again"}",
            )
        }
    }

    pendingNoticeFormat?.let { fmt ->
        SecureDialog(onDismissRequest = { pendingNoticeFormat = null }) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (fmt == ExportFormat.XLSX) "Export unencrypted Excel?" else "Export unencrypted CSV?",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "Reports contain readable financial records for ${selectedMonth.displayLabel()} and are NOT encrypted. Store or share the file carefully.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (fmt == ExportFormat.XLSX) {
                            "Includes 3 sheets: Monthly Summary, Daily Expense Log, and Commitments & Schedules."
                        } else {
                            "Exports selected-month ledger including entry kind. Formula-like text is neutralized for spreadsheet safety."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { pendingNoticeFormat = null }) { Text("Cancel") }
                        Spacer(Modifier.size(8.dp))
                        Button(
                            onClick = {
                                pendingNoticeFormat = null
                                if (fmt == ExportFormat.XLSX) {
                                    xlsxLauncher.launch("outflow-${selectedMonth.value}.xlsx")
                                } else {
                                    csvLauncher.launch("outflow-${selectedMonth.value}.csv")
                                }
                            },
                        ) { Text("Choose file") }
                    }
                }
            }
        }
    }

    val summary = snapshot.summary
    val totalSpending = summary.spentPaise

    Column(modifier = Modifier.fillMaxSize()) {
        // Header bar matching Stitch 07-01
        MonthSelectorBar(
            monthKey = selectedMonth,
            onPrevious = onPreviousMonth,
            onNext = onNextMonth,
            trailing = {
                IconButton(
                    enabled = !isExporting,
                    onClick = { pendingNoticeFormat = ExportFormat.XLSX },
                ) {
                    Icon(
                        imageVector = Icons.Default.IosShare,
                        contentDescription = "Export report",
                    )
                }
            },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Spending by category Donut + Accessible list
            item {
                OutflowCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Spending by category",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Total ${Money.formatInr(totalSpending)}",
                            style = MaterialTheme.typography.labelMedium.tabularNums(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (spendingBreakdown.isEmpty()) {
                        OutflowEmptyState(
                            title = "No spending recorded",
                            body = "Add expenses or pay commitments in ${selectedMonth.displayLabel()} to see category shares.",
                        )
                    } else {
                        val pieProducer = remember { PieChartModelProducer() }
                        LaunchedEffect(spendingBreakdown) {
                            pieProducer.runTransaction {
                                pieModel {
                                    series(spendingBreakdown.map { it.second / 100.0 })
                                }
                            }
                        }
                        val slices = remember(spendingBreakdown) {
                            spendingBreakdown.map { (cat, _) ->
                                PieChart.Slice(fill = Fill(Color(cat.colorHex)))
                            }
                        }
                        val pieChart = rememberPieChart(
                            sliceProvider = PieChart.SliceProvider.series(slices),
                            outerSize = PieSize.Outer.Fill,
                            innerSize = PieSize.Inner.fixed(56.dp),
                        )
                        val summaryDesc = spendingBreakdown.joinToString("; ") { (cat, paise) ->
                            val pct = if (totalSpending > 0L) {
                                BigDecimal.valueOf(paise * 100L)
                                    .divide(BigDecimal.valueOf(totalSpending), 0, RoundingMode.HALF_UP)
                            } else BigDecimal.ZERO
                            "${cat.name} $pct%"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    contentDescription = "Spending donut chart totaling ${Money.formatInr(totalSpending)}: $summaryDesc"
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            PieChartHost(
                                chart = pieChart,
                                modelProducer = pieProducer,
                                modifier = Modifier.size(180.dp),
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Spent",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = Money.formatInr(totalSpending),
                                    style = MaterialTheme.typography.titleMedium.tabularNums().copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(10.dp))
                        spendingBreakdown.forEach { (cat, paise) ->
                            val pct = if (totalSpending > 0L) {
                                BigDecimal.valueOf(paise * 100L)
                                    .divide(BigDecimal.valueOf(totalSpending), 0, RoundingMode.HALF_UP)
                                    .toPlainString()
                            } else "0"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(cat.colorHex)),
                                )
                                Text(
                                    text = cat.displayName(showMalayalamLabels),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp),
                                )
                                Text(
                                    text = "${Money.formatInr(paise)} · $pct%",
                                    style = MaterialTheme.typography.bodyMedium.tabularNums(),
                                )
                            }
                        }
                    }
                }
            }

            // 2. 6-month comparison (Salary / Spent / Saved)
            item {
                val rangeLabel = if (sixMonthPoints.size == 6) {
                    "${sixMonthPoints.first().monthKey.shortLabel()}–${sixMonthPoints.last().monthKey.shortLabel()} ${selectedMonth.year}"
                } else ""
                OutflowCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "6-month comparison",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = rangeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        LegendSwatch(MaterialTheme.colorScheme.primary, "Salary")
                        LegendSwatch(semantic.warning, "Spent")
                        LegendSwatch(semantic.savings, "Saved")
                    }
                    Spacer(Modifier.height(12.dp))
                    val hasAnyData = sixMonthPoints.any {
                        (it.salaryPaise ?: 0L) > 0L || it.spentPaise > 0L || it.savedPaise > 0L
                    }
                    if (!hasAnyData) {
                        Text(
                            text = "No salary, spending, or savings recorded in the last 6 months.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val barProducer = remember { CartesianChartModelProducer() }
                        LaunchedEffect(sixMonthPoints) {
                            barProducer.runTransaction {
                                columnModel {
                                    series(sixMonthPoints.map { (it.salaryPaise ?: 0L) / 100.0 })
                                    series(sixMonthPoints.map { it.spentPaise / 100.0 })
                                    series(sixMonthPoints.map { it.savedPaise / 100.0 })
                                }
                            }
                        }
                        val salaryCol = rememberLineComponent(
                            fill = Fill(MaterialTheme.colorScheme.primary),
                            thickness = 7.dp,
                            shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
                        )
                        val spentCol = rememberLineComponent(
                            fill = Fill(semantic.warning),
                            thickness = 7.dp,
                            shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
                        )
                        val savedCol = rememberLineComponent(
                            fill = Fill(semantic.savings),
                            thickness = 7.dp,
                            shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
                        )
                        val labelStyle = TextStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        val labelComp = rememberTextComponent(style = labelStyle)
                        val monthLabels = remember(sixMonthPoints) { sixMonthPoints.map { it.monthKey.shortLabel() } }
                        val bottomFormatter = remember(monthLabels) {
                            CartesianValueFormatter { _, value, _ ->
                                monthLabels.getOrElse(value.toInt()) { "" }
                            }
                        }
                        val chart = rememberCartesianChart(
                            rememberColumnCartesianLayer(
                                columnProvider = ColumnCartesianLayer.ColumnProvider.series(salaryCol, spentCol, savedCol),
                            ),
                            startAxis = VerticalAxis.rememberStart(label = labelComp),
                            bottomAxis = HorizontalAxis.rememberBottom(
                                label = labelComp,
                                valueFormatter = bottomFormatter,
                            ),
                        )
                        CartesianChartHost(
                            chart = chart,
                            modelProducer = barProducer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${selectedMonth.shortLabel()} ${selectedMonth.year}: Salary ${summary.salaryPaise?.let(Money::formatInr) ?: "Unset"} · Spent ${Money.formatInr(summary.spentPaise)} · Saved ${Money.formatInr(summary.savedPaise)}",
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    sixMonthPoints.dropLast(1).forEach { pt ->
                        if (pt.salaryPaise != null || pt.spentPaise > 0L || pt.savedPaise > 0L) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("${pt.monthKey.shortLabel()} ${pt.monthKey.year}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "Sal ${pt.salaryPaise?.let(Money::formatInr) ?: "Unset"} · Sp ${Money.formatInr(pt.spentPaise)} · Sv ${Money.formatInr(pt.savedPaise)}",
                                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // 3. Monthly Totals (with Cap utilization & Card due)
            item {
                OutflowCard {
                    Text(
                        text = "Monthly totals",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Spacer(Modifier.height(8.dp))
                    ReportMetricRow("Salary", summary.salaryPaise?.let(Money::formatInr) ?: "Not set")
                    ReportMetricRow("Spent", Money.formatInr(summary.spentPaise))
                    ReportMetricRow("Saved", Money.formatInr(summary.savedPaise), semantic.savings)
                    ReportMetricRow("Still due", Money.formatInr(summary.stillDuePaise))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    ReportMetricRow(
                        label = "Safe to spend",
                        value = summary.safeToSpendPaise?.let(Money::formatInr) ?: "Unavailable",
                        valueColor = when {
                            summary.isNegativeBudget -> semantic.error
                            summary.safeToSpendPaise != null -> semantic.savings
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        bold = true,
                    )

                    if (summary.capSummaries.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Cap utilization",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        summary.capSummaries.forEach { cap ->
                            val pctColor = when (cap.usage.status) {
                                CapStatus.OVER_CAP -> semantic.error
                                CapStatus.WARNING -> semantic.warning
                                CapStatus.NORMAL -> semantic.savings
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${cap.category.displayName(showMalayalamLabels)} (${Money.formatInr(cap.usage.actualPaise)} / ${Money.formatInr(cap.usage.capPaise)})",
                                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                                )
                                Text(
                                    text = cap.usage.displayPercent,
                                    style = MaterialTheme.typography.labelMedium.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                                    color = pctColor,
                                )
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = buildString {
                                append("Card amount due (outside Safe to spend)")
                                if (summary.cardUnknownCount > 0) append(" · +${summary.cardUnknownCount} unknown")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        Text(
                            text = Money.formatInr(summary.cardDueKnownPaise),
                            style = MaterialTheme.typography.labelLarge.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    if (summary.earlierOverduePaise > 0L) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Earlier overdue (outside Safe to spend)",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.error,
                            )
                            Text(
                                text = Money.formatInr(summary.earlierOverduePaise),
                                style = MaterialTheme.typography.labelLarge.tabularNums(),
                                color = semantic.error,
                            )
                        }
                    }
                }
            }

            // 4. Side-by-side Export Actions (matching Stitch 07-01)
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        enabled = !isExporting,
                        onClick = { pendingNoticeFormat = ExportFormat.XLSX },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(50.dp),
                    ) {
                        Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = if (isExporting) "Saving..." else "Export Excel (.xlsx)",
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    OutlinedButton(
                        enabled = !isExporting,
                        onClick = { pendingNoticeFormat = ExportFormat.CSV },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(0.75f)
                            .height(50.dp),
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(
                            text = "Export CSV",
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendSwatch(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReportMetricRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.tabularNums().copy(
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            ),
            color = valueColor,
        )
    }
}
