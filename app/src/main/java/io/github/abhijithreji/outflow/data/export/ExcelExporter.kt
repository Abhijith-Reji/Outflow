package io.github.abhijithreji.outflow.data.export

import io.github.abhijithreji.outflow.domain.model.CategoryType
import org.dhatim.fastexcel.Workbook
import org.dhatim.fastexcel.Worksheet
import java.io.OutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/**
 * 3-sheet Excel `.xlsx` writer using `org.dhatim:fastexcel` (Apache-2.0) (PRD §5).
 * - Preserves typed dates and numeric INR values when within Excel's exact precision.
 * - Falls back to exact decimal text above [MAX_EXACT_PAISE] with an explanatory footnote.
 * - Writes all user strings as text cells (never formulas).
 */
object ExcelExporter {
    // Conservative threshold well inside IEEE-754 53-bit exact decimal range (14 digits total).
    private const val MAX_EXACT_PAISE = 99_999_999_999_999L
    private const val AMOUNT_FORMAT = "#,##0.00"
    private const val DATE_FORMAT = "yyyy-mm-dd"
    private const val PERCENT_FORMAT = "0.0%"

    fun write(
        snapshot: ReportExportSnapshot,
        appVersion: String,
        outputStream: OutputStream,
    ) {
        val precisionFallbackUsed = sequenceOf(
            snapshot.summary.salaryPaise,
            snapshot.summary.spentPaise,
            snapshot.summary.savedPaise,
            snapshot.summary.stillDuePaise,
            snapshot.summary.safeToSpendPaise,
            snapshot.summary.cardDueKnownPaise,
            snapshot.summary.earlierOverduePaise,
            snapshot.summary.settlementTotalPaise,
        ).filterNotNull().any { abs(it) > MAX_EXACT_PAISE } ||
            snapshot.ledgerRows.any { abs(it.amountPaise) > MAX_EXACT_PAISE } ||
            snapshot.commitmentRows.any {
                (it.amountPaise != null && abs(it.amountPaise) > MAX_EXACT_PAISE) ||
                    (it.principalPaise != null && abs(it.principalPaise) > MAX_EXACT_PAISE) ||
                    (it.interestPaise != null && abs(it.interestPaise) > MAX_EXACT_PAISE)
            }
        val safeVersion = formatExcelAppVersion(appVersion)
        val wb = Workbook(outputStream, "Outflow", safeVersion)
        try {
            // Sheet 1: Monthly Summary
            val summarySheet = wb.newWorksheet("Monthly Summary")
            var r = 0
            summarySheet.value(r, 0, "Outflow Monthly Summary")
            summarySheet.style(r, 0).bold().set()
            summarySheet.value(r, 1, snapshot.month.displayLabel())
            r += 2

            val s = snapshot.summary
            r = writeSummaryMetric(summarySheet, r, "Month Key", snapshot.month.value)
            summarySheet.value(r, 0, "Salary (INR)")
            if (s.salaryPaise != null) {
                writeAmountCell(summarySheet, r, 1, s.salaryPaise)
            } else {
                summarySheet.value(r, 1, "Not set")
            }
            r++

            summarySheet.value(r, 0, "Spent (INR)")
            writeAmountCell(summarySheet, r++, 1, s.spentPaise)
            summarySheet.value(r, 0, "Saved (INR)")
            writeAmountCell(summarySheet, r++, 1, s.savedPaise)
            summarySheet.value(r, 0, "Still due (INR)")
            writeAmountCell(summarySheet, r++, 1, s.stillDuePaise)

            summarySheet.value(r, 0, "Safe to spend (INR)")
            if (s.safeToSpendPaise != null) {
                writeAmountCell(summarySheet, r, 1, s.safeToSpendPaise)
            } else {
                summarySheet.value(r, 1, "Unavailable (salary unset)")
            }
            r += 2

            summarySheet.value(r, 0, "Outside Safe to spend")
            summarySheet.style(r, 0).bold().set()
            r++
            summarySheet.value(r, 0, "Card statements due - known (INR)")
            writeAmountCell(summarySheet, r++, 1, s.cardDueKnownPaise)
            summarySheet.value(r, 0, "Card statements with unknown amount")
            summarySheet.value(r++, 1, s.cardUnknownCount.toLong())
            summarySheet.value(r, 0, "Earlier overdue obligations (INR)")
            writeAmountCell(summarySheet, r++, 1, s.earlierOverduePaise)
            summarySheet.value(r, 0, "Card settlements posted this month (INR)")
            writeAmountCell(summarySheet, r++, 1, s.settlementTotalPaise)
            r += 1

            summarySheet.value(r, 0, "Category Breakdown (STANDARD entries)")
            summarySheet.style(r, 0).bold().set()
            r++
            listOf("Category", "Type", "Amount (INR)", "% of Salary", "Cap (INR)", "Cap Status").forEachIndexed { col, h ->
                summarySheet.value(r, col, h)
                summarySheet.style(r, col).bold().set()
            }
            r++

            val categoryRows = snapshot.categoriesById.values
                .filter { !it.isArchived || (s.categoryTotalsPaise[it.id] ?: 0L) > 0L }
                .sortedWith(compareBy<io.github.abhijithreji.outflow.domain.model.Category> { it.type.ordinal }.thenBy { it.sortOrder }.thenBy { it.name })

            for (cat in categoryRows) {
                val amount = s.categoryTotalsPaise[cat.id] ?: 0L
                if (amount == 0L && cat.capPaise == null) continue
                summarySheet.value(r, 0, cat.displayName(snapshot.showMalayalamLabels))
                summarySheet.value(r, 1, cat.type.label)
                writeAmountCell(summarySheet, r, 2, amount)
                if (s.salaryPaise != null && s.salaryPaise > 0L) {
                    val ratio = BigDecimal.valueOf(amount)
                        .divide(BigDecimal.valueOf(s.salaryPaise), 6, RoundingMode.HALF_UP)
                        .toDouble()
                    summarySheet.value(r, 3, ratio)
                    summarySheet.style(r, 3).format(PERCENT_FORMAT).set()
                } else {
                    summarySheet.value(r, 3, "N/A")
                }
                if (cat.capPaise != null) {
                    writeAmountCell(summarySheet, r, 4, cat.capPaise)
                    val status = s.capSummaries.firstOrNull { it.category.id == cat.id }?.usage?.status?.name ?: ""
                    summarySheet.value(
                        r,
                        5,
                        if (cat.type == CategoryType.SAVINGS) "SAVINGS_$status" else status,
                    )
                }
                r++
            }

            if (precisionFallbackUsed) {
                r++
                summarySheet.value(
                    r,
                    0,
                    "Note: One or more amounts exceeded Excel's exact numeric precision and were written as exact decimal text.",
                )
            }

            // Sheet 2: Daily Expense Log
            val logSheet = wb.newWorksheet("Daily Expense Log")
            listOf("Date", "Title", "Category", "Type", "Kind", "Payment Method", "Amount (INR)", "Note")
                .forEachIndexed { col, h ->
                    logSheet.value(0, col, h)
                    logSheet.style(0, col).bold().set()
                }
            snapshot.ledgerRows.forEachIndexed { idx, row ->
                val rowIdx = idx + 1
                logSheet.value(rowIdx, 0, row.date)
                logSheet.style(rowIdx, 0).format(DATE_FORMAT).set()
                logSheet.value(rowIdx, 1, row.title)
                logSheet.value(rowIdx, 2, row.categoryName)
                logSheet.value(rowIdx, 3, row.categoryType)
                logSheet.value(rowIdx, 4, row.entryKind)
                logSheet.value(rowIdx, 5, row.paymentMethod)
                writeAmountCell(logSheet, rowIdx, 6, row.amountPaise)
                logSheet.value(rowIdx, 7, row.note)
            }

            // Sheet 3: Commitments & Schedules
            val commSheet = wb.newWorksheet("Commitments & Schedules")
            listOf(
                "Commitment",
                "Type",
                "Status",
                "Original Due Date",
                "Paid Date",
                "Amount (INR)",
                "Progress",
                "Principal (INR)",
                "Interest (INR)",
                "Notes",
            ).forEachIndexed { col, h ->
                commSheet.value(0, col, h)
                commSheet.style(0, col).bold().set()
            }
            snapshot.commitmentRows.forEachIndexed { idx, row ->
                val rowIdx = idx + 1
                commSheet.value(rowIdx, 0, row.commitmentTitle)
                commSheet.value(rowIdx, 1, row.commitmentType)
                commSheet.value(rowIdx, 2, row.status)
                commSheet.value(rowIdx, 3, row.dueDate)
                commSheet.style(rowIdx, 3).format(DATE_FORMAT).set()
                if (row.paidDate != null) {
                    commSheet.value(rowIdx, 4, row.paidDate)
                    commSheet.style(rowIdx, 4).format(DATE_FORMAT).set()
                }
                if (row.amountPaise != null) {
                    writeAmountCell(commSheet, rowIdx, 5, row.amountPaise)
                } else {
                    commSheet.value(rowIdx, 5, "Unknown")
                }
                commSheet.value(rowIdx, 6, row.progressLabel)
                row.principalPaise?.let { writeAmountCell(commSheet, rowIdx, 7, it) }
                row.interestPaise?.let { writeAmountCell(commSheet, rowIdx, 8, it) }
                commSheet.value(rowIdx, 9, row.notesLabel)
            }
        } finally {
            wb.finish()
        }
    }

