package io.github.abhijithreji.outflow.data.reminder

import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.model.TemplateStatus
import io.github.abhijithreji.outflow.domain.schedule.GoldLoanEngine
import java.time.LocalDate

enum class ReminderStage {
    LEAD,
    DUE_DAY,
}

data class ReminderCandidate(
    val paymentId: Long,
    val templateId: Long,
    val dueDate: LocalDate,
    val stage: ReminderStage,
    val dedupKey: String,
    val notificationId: Int,
)

/**
 * Pure local reminder rules (PRD §5):
 * - Lead-time reminder fires when `today` is within `[dueDate - leadDays, dueDate - 1]` (skipped if leadDays == 0).
 * - Due-day reminder fires on `today == dueDate`.
 * - Suppresses paid, cancelled, archived, and gold child part-payment rows.
 * - Deduplicates via `(paymentId, dueDateIso, stage)`.
 */
object ReminderEvaluator {
    fun evaluate(
        templates: List<CommitmentTemplate>,
        payments: List<ScheduledPayment>,
        today: LocalDate,
        leadDays: Int,
        deliveredKeys: Set<String>,
    ): List<ReminderCandidate> {
        val activeTemplates = templates
            .filter { it.status == TemplateStatus.ACTIVE }
            .associateBy { it.id }

        val candidates = mutableListOf<ReminderCandidate>()
        for (payment in payments) {
            if (payment.status != PaymentStatus.PENDING) continue
            if (GoldLoanEngine.isPartPayment(payment)) continue
            val template = activeTemplates[payment.templateId] ?: continue

            val stage = when {
                today == payment.dueDate -> ReminderStage.DUE_DAY
                leadDays > 0 && today >= payment.dueDate.minusDays(leadDays.toLong()) && today < payment.dueDate ->
                    ReminderStage.LEAD
                else -> continue
            }

            val dedupKey = "${payment.id}|${payment.dueDate}|${stage.name}"
            if (dedupKey in deliveredKeys) continue

            candidates.add(
                ReminderCandidate(
                    paymentId = payment.id,
                    templateId = template.id,
                    dueDate = payment.dueDate,
                    stage = stage,
                    dedupKey = dedupKey,
                    notificationId = stableNotificationId(payment.id, stage),
                ),
            )
        }
        return candidates
    }

    fun stableNotificationId(paymentId: Long, stage: ReminderStage): Int {
        val base = ((paymentId * 10L) + stage.ordinal).toInt()
        return if (base > 0) base else 1000 + (base and 0x7FFF)
    }
}
