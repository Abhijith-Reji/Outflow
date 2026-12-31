package io.github.abhijithreji.outflow.data.reminder

import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.model.TemplateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReminderEvaluatorTest {

    private fun tmpl(id: Long = 1L, status: TemplateStatus = TemplateStatus.ACTIVE) = CommitmentTemplate(
        id = id,
        type = CommitmentType.CUSTOM,
        title = "Internet Bill",
        categoryId = 5L,
        firstTrackedDate = LocalDate.of(2026, 12, 10),
        scheduleAnchorDate = LocalDate.of(2026, 12, 10),
        amountPaise = 999_00L,
        status = status,
    )

    @Test
    fun emitsLeadOnceAllowsDelayedLeadAndSuppressesPaidAndArchived() {
        val due = ScheduledPayment(10L, 1L, "sched_2026-12-10", dueDate = LocalDate.of(2026, 12, 10), amountPaise = 999_00L, status = PaymentStatus.PENDING)
        val paid = due.copy(id = 11L, occurrenceKey = "sched_2026-12-11", status = PaymentStatus.PAID)

        // Lead window (leadDays = 2): Dec 8 -> fires LEAD
        val dec8 = ReminderEvaluator.evaluate(listOf(tmpl()), listOf(due, paid), LocalDate.of(2026, 12, 8), leadDays = 2, emptySet())
        assertEquals(1, dec8.size)
        assertEquals(ReminderStage.LEAD, dec8.single().stage)

        // Deduplicated on repeat check
        val repeat = ReminderEvaluator.evaluate(listOf(tmpl()), listOf(due), LocalDate.of(2026, 12, 9), leadDays = 2, setOf(dec8.single().dedupKey))
        assertTrue(repeat.isEmpty())

        // Due day fires DUE_DAY
        val dec10 = ReminderEvaluator.evaluate(listOf(tmpl()), listOf(due), LocalDate.of(2026, 12, 10), leadDays = 2, setOf(dec8.single().dedupKey))
        assertEquals(ReminderStage.DUE_DAY, dec10.single().stage)

        // Lead days = 0 -> no lead reminder before due date
        assertTrue(ReminderEvaluator.evaluate(listOf(tmpl()), listOf(due), LocalDate.of(2026, 12, 9), leadDays = 0, emptySet()).isEmpty())

        // Archived template suppresses reminder
        assertTrue(ReminderEvaluator.evaluate(listOf(tmpl(status = TemplateStatus.ARCHIVED)), listOf(due), LocalDate.of(2026, 12, 10), leadDays = 2, emptySet()).isEmpty())
    }
}
