package io.github.abhijithreji.outflow.data.export

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDate

class CsvExporterTest {

    @Test
    fun csv_neutralizesFormulasHandlesMalayalamQuotesNewlinesAndSettlements() {
        val month = MonthKey(2026, 12)
        val groceries = Category(1, "Groceries", CategoryType.EXPENSE, "പലചരക്ക്", "shopping_basket", 0xFFF5BE62, 700_000L)
        val cardCat = Category(2, "Credit Card", CategoryType.COMMITMENT, "ക്രെഡിറ്റ് കാർഡ്", "payment", 0xFF90A4AE)
        val entries = listOf(
            ExpenseEntry(
                id = 1,
                amountPaise = 125_050L,
                title = "=SUM(A1:A2)",
                categoryId = 1,
                kind = EntryKind.STANDARD,
                paymentMethod = PaymentMethod.UPI,
                date = LocalDate.of(2026, 12, 10),
                note = "  +cmd, \"quoted\"\nline2",
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 1L,
            ),
            ExpenseEntry(
                id = 2,
                amountPaise = 430_000L,
                title = "Card bill",
                categoryId = 2,
                kind = EntryKind.SETTLEMENT,
                paymentMethod = PaymentMethod.BANK_TRANSFER,
                date = LocalDate.of(2026, 12, 20),
                note = "@malicious",
                createdAtEpochMs = 2L,
                updatedAtEpochMs = 2L,
            ),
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
        assertEquals(125_050L, snapshot.summary.spentPaise)
        assertEquals(430_000L, snapshot.summary.settlementTotalPaise)

        val out = ByteArrayOutputStream()
        CsvExporter.write(snapshot, out)
        val csv = out.toString(StandardCharsets.UTF_8)

        assertTrue(csv.startsWith("Date,Title,Category,Type,Kind,Payment Method,Amount (INR),Note\r\n"))
        assertTrue(csv.contains("'=SUM(A1:A2)"))
        assertTrue(csv.contains("Groceries (പലചരക്ക്)"))
        assertTrue(csv.contains("1250.50"))
        assertTrue(csv.contains("\"'  +cmd, \"\"quoted\"\"\nline2\""))
        assertTrue(csv.contains("SETTLEMENT"))
        assertTrue(csv.contains("'@malicious"))
        assertFalse(csv.contains("₹"))
    }

    @Test
    fun csv_emptyMonthStillWritesHeaders() {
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
        CsvExporter.write(snapshot, out)
        assertEquals(
            "Date,Title,Category,Type,Kind,Payment Method,Amount (INR),Note\r\n",
            out.toString(StandardCharsets.UTF_8),
        )
    }
}
