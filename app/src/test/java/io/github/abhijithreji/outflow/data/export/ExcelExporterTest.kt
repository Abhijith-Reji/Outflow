package io.github.abhijithreji.outflow.data.export

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.zip.ZipFile

class ExcelExporterTest {

    @Test
    fun excel_writesThreeSheetsWithMalayalamAndPrecisionFallback() {
        val month = MonthKey(2026, 12)
        val groceries = Category(1, "Groceries", CategoryType.EXPENSE, "പലചരക്ക്", "shopping_basket", 0xFFF5BE62, 700_000L)
        val cardCat = Category(2, "Credit Card", CategoryType.COMMITMENT, "ക്രെഡിറ്റ് കാർഡ്", "payment", 0xFF90A4AE)
        val entries = listOf(
            ExpenseEntry(1, 125_050L, "Milk & bread", 1, EntryKind.STANDARD, PaymentMethod.UPI, LocalDate.of(2026, 12, 5), note = "=1+1", createdAtEpochMs = 1L, updatedAtEpochMs = 1L),
            ExpenseEntry(2, 430_000L, "Card settle", 2, EntryKind.SETTLEMENT, PaymentMethod.BANK_TRANSFER, LocalDate.of(2026, 12, 20), createdAtEpochMs = 2L, updatedAtEpochMs = 2L),
        )
        val snapshot = ReportSnapshotBuilder.buildExportSnapshot(
            month = month,
            salaries = listOf(MonthlySalary(month, 5_000_000L, 1L)),
            categories = listOf(groceries, cardCat),
            monthEntries = entries,
            templates = emptyList(),
            allPayments = emptyList(),
            showMalayalamLabels = true,
        )

        val out = ByteArrayOutputStream()
        ExcelExporter.write(snapshot, appVersion = "0.1.0", outputStream = out)
        val zipContents = readZipXml(out.toByteArray())

        val workbookXml = zipContents["xl/workbook.xml"].orEmpty()
        assertTrue(workbookXml.contains("Monthly Summary"))
        assertTrue(workbookXml.contains("Daily Expense Log"))
        assertTrue(workbookXml.contains("Commitments &amp; Schedules"))

        val allXml = decodeXmlEntities(zipContents.values.joinToString("\n"))
        assertTrue(allXml.contains("പലചരക്ക്"))
        assertTrue(allXml.contains("1250.5"))
        assertTrue(allXml.contains("SETTLEMENT"))
        assertTrue(allXml.contains("=1+1"))
    }

    private fun decodeXmlEntities(xml: String): String =
        Regex("&#(\\d+);").replace(xml) { it.groupValues[1].toInt().toChar().toString() }
            .let { Regex("&#x([0-9a-fA-F]+);").replace(it) { m -> m.groupValues[1].toInt(16).toChar().toString() } }

    @Test
    fun excel_emptyMonthProducesValidThreeSheetWorkbook() {
        val month = MonthKey(2026, 12)
        val snapshot = ReportSnapshotBuilder.buildExportSnapshot(
            month = month,
            salaries = emptyList(),
            categories = emptyList(),
            monthEntries = emptyList(),
            templates = emptyList(),
            allPayments = emptyList(),
            showMalayalamLabels = false,
        )
        val out = ByteArrayOutputStream()
        ExcelExporter.write(snapshot, appVersion = "0.1.0", outputStream = out)
        val zipContents = readZipXml(out.toByteArray())
        assertTrue(zipContents["xl/workbook.xml"].orEmpty().contains("Monthly Summary"))
        assertTrue(zipContents.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(zipContents.containsKey("xl/worksheets/sheet3.xml"))
    }

    private fun readZipXml(bytes: ByteArray): Map<String, String> {
        val temp = File.createTempFile("outflow_xlsx_test_", ".xlsx")
        return try {
            temp.writeBytes(bytes)
            val map = mutableMapOf<String, String>()
            ZipFile(temp).use { zf ->
                val entries = zf.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.name.endsWith(".xml")) {
                        zf.getInputStream(entry).use { input ->
                            map[entry.name] = input.readBytes().toString(StandardCharsets.UTF_8)
                        }
                    }
                }
            }
            map
        } finally {
            temp.delete()
        }
    }
}
