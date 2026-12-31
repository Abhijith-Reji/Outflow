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
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import io.github.abhijithreji.outflow.domain.model.CategoryType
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Reports",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
            Spacer(Modifier.height(4.dp))
            MonthSelectorBar(
                monthKey = selectedMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
            )
        }

        // Totals card (matches Home exactly via shared MonthlySummaryCalculator)
        item {
            OutflowCard {
                Text("Monthly summary", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                Spacer(Modifier.height(10.dp))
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
                        summary.safeToSpendPaise != null -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    bold = true,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = buildString {
                        append("Outside Safe to spend · Card due: ${Money.formatInr(summary.cardDueKnownPaise)}")
                        if (summary.cardUnknownCount > 0) append(" (+${summary.cardUnknownCount} unknown)")
                        append(" · Settlements posted: ${Money.formatInr(summary.settlementTotalPaise)}")
                        if (summary.earlierOverduePaise > 0L) append(" · Earlier overdue: ${Money.formatInr(summary.earlierOverduePaise)}")
                    },
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Spending Donut + Accessible Breakdown
        item {
            OutflowCard {
                Text("Spending breakdown", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                Text(
                    text = "Standard Expense & Commitment entries only (excludes settlements and savings).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
                        innerSize = PieSize.Inner.fixed(52.dp),
                    )
                    val summaryDesc = spendingBreakdown.joinToString("; ") { (cat, paise) ->
                        val pct = if (totalSpending > 0L) {
                            BigDecimal.valueOf(paise * 100L)
                                .divide(BigDecimal.valueOf(totalSpending), 1, RoundingMode.HALF_UP)
                        } else BigDecimal.ZERO
                        "${cat.name}: ${Money.formatInr(paise)} ($pct%)"
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Spending donut chart. $summaryDesc" },
                        contentAlignment = Alignment.Center,
                    ) {
                        PieChartHost(
                            chart = pieChart,
                            modelProducer = pieProducer,
                            modifier = Modifier.size(196.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    spendingBreakdown.forEach { (cat, paise) ->
                        val pct = if (totalSpending > 0L) {
                            BigDecimal.valueOf(paise * 100L)
                                .divide(BigDecimal.valueOf(totalSpending), 1, RoundingMode.HALF_UP)
                                .toPlainString()
                        } else "0.0"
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
                                text = "$pct% · ${Money.formatInr(paise)}",
                                style = MaterialTheme.typography.bodyMedium.tabularNums().copy(fontWeight = FontWeight.Medium),
                            )
                        }
                    }
                }
            }
        }

        // 6-Month Comparison (Vico Cartesian Column Chart + accessible table)
        item {
            OutflowCard {
                Text("6-month comparison", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                Text(
                    text = "Ending ${selectedMonth.displayLabel()} · Spent (blue) vs Saved (green)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                val hasAnyData = sixMonthPoints.any { it.spentPaise > 0L || it.savedPaise > 0L }
                if (!hasAnyData) {
                    Text(
                        text = "No spending or savings recorded in the last 6 months.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val barProducer = remember { CartesianChartModelProducer() }
                    LaunchedEffect(sixMonthPoints) {
                        barProducer.runTransaction {
                            columnModel {
                                series(sixMonthPoints.map { it.spentPaise / 100.0 })
                                series(sixMonthPoints.map { it.savedPaise / 100.0 })
                            }
                        }
                    }
                    val spentCol = rememberLineComponent(
                        fill = Fill(MaterialTheme.colorScheme.primary),
                        thickness = 12.dp,
                        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                    )
                    val savedCol = rememberLineComponent(
                        fill = Fill(semantic.savings),
                        thickness = 12.dp,
                        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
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
                            columnProvider = ColumnCartesianLayer.ColumnProvider.series(spentCol, savedCol),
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
                            .height(210.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                sixMonthPoints.forEach { pt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(pt.monthKey.shortLabel() + " ${pt.monthKey.year}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = buildString {
                                append("Sal: ${pt.salaryPaise?.let(Money::formatInr) ?: "Unset"}")
                                append(" · Sp: ${Money.formatInr(pt.spentPaise)}")
                                append(" · Sv: ${Money.formatInr(pt.savedPaise)}")
                            },
                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Cap Utilization
        if (summary.capSummaries.isNotEmpty()) {
            item {
                OutflowCard {
                    Text("Category caps", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Spacer(Modifier.height(10.dp))
                    summary.capSummaries.forEach { cap ->
                        val isSavings = cap.category.type == CategoryType.SAVINGS
                        val barColor = when (cap.usage.status) {
                            CapStatus.OVER_CAP -> semantic.error
                            CapStatus.WARNING -> semantic.warning
                            CapStatus.NORMAL -> if (isSavings) semantic.savings else MaterialTheme.colorScheme.primary
                        }
                        val statusText = when {
                            isSavings -> "Savings goal · ${cap.usage.status.name.lowercase().replaceFirstChar { it.uppercase() }}"
                            cap.usage.status == CapStatus.OVER_CAP -> "Over cap"
                            cap.usage.status == CapStatus.WARNING -> "Near cap"
                            else -> "Within cap"
                        }
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(cap.category.displayName(showMalayalamLabels), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${Money.formatInr(cap.usage.actualPaise)} / ${Money.formatInr(cap.usage.capPaise)} · $statusText",
                                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                                    color = barColor,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { cap.usage.progressFraction },
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                            )
                        }
                    }
                }
            }
        }

        // Exports
        item {
            OutflowCard {
                Text("Exports (unencrypted)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                Text(
                    text = "Saved through Android's file picker. Exports are report-only and cannot be restored.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = !isExporting,
                        onClick = { pendingNoticeFormat = ExportFormat.XLSX },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (isExporting) "Saving..." else "Excel (.xlsx)")
                    }
                    OutlinedButton(
                        enabled = !isExporting,
                        onClick = { pendingNoticeFormat = ExportFormat.CSV },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("CSV (.csv)")
                    }
                }
            }
        }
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
