package io.github.abhijithreji.outflow.domain.schedule

import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import java.math.BigDecimal
import java.math.RoundingMode

data class EmiSplitEstimate(
    val openingPrincipalPaise: Long,
    val totalPaymentPaise: Long,
    val interestPaise: Long,
    val principalPaise: Long,
    val remainingPrincipalPaise: Long,
    val isInsufficientEmi: Boolean,
    val hasResidualAfterFinal: Boolean,
    val rawInterestPaise: Long,
)

/**
 * Exact reducing-balance EMI estimator per PRD §4:
 * - Monthly interest = `openingPrincipal × annualRateBps / 120_000`, rounded half-up to paise.
 * - Never capitalizes interest or silently writes off principal.
 * - Principal is bounded to `0..openingPrincipal`, with the remainder assigned to interest.
 */
object EmiCalculator {
    private val DIVISOR = BigDecimal.valueOf(120_000L)

    fun monthlyInterestPaise(openingPrincipalPaise: Long, annualRateBps: Int): Long {
        require(openingPrincipalPaise >= 0L) { "Principal cannot be negative: $openingPrincipalPaise" }
        require(annualRateBps >= 0) { "Annual rate bps cannot be negative: $annualRateBps" }
        if (openingPrincipalPaise == 0L || annualRateBps == 0) return 0L
        return BigDecimal.valueOf(openingPrincipalPaise)
            .multiply(BigDecimal.valueOf(annualRateBps.toLong()))
            .divide(DIVISOR, 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Resolves the starting principal right before the first tracked installment.
     * Preference: explicit lender opening balance > original - prior principal paid > simulated prior installments.
     */
    fun resolveTrackedOpeningPrincipalPaise(template: CommitmentTemplate): Long {
        val original = template.originalPrincipalPaise ?: return 0L
        template.openingPrincipalOverridePaise?.let { return it.coerceAtLeast(0L) }
        template.priorPrincipalPaidPaise?.let { paid ->
            return Money.checkedSubtract(original, paid).coerceAtLeast(0L)
        }
        val rateBps = template.annualRateBps ?: 0
        var balance = original
        repeat(template.priorPaidCount) {
            if (balance <= 0L) return 0L
            val split = estimateSplit(
                openingPrincipalPaise = balance,
                paymentPaise = template.amountPaise,
                annualRateBps = rateBps,
                isFinalInstallment = false,
            )
            balance = split.remainingPrincipalPaise
        }
        return balance
    }

    /**
     * Computes current outstanding principal by subtracting all posted (PAID) principal reductions
     * from the tracked opening principal.
     */
    fun currentOutstandingPrincipalPaise(
        template: CommitmentTemplate,
        payments: List<ScheduledPayment>,
        excludePaymentId: Long? = null,
    ): Long {
        var balance = resolveTrackedOpeningPrincipalPaise(template)
        val paidPrincipal = payments
            .filter {
                it.status == PaymentStatus.PAID &&
                    it.id != excludePaymentId &&
                    it.principalPaise != null
            }
            .sumOf { it.principalPaise!! }
        balance = Money.checkedSubtract(balance, paidPrincipal).coerceAtLeast(0L)
        return balance
    }

    fun estimateSplit(
        openingPrincipalPaise: Long,
        paymentPaise: Long,
        annualRateBps: Int,
        isFinalInstallment: Boolean,
    ): EmiSplitEstimate {
        require(openingPrincipalPaise >= 0L)
        require(paymentPaise > 0L)
        val rawInterest = monthlyInterestPaise(openingPrincipalPaise, annualRateBps)
        val rawPrincipal = Money.checkedSubtract(paymentPaise, rawInterest)
        val principal = rawPrincipal.coerceIn(0L, openingPrincipalPaise)
        val interest = Money.checkedSubtract(paymentPaise, principal)
        val remaining = Money.checkedSubtract(openingPrincipalPaise, principal)
        return EmiSplitEstimate(
            openingPrincipalPaise = openingPrincipalPaise,
            totalPaymentPaise = paymentPaise,
            interestPaise = interest,
            principalPaise = principal,
            remainingPrincipalPaise = remaining,
            isInsufficientEmi = paymentPaise < rawInterest,
            hasResidualAfterFinal = isFinalInstallment && remaining > 0L,
            rawInterestPaise = rawInterest,
        )
    }

    fun validateManualSplit(
        paymentPaise: Long,
        principalPaise: Long,
        interestPaise: Long,
        openingPrincipalPaise: Long,
    ): String? {
        if (principalPaise < 0L || interestPaise < 0L) return "Principal and interest cannot be negative."
        if (Money.checkedAdd(principalPaise, interestPaise) != paymentPaise) {
            return "Principal + interest must equal the total payment (${Money.formatInr(paymentPaise)})."
        }
        if (principalPaise > openingPrincipalPaise) {
            return "Principal cannot exceed remaining balance (${Money.formatInr(openingPrincipalPaise)})."
        }
        return null
    }
}
