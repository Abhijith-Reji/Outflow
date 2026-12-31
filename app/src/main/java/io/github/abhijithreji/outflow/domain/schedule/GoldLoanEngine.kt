package io.github.abhijithreji.outflow.domain.schedule

import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

data class GoldInterestDueSummary(
    val scheduledDue: ScheduledPayment,
    val paidInterestPaise: Long,
    val remainingInterestPaise: Long,
    val effectiveStatus: PaymentStatus,
    val isPartiallyPaid: Boolean,
    val partPayments: List<ScheduledPayment>,
)

/**
 * Pure domain rules for Gold Loans (PRD §4 & §8):
 * - Principal derived from opening principal minus all posted principal reductions.
 * - Untouched future interest estimates scale linearly:
 *   `lenderPeriodicInterest * outstandingOnDueDate / originalPrincipal`, rounded half-up.
 * - Part-payment parent invariants: same template, GOLD_LOAN, scheduled interest due (`sched_*`).
 * - Later-allocation guard: blocks principal edits/deletes that push running balance negative.
 * - Renew maturity: extends existing template in place, preserving nominal `dueDay` clamping.
 */
object GoldLoanEngine {

    fun isScheduledInterestDue(payment: ScheduledPayment): Boolean =
        payment.parentInterestPaymentId == null && payment.occurrenceKey.startsWith("sched_")

    fun isPartPayment(payment: ScheduledPayment): Boolean =
        payment.occurrenceKey.startsWith("part_") || payment.parentInterestPaymentId != null

    fun outstandingPrincipalPaise(
        template: CommitmentTemplate,
        payments: List<ScheduledPayment>,
        upToDateInclusive: LocalDate? = null,
        excludePaymentId: Long? = null,
    ): Long {
        val original = template.originalPrincipalPaise ?: return 0L
        val opening = template.openingPrincipalOverridePaise ?: original
        val reductions = payments
            .filter { p ->
                p.id != excludePaymentId &&
                    p.status == PaymentStatus.PAID &&
                    p.principalPaise != null &&
                    (upToDateInclusive == null || (p.paidDate ?: p.dueDate) <= upToDateInclusive)
            }
            .sumOf { it.principalPaise!! }
        return Money.checkedSubtract(opening, reductions).coerceAtLeast(0L)
    }

