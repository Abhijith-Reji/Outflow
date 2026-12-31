package io.github.abhijithreji.outflow.domain.schedule

import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GoldLoanEngineTest {

    private fun sampleGoldLoan(
        dueDay: Int = 10,
        maturity: LocalDate? = LocalDate.of(2026, 1, 31),
        cadence: RecurrenceCadence = RecurrenceCadence.MONTHLY,
    ) = CommitmentTemplate(
        id = 20L,
        type = CommitmentType.GOLD_LOAN,
        title = "Gold Loan #1",
        categoryId = 3L,
        firstTrackedDate = LocalDate.of(2025, 1, dueDay),
        scheduleAnchorDate = LocalDate.of(2025, 1, dueDay),
        cadence = cadence,
        intervalDays = if (cadence == RecurrenceCadence.CUSTOM_DAYS) 30 else null,
        nominalDueDay = if (cadence == RecurrenceCadence.CUSTOM_DAYS) null else dueDay,
        amountPaise = 1_500_00L,
        originalPrincipalPaise = 1_00_000_00L,
        annualRateBps = 1800,
        maturityDate = maturity,
    )

    @Test
    fun partPaymentReducesPrincipalAndScalesFutureInterest() {
        val gold = sampleGoldLoan()
        val part = ScheduledPayment(
            id = 2L,
            templateId = 20L,
            occurrenceKey = "part_2",
            dueDate = LocalDate.of(2025, 12, 10),
            paidDate = LocalDate.of(2025, 12, 12),
            amountPaise = 10_000_00L,
            principalPaise = 8_500_00L,
            interestPaise = 1_500_00L,
            status = PaymentStatus.PAID,
            expenseId = 101L,
            parentInterestPaymentId = 1L,
        )
        val remaining = GoldLoanEngine.outstandingPrincipalPaise(gold, listOf(part))
        assertEquals(91_500_00L, remaining)
        // ₹1,500 * 91,500 / 100,000 = ₹1,372.50 (137250L paise)
        assertEquals(1_372_50L, GoldLoanEngine.estimateScaledInterestPaise(gold, remaining))
    }

    @Test
    fun partialInterestLeavesRemainingDueOpenAndBlocksInvalidParents() {
        val gold1 = sampleGoldLoan()
        val gold2 = gold1.copy(id = 21L)
        val due = ScheduledPayment(1L, 20L, "sched_2026-01-10", dueDate = LocalDate.of(2026, 1, 10), amountPaise = 1_500_00L, status = PaymentStatus.PENDING)
        val partial = ScheduledPayment(2L, 20L, "part_2", dueDate = LocalDate.of(2026, 1, 10), paidDate = LocalDate.of(2026, 1, 11), amountPaise = 500_00L, interestPaise = 500_00L, principalPaise = 0L, status = PaymentStatus.PAID, parentInterestPaymentId = 1L)
        val otherLoanDue = due.copy(id = 3L, templateId = 21L)

        val summary = GoldLoanEngine.summarizeInterestDues(listOf(due, partial)).single()
        assertTrue(summary.isPartiallyPaid)
        assertEquals(500_00L, summary.paidInterestPaise)
        assertEquals(1_000_00L, summary.remainingInterestPaise)
        assertEquals(PaymentStatus.PENDING, summary.effectiveStatus)

        assertNull(GoldLoanEngine.validatePartPaymentParent(gold1, due))
        assertNotNull(GoldLoanEngine.validatePartPaymentParent(gold1, otherLoanDue))
        assertNotNull(GoldLoanEngine.validatePartPaymentParent(gold1, partial))
        assertNotNull(GoldLoanEngine.validatePartPaymentParent(gold2, due))
    }

    @Test
    fun renewalEnforcesNominalDueDayClampingAndPreservesDay31Return() {
        val goldDay10 = sampleGoldLoan(dueDay = 10, maturity = LocalDate.of(2026, 1, 31))
        assertNull(GoldLoanEngine.validateRenewal(goldDay10, emptyList(), LocalDate.of(2027, 1, 31), LocalDate.of(2026, 2, 10)))
        assertNotNull(GoldLoanEngine.validateRenewal(goldDay10, emptyList(), LocalDate.of(2027, 1, 31), LocalDate.of(2026, 2, 15)))
        assertFalse(GoldLoanEngine.isValidRenewedFirstDue(goldDay10, LocalDate.of(2026, 1, 10), LocalDate.of(2027, 1, 31)))

        val goldDay31 = sampleGoldLoan(dueDay = 31, maturity = LocalDate.of(2026, 1, 31))
        val anchor = LocalDate.of(2026, 2, 28)
        assertTrue(GoldLoanEngine.isValidRenewedFirstDue(goldDay31, anchor, LocalDate.of(2027, 1, 31)))
        assertEquals(LocalDate.of(2026, 3, 31), ScheduleEngine.dateAtStep(anchor, RecurrenceCadence.MONTHLY, 31, null, 1))
    }
}
