package io.github.abhijithreji.outflow.core.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    @Test
    fun parseRupeesHandlesReferenceAmounts() {
        assertEquals(MoneyParseResult.Success(125050L), Money.parseRupeesToPaise("1250.50"))
        assertEquals(MoneyParseResult.Success(125050L), Money.parseRupeesToPaise("₹1,250.5"))
        assertEquals(MoneyParseResult.Success(5000000L), Money.parseRupeesToPaise("50,000"))
        assertEquals(MoneyParseResult.Success(50L), Money.parseRupeesToPaise(".5"))
        assertEquals(MoneyParseResult.Success(0L), Money.parseRupeesToPaise("0", allowZero = true))
    }

    @Test
    fun parseRupeesRejectsInvalidInputs() {
        assertEquals(MoneyParseResult.Error(MoneyParseError.EMPTY), Money.parseRupeesToPaise("   "))
        assertEquals(MoneyParseResult.Error(MoneyParseError.MUST_BE_POSITIVE), Money.parseRupeesToPaise("0"))
        assertEquals(MoneyParseResult.Error(MoneyParseError.MUST_BE_POSITIVE), Money.parseRupeesToPaise("0.00"))
        assertEquals(MoneyParseResult.Error(MoneyParseError.NEGATIVE), Money.parseRupeesToPaise("-10"))
        assertEquals(MoneyParseResult.Error(MoneyParseError.NEGATIVE), Money.parseRupeesToPaise("−10"))
        assertEquals(MoneyParseResult.Error(MoneyParseError.TOO_MANY_DECIMALS), Money.parseRupeesToPaise("12.345"))
        assertEquals(MoneyParseResult.Error(MoneyParseError.INVALID_FORMAT), Money.parseRupeesToPaise("1e5"))
        assertEquals(MoneyParseResult.Error(MoneyParseError.INVALID_FORMAT), Money.parseRupeesToPaise("1.2.3"))
        assertEquals(MoneyParseResult.Error(MoneyParseError.OVERFLOW), Money.parseRupeesToPaise("999999999999999999"))
    }

    @Test
    fun formatInrUsesIndianGroupingAndMinusBeforeSymbol() {
        assertEquals("₹0", Money.formatInr(0L))
        assertEquals("₹1,250.50", Money.formatInr(125050L))
        assertEquals("₹1,23,456.50", Money.formatInr(12345650L))
        assertEquals("₹1,00,000", Money.formatInr(10000000L))
        assertEquals("−₹12,500", Money.formatInr(-1250000L))
        assertEquals("−₹0.05", Money.formatInr(-5L))
        assertEquals("₹1,250.50", Money.formatInrPlainPositive(125050L))
        // Guard Long.MIN_VALUE formatting without overflow
        assertTrue(Money.formatInr(Long.MIN_VALUE).startsWith("−₹"))
    }

    @Test
    fun formatEditableAndCsvDecimalsAreUngrouped() {
        assertEquals("50000", Money.formatEditableRupees(5000000L))
        assertEquals("1250.50", Money.formatEditableRupees(125050L))
        assertEquals("50000.00", Money.formatCsvDecimal(5000000L))
        assertEquals("-1250.50", Money.formatCsvDecimal(-125050L))
    }

    @Test
    fun capThresholdsUseExactPaiseComparison() {
        // PRD acceptance: Groceries ₹6,200 / ₹7,000 -> WARNING (89% rounded)
        val groceries = Money.evaluateCap(620000L, 700000L)
        assertEquals(CapStatus.WARNING, groceries.status)
        assertEquals("89%", groceries.displayPercent)

        // PRD acceptance: Shopping ₹2,500 / ₹2,000 -> OVER_CAP (125%)
        val shopping = Money.evaluateCap(250000L, 200000L)
        assertEquals(CapStatus.OVER_CAP, shopping.status)
        assertEquals("125%", shopping.displayPercent)

        // Exact boundaries
        assertEquals(CapStatus.NORMAL, Money.evaluateCap(799999L, 1000000L).status)
        assertEquals(CapStatus.WARNING, Money.evaluateCap(800000L, 1000000L).status)
        assertEquals(CapStatus.WARNING, Money.evaluateCap(999999L, 1000000L).status)
        assertEquals(CapStatus.OVER_CAP, Money.evaluateCap(1000000L, 1000000L).status)
    }

    @Test(expected = ArithmeticException::class)
    fun checkedAddDetectsOverflow() {
        Money.checkedAdd(Long.MAX_VALUE, 1L)
    }

    @Test
    fun percentOfSalaryHandlesMissingAndZero() {
        assertNull(Money.percentOfSalary(1000L, null))
        assertNull(Money.percentOfSalary(1000L, 0L))
        assertEquals(56, Money.percentOfSalary(2800000L, 5000000L))
    }
}