    /**
     * Scales lender-entered periodic interest by `outstandingOnDueDate / originalPrincipal`,
     * rounded once half-up to the nearest paise.
     */
    fun estimateScaledInterestPaise(
        template: CommitmentTemplate,
        outstandingOnDueDatePaise: Long,
    ): Long {
        val original = template.originalPrincipalPaise ?: return 0L
        if (original <= 0L || outstandingOnDueDatePaise <= 0L) return 0L
        val periodic = template.amountPaise
        if (periodic <= 0L) return 0L
        return BigDecimal.valueOf(periodic)
            .multiply(BigDecimal.valueOf(outstandingOnDueDatePaise))
            .divide(BigDecimal.valueOf(original), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun summarizeInterestDues(
        payments: List<ScheduledPayment>,
    ): List<GoldInterestDueSummary> {
        val scheduled = payments.filter(::isScheduledInterestDue).sortedBy { it.dueDate }
        val partsByParent = payments
            .filter { it.parentInterestPaymentId != null && it.status == PaymentStatus.PAID }
            .groupBy { it.parentInterestPaymentId!! }

        return scheduled.map { due ->
            val children = partsByParent[due.id].orEmpty().sortedByDescending { it.paidDate ?: it.dueDate }
            val paidInterest = children.sumOf { it.interestPaise ?: 0L }
            val targetAmount = due.amountPaise ?: 0L
            val remaining = Money.checkedSubtract(targetAmount, paidInterest).coerceAtLeast(0L)
            val effectiveStatus = when {
                due.status == PaymentStatus.CANCELLED -> PaymentStatus.CANCELLED
                targetAmount > 0L && paidInterest >= targetAmount -> PaymentStatus.PAID
                else -> PaymentStatus.PENDING
            }
            GoldInterestDueSummary(
                scheduledDue = due,
                paidInterestPaise = paidInterest,
                remainingInterestPaise = remaining,
                effectiveStatus = effectiveStatus,
                isPartiallyPaid = effectiveStatus == PaymentStatus.PENDING && paidInterest > 0L,
                partPayments = children,
            )
        }
    }

    fun validatePartPaymentParent(
        childTemplate: CommitmentTemplate,
        parent: ScheduledPayment,
    ): String? {
        if (childTemplate.type != CommitmentType.GOLD_LOAN) {
            return "Interest allocations apply only to gold loans."
        }
        if (parent.templateId != childTemplate.id) {
            return "Selected interest due must belong to the same gold loan."
        }
        if (!isScheduledInterestDue(parent)) {
            return "Selected parent must be a scheduled interest due (not another part-payment)."
        }
        if (parent.status == PaymentStatus.CANCELLED) {
            return "Cannot allocate interest to a cancelled due."
        }
        return null
    }

    fun validatePartPaymentAmounts(
        totalAmountPaise: Long,
        interestPaise: Long,
        principalPaise: Long,
        outstandingPrincipalPaise: Long,
        selectedDueRemainingPaise: Long?,
    ): String? {
        if (totalAmountPaise <= 0L) return "Payment amount must be greater than ₹0."
        if (interestPaise < 0L || principalPaise < 0L) return "Interest and principal cannot be negative."
        if (Money.checkedAdd(interestPaise, principalPaise) != totalAmountPaise) {
            return "Interest + principal must equal the payment total (${Money.formatInr(totalAmountPaise)})."
        }
        if (principalPaise > outstandingPrincipalPaise) {
            return "Principal cannot exceed outstanding balance (${Money.formatInr(outstandingPrincipalPaise)})."
        }
        if (interestPaise > 0L) {
            if (selectedDueRemainingPaise == null) {
                return "Select a scheduled interest due for the interest component."
            }
            if (interestPaise > selectedDueRemainingPaise) {
                return "Interest exceeds the selected due's remaining balance (${Money.formatInr(selectedDueRemainingPaise)})."
            }
        }
        return null
    }

    /**
     * Verifies that replacing or removing an existing payment's principal reduction will not
     * cause total posted principal reductions to exceed the tracked opening principal.
     */
    fun validatePrincipalHistoryAfterChange(
        template: CommitmentTemplate,
        allPayments: List<ScheduledPayment>,
        targetPaymentId: Long,
        newPrincipalPaise: Long,
    ): String? {
        val original = template.originalPrincipalPaise ?: return null
        val opening = template.openingPrincipalOverridePaise ?: original
        val otherPrincipalSum = allPayments
            .filter { it.id != targetPaymentId && it.status == PaymentStatus.PAID && it.principalPaise != null }
            .sumOf { it.principalPaise!! }
        val projectedTotal = Money.checkedAdd(otherPrincipalSum, newPrincipalPaise)
        if (projectedTotal > opening) {
            return "This change would invalidate later principal allocations (total principal would exceed ${Money.formatInr(opening)}). Adjust later part-payments first."
        }
        return null
    }

    fun isEligibleForRenewal(
        template: CommitmentTemplate,
        payments: List<ScheduledPayment>,
    ): Boolean = template.type == CommitmentType.GOLD_LOAN &&
        template.maturityDate != null &&
        outstandingPrincipalPaise(template, payments) > 0L

    fun isValidRenewedFirstDue(
        template: CommitmentTemplate,
        candidateDate: LocalDate,
        newMaturityDate: LocalDate,
    ): Boolean {
        val oldMaturity = template.maturityDate ?: return false
        if (candidateDate <= oldMaturity || candidateDate > newMaturityDate) return false
        if (template.cadence == RecurrenceCadence.CUSTOM_DAYS) return true
        val nominalDay = template.nominalDueDay ?: template.firstTrackedDate.dayOfMonth
        return candidateDate == ScheduleEngine.clampDayToMonth(YearMonth.from(candidateDate), nominalDay)
    }

    fun validateRenewal(
        template: CommitmentTemplate,
        payments: List<ScheduledPayment>,
        newMaturityDate: LocalDate,
        renewedFirstDueDate: LocalDate,
    ): String? {
        val oldMaturity = template.maturityDate
            ?: return "Only gold loans with an existing maturity date can be renewed."
        if (outstandingPrincipalPaise(template, payments) <= 0L) {
            return "Only gold loans with positive outstanding principal can be renewed."
        }
        if (newMaturityDate <= oldMaturity) {
            return "New maturity date must be after ${oldMaturity}."
        }
        if (renewedFirstDueDate <= oldMaturity || renewedFirstDueDate > newMaturityDate) {
            return "First renewed interest due must be after ${oldMaturity} and on or before ${newMaturityDate}."
        }
        if (!isValidRenewedFirstDue(template, renewedFirstDueDate, newMaturityDate)) {
            val day = template.nominalDueDay ?: template.firstTrackedDate.dayOfMonth
            return "For ${template.cadence.label} cadence, choose nominal due day $day (clamped to month-end). Use Schedule Edit to change the due day."
        }
        return null
    }
}
