package io.github.abhijithreji.outflow.domain.schedule

import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScheduleEngineTest {

    @Test
    fun day31ClampsInShortMonthsAndReturnsTo31In2026And2028() {
        val anchor2026 = LocalDate.of(2026, 1, 31)
        assertEquals(LocalDate.of(2026, 2, 28), ScheduleEngine.dateAtStep(anchor2026, RecurrenceCadence.MONTHLY, 31, null, 1))
        assertEquals(LocalDate.of(2026, 3, 31), ScheduleEngine.dateAtStep(anchor2026, RecurrenceCadence.MONTHLY, 31, null, 2))
        assertEquals(LocalDate.of(2026, 4, 30), ScheduleEngine.dateAtStep(anchor2026, RecurrenceCadence.MONTHLY, 31, null, 3))
        assertEquals(LocalDate.of(2026, 5, 31), ScheduleEngine.dateAtStep(anchor2026, RecurrenceCadence.MONTHLY, 31, null, 4))

        val anchor2028 = LocalDate.of(2028, 1, 31)
        assertEquals(LocalDate.of(2028, 2, 29), ScheduleEngine.dateAtStep(anchor2028, RecurrenceCadence.MONTHLY, 31, null, 1))
        assertEquals(LocalDate.of(2028, 3, 31), ScheduleEngine.dateAtStep(anchor2028, RecurrenceCadence.MONTHLY, 31, null, 2))
    }

    @Test
    fun ongoingLoanWith10Of24PaidStartsAtInstallment11AndStopsAt24() {
        val template = CommitmentTemplate(
            id = 1L,
            type = CommitmentType.LOAN_EMI,
            title = "Car Loan",
            categoryId = 2L,
            firstTrackedDate = LocalDate.of(2026, 12, 5),
            scheduleAnchorDate = LocalDate.of(2026, 12, 5),
            cadence = RecurrenceCadence.MONTHLY,
            nominalDueDay = 5,
            amountPaise = 12_000_00L,
            originalPrincipalPaise = 2_40_000_00L,
            annualRateBps = 950,
            tenureMonths = 24,
            priorPaidCount = 10,
        )
        val occurrences = ScheduleEngine.generateOccurrences(
            template = template,
            existing = emptyList(),
            throughDate = LocalDate.of(2029, 12, 31),
            includeNextUpcoming = false,
        )
        assertEquals(14, occurrences.size)
        assertEquals(11, occurrences.first().installmentNumber)
        assertEquals("inst_11", occurrences.first().occurrenceKey)
        assertEquals(24, occurrences.last().installmentNumber)
        assertEquals("inst_24", occurrences.last().occurrenceKey)
    }

    @Test
    fun customDaysCadenceAdvancesByFixedInterval() {
        val template = CommitmentTemplate(
            id = 2L,
            type = CommitmentType.CUSTOM,
            title = "Water Can",
            categoryId = 5L,
            firstTrackedDate = LocalDate.of(2026, 12, 1),
            scheduleAnchorDate = LocalDate.of(2026, 12, 1),
            cadence = RecurrenceCadence.CUSTOM_DAYS,
            intervalDays = 10,
            amountPaise = 300_00L,
        )
        val generated = ScheduleEngine.generateOccurrences(
            template = template,
            existing = emptyList(),
            throughDate = LocalDate.of(2026, 12, 31),
            includeNextUpcoming = true,
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 11),
                LocalDate.of(2026, 12, 21),
                LocalDate.of(2026, 12, 31),
                LocalDate.of(2027, 1, 10),
            ),
            generated.map { it.dueDate },
        )
    }

    @Test
    fun termsEditPreviewPreservesPastPaidAndOverriddenRows() {
        val template = CommitmentTemplate(
            id = 3L,
            type = CommitmentType.CUSTOM,
            title = "Gym",
            categoryId = 5L,
            firstTrackedDate = LocalDate.of(2026, 11, 10),
            scheduleAnchorDate = LocalDate.of(2026, 11, 10),
            cadence = RecurrenceCadence.MONTHLY,
            nominalDueDay = 10,
            amountPaise = 1_500_00L,
        )
        val existing = listOf(
            ScheduledPayment(1L, 3L, "sched_2026-11-10", dueDate = LocalDate.of(2026, 11, 10), amountPaise = 1_500_00L, status = PaymentStatus.PAID, expenseId = 9L),
            ScheduledPayment(2L, 3L, "sched_2026-12-10", dueDate = LocalDate.of(2026, 12, 10), amountPaise = 1_500_00L, status = PaymentStatus.PENDING),
            ScheduledPayment(3L, 3L, "sched_2027-01-10", dueDate = LocalDate.of(2027, 1, 10), amountPaise = 1_800_00L, isOverridden = true, status = PaymentStatus.PENDING),
            ScheduledPayment(4L, 3L, "sched_2027-02-10", dueDate = LocalDate.of(2027, 2, 10), amountPaise = 1_500_00L, status = PaymentStatus.PENDING),
        )
        val preview = ScheduleEngine.previewTermsEdit(
            current = template,
            existing = existing,
            newAmountPaise = 2_000_00L,
            newCadence = RecurrenceCadence.MONTHLY,
            newNominalDueDay = 15,
            newIntervalDays = null,
            today = LocalDate.of(2026, 12, 31),
        )
        assertEquals(listOf(4L), preview.replacedPendingIds)
        assertEquals(3, preview.preservedOccurrencesCount)
        assertEquals(LocalDate.of(2027, 2, 15), preview.newAnchorDate)
        assertFalse(ScheduleEngine.isValidInitialFirstDue(LocalDate.of(2026, 2, 15), RecurrenceCadence.MONTHLY, 10))
        assertTrue(ScheduleEngine.isValidInitialFirstDue(LocalDate.of(2026, 2, 28), RecurrenceCadence.MONTHLY, 31))
    }
}
