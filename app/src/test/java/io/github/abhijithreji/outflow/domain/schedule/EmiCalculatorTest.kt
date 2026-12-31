package io.github.abhijithreji.outflow.domain.schedule

import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EmiCalculatorTest {

    @Test
    fun interestRoundsHalfUpAndSplitReconcilesExactly() {
        // ₹1,00,000 at 12.00% (1200 bps) => exact ₹1,000 monthly interest
        val split = EmiCalculator.estimateSplit(
            openingPrincipalPaise = 1_00_000_00L,
            paymentPaise = 5_000_00L,
            annualRateBps = 1200,
            isFinalInstallment = false,
        )
        assertEquals(1_000_00L, split.interestPaise)
        assertEquals(4_000_00L, split.principalPaise)
        assertEquals(96_000_00L, split.remainingPrincipalPaise)
        assertFalse(split.isInsufficientEmi)
        assertEquals(split.totalPaymentPaise, split.principalPaise + split.interestPaise)
    }

    @Test
    fun insufficientEmiAndResidualAfterFinalAreFlaggedWithoutCapitalizing() {
        val lowEmi = EmiCalculator.estimateSplit(
            openingPrincipalPaise = 1_00_000_00L,
            paymentPaise = 800_00L,
            annualRateBps = 1200,
            isFinalInstallment = true,
        )
        assertTrue(lowEmi.isInsufficientEmi)
        assertTrue(lowEmi.hasResidualAfterFinal)
        assertEquals(0L, lowEmi.principalPaise)
        assertEquals(800_00L, lowEmi.interestPaise)
        assertEquals(1_00_000_00L, lowEmi.remainingPrincipalPaise)
    }

    @Test
    fun openingPrincipalPrefersLenderOverrideOverSimulation() {
        val base = CommitmentTemplate(
            id = 1L,
            type = CommitmentType.LOAN_EMI,
            title = "Home Loan",
            categoryId = 2L,
            firstTrackedDate = LocalDate.of(2026, 12, 5),
            scheduleAnchorDate = LocalDate.of(2026, 12, 5),
            cadence = RecurrenceCadence.MONTHLY,
            nominalDueDay = 5,
            amountPaise = 12_000_00L,
            originalPrincipalPaise = 5_00_000_00L,
            annualRateBps = 900,
            tenureMonths = 60,
            priorPaidCount = 10,
            openingPrincipalOverridePaise = 4_12_345_00L,
        )
        assertEquals(4_12_345_00L, EmiCalculator.resolveTrackedOpeningPrincipalPaise(base))
        assertNull(EmiCalculator.validateManualSplit(12_000_00L, 8_000_00L, 4_000_00L, 4_12_345_00L))
        assertNotNull(EmiCalculator.validateManualSplit(12_000_00L, 8_000_00L, 3_000_00L, 4_12_345_00L))
        assertNotNull(EmiCalculator.validateManualSplit(12_000_00L, 12_000_00L, 0L, 5_000_00L))
    }
}
