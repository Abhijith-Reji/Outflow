package io.github.abhijithreji.outflow.domain.accounting

import io.github.abhijithreji.outflow.core.money.CapStatus
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MonthlySummaryCalculatorTest {
    private val groceries = Category(1L, "Groceries", CategoryType.EXPENSE, "പലചരക്ക്", "basket", 0L, capPaise = 700000L, sortOrder = 1)
    private val shopping = Category(2L, "Shopping", CategoryType.EXPENSE, null, "bag", 0L, capPaise = 200000L, sortOrder = 2)
    private val food = Category(3L, "Food & Dining", CategoryType.EXPENSE, null, "food", 0L, sortOrder = 3)
    private val fuel = Category(4L, "Fuel", CategoryType.EXPENSE, null, "fuel", 0L, sortOrder = 4)
    private val utilities = Category(5L, "Utilities", CategoryType.EXPENSE, null, "bolt", 0L, sortOrder = 5)
    private val homeEmi = Category(6L, "Home Loan / EMI", CategoryType.COMMITMENT, null, "home", 0L, sortOrder = 6)
    private val cardCat = Category(7L, "Credit Card", CategoryType.COMMITMENT, null, "card", 0L, sortOrder = 7)
    private val rd = Category(8L, "Recurring Deposit", CategoryType.SAVINGS, null, "rd", 0L, sortOrder = 8)

    private val categories = listOf(groceries, shopping, food, fuel, utilities, homeEmi, cardCat, rd).associateBy { it.id }

    private fun entry(
        id: Long,
        amountPaise: Long,
        title: String,
        catId: Long,
        date: LocalDate,
        kind: EntryKind = EntryKind.STANDARD,
        method: PaymentMethod = PaymentMethod.UPI,
        note: String? = null,
    ) = ExpenseEntry(
        id = id,
        amountPaise = amountPaise,
        title = title,
        categoryId = catId,
        kind = kind,
        paymentMethod = method,
        date = date,
        note = note,
        createdAtEpochMs = id,
        updatedAtEpochMs = id,
    )

    private val decEntries = listOf(
        entry(1, 1200000L, "Home Loan EMI", 6, LocalDate.of(2026, 12, 5), method = PaymentMethod.BANK_TRANSFER),
        entry(2, 300000L, "Monthly RD", 8, LocalDate.of(2026, 12, 10), method = PaymentMethod.BANK_TRANSFER),
        entry(3, 340000L, "Market vegetables", 1, LocalDate.of(2026, 12, 14)),
        entry(4, 280000L, "Supermarket", 1, LocalDate.of(2026, 12, 4), method = PaymentMethod.CREDIT_CARD),
        entry(5, 180000L, "Dinner", 3, LocalDate.of(2026, 12, 19), method = PaymentMethod.DEBIT_CARD),
        entry(6, 120000L, "Lunch", 3, LocalDate.of(2026, 12, 14)),
        entry(7, 150000L, "Clothes", 2, LocalDate.of(2026, 12, 3), method = PaymentMethod.CREDIT_CARD),
        entry(8, 100000L, "Bookshop", 2, LocalDate.of(2026, 12, 19)),
        entry(9, 250000L, "Electricity", 5, LocalDate.of(2026, 12, 17)),
        entry(10, 180000L, "Fuel", 4, LocalDate.of(2026, 12, 25), method = PaymentMethod.CASH, note = "Highway refill"),
    )

    @Test
    fun prdReferenceMonthReconcilesExactlyAndSettlementDoesNotChangeTotals() {
        val month = MonthKey(2026, 12)
        val before = MonthlySummaryCalculator.calculate(
            month = month,
            salaryPaise = 5000000L,
            entries = decEntries,
            categoriesById = categories,
            stillDuePaise = 150000L,
            cardDueKnownPaise = 430000L,
            earlierOverduePaise = 75000L,
        )
        assertEquals(2800000L, before.spentPaise)
        assertEquals(300000L, before.savedPaise)
        assertEquals(150000L, before.stillDuePaise)
        assertEquals(1750000L, before.safeToSpendPaise)
        assertEquals(430000L, before.cardDueKnownPaise)
        assertEquals(75000L, before.earlierOverduePaise)
        assertEquals(CapStatus.WARNING, before.capSummaries.first { it.category.id == 1L }.usage.status)
        assertEquals(CapStatus.OVER_CAP, before.capSummaries.first { it.category.id == 2L }.usage.status)

        // Marking card statement paid adds a SETTLEMENT entry — Spent/Saved/Safe to spend unchanged
        val withSettlement = decEntries + entry(
            id = 11,
            amountPaise = 430000L,
            title = "Everyday credit card",
            catId = 7,
            date = LocalDate.of(2026, 12, 28),
            kind = EntryKind.SETTLEMENT,
            method = PaymentMethod.BANK_TRANSFER,
        )
        val after = MonthlySummaryCalculator.calculate(
            month = month,
            salaryPaise = 5000000L,
            entries = withSettlement,
            categoriesById = categories,
            stillDuePaise = 150000L,
        )
        assertEquals(before.spentPaise, after.spentPaise)
        assertEquals(before.savedPaise, after.savedPaise)
        assertEquals(before.safeToSpendPaise, after.safeToSpendPaise)
        assertEquals(430000L, after.settlementTotalPaise)
        assertNull(after.categoryTotalsPaise[7L])
    }

    @Test
    fun missingSalaryIsDistinctFromExplicitZero() {
        val month = MonthKey(2026, 12)
        val missing = MonthlySummaryCalculator.calculate(month, null, decEntries, categories, stillDuePaise = 150000L)
        assertTrue(missing.isSalaryMissing)
        assertNull(missing.safeToSpendPaise)

        val explicitZero = MonthlySummaryCalculator.calculate(month, 0L, decEntries, categories, stillDuePaise = 150000L)
        assertTrue(explicitZero.isNegativeBudget)
        assertEquals(-3250000L, explicitZero.safeToSpendPaise)
    }

    @Test
    fun salaryCarryForwardAndMonthIsolation() {
        val salaries = listOf(
            MonthlySalary(MonthKey(2026, 1), 5000000L, 1L),
            MonthlySalary(MonthKey(2026, 2), 6000000L, 2L),
        )
        assertEquals(5000000L, MonthlySummaryCalculator.resolveSalaryPaise(MonthKey(2026, 1), salaries))
        assertEquals(6000000L, MonthlySummaryCalculator.resolveSalaryPaise(MonthKey(2026, 2), salaries))
        assertEquals(6000000L, MonthlySummaryCalculator.resolveSalaryPaise(MonthKey(2026, 3), salaries))
        assertNull(MonthlySummaryCalculator.resolveSalaryPaise(MonthKey(2025, 12), salaries))
    }

    @Test
    fun filterAndGroupingHandleSearchSettlementsAndDailyTotals() {
        val month = MonthKey(2026, 12)
        val entriesWithSettlement = decEntries + entry(
            11, 430000L, "Card bill", 7, LocalDate.of(2026, 12, 25),
            kind = EntryKind.SETTLEMENT, method = PaymentMethod.BANK_TRANSFER,
        )
        val searchNote = MonthlySummaryCalculator.filterEntries(
            month, entriesWithSettlement, categories, LedgerFilter(query = "REFILL", paymentMethods = setOf(PaymentMethod.CASH)),
        )
        assertEquals(1, searchNote.size)
        assertEquals(10L, searchNote.first().id)

        val hideSettlement = MonthlySummaryCalculator.filterEntries(
            month, entriesWithSettlement, categories, LedgerFilter(includeSettlements = false),
        )
        assertEquals(10, hideSettlement.size)

        val grouped = MonthlySummaryCalculator.groupByDateNewestFirst(entriesWithSettlement, categories)
        assertEquals(LocalDate.of(2026, 12, 25), grouped.first().date)
        // Settlement on 25 Dec must NOT be added to daily Spent
        assertEquals(180000L, grouped.first().spentPaise)
        assertEquals(0L, grouped.first().savedPaise)
    }
}