    private fun formatExcelAppVersion(raw: String): String {
        val parts = raw.split(".").mapNotNull { it.filter(Char::isDigit).takeIf(String::isNotEmpty) }
        val major = (parts.getOrNull(0)?.toIntOrNull() ?: 1).coerceIn(0, 99)
        val minor = (parts.getOrNull(1)?.toIntOrNull() ?: 0).coerceIn(0, 9999)
        return "%d.%d".format(java.util.Locale.ROOT, major, minor)
    }

    private fun writeSummaryMetric(sheet: Worksheet, row: Int, label: String, text: String): Int {
        sheet.value(row, 0, label)
        sheet.value(row, 1, text)
        return row + 1
    }

    /**
     * Writes an INR amount as a numeric cell when within exact IEEE-754 precision,
     * else as exact decimal text. Returns true if text fallback was used.
     */
    private fun writeAmountCell(sheet: Worksheet, row: Int, col: Int, paise: Long): Boolean {
        return if (abs(paise) <= MAX_EXACT_PAISE) {
            sheet.value(row, col, BigDecimal.valueOf(paise).movePointLeft(2).toDouble())
            sheet.style(row, col).format(AMOUNT_FORMAT).set()
            false
        } else {
            sheet.value(row, col, ReportSnapshotBuilder.formatPlainDecimalInr(paise))
            true
        }
    }
}
