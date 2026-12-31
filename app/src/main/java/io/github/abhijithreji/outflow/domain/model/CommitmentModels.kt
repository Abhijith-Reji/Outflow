package io.github.abhijithreji.outflow.domain.model

import io.github.abhijithreji.outflow.core.time.MonthKey
import java.time.LocalDate

enum class CommitmentType(val label: String) {
    LOAN_EMI("Loan / EMI"),
    GOLD_LOAN("Gold Loan"),
    RD("Recurring Deposit"),
    CREDIT_CARD("Credit Card"),
    CUSTOM("Custom Bill"),
}

enum class RecurrenceCadence(val label: String, val monthsStep: Long?) {
    MONTHLY("Monthly", 1L),
    QUARTERLY("Quarterly", 3L),
    HALF_YEARLY("Half-yearly", 6L),
    YEARLY("Yearly", 12L),
    CUSTOM_DAYS("Every N days", null),
}

enum class TemplateStatus(val label: String) {
    ACTIVE("Active"),
    COMPLETED("Completed"),
    ARCHIVED("Archived"),
}

enum class PaymentStatus(val label: String) {
    PENDING("Pending"),
    PAID("Paid"),
    CANCELLED("Cancelled"),
}

data class CommitmentTemplate(
    val id: Long = 0L,
    val type: CommitmentType,
    val title: String,
    val categoryId: Long,
    val institution: String? = null,
    val firstTrackedDate: LocalDate,
    val firstStatementMonth: MonthKey? = null,
    val scheduleAnchorDate: LocalDate,
    val generationBoundaryDate: LocalDate? = null,
    val cadence: RecurrenceCadence = RecurrenceCadence.MONTHLY,
    val intervalDays: Int? = null,
    val nominalDueDay: Int? = null,
    val nominalStatementDay: Int? = null,
    val amountPaise: Long = 0L,
    val originalPrincipalPaise: Long? = null,
    val annualRateBps: Int? = null,
    val tenureMonths: Int? = null,
    val priorPaidCount: Int = 0,
    val openingPrincipalOverridePaise: Long? = null,
    val priorPrincipalPaidPaise: Long? = null,
    val priorInterestPaidPaise: Long? = null,
    val maturityDate: LocalDate? = null,
    val renewalCount: Int = 0,
    val status: TemplateStatus = TemplateStatus.ACTIVE,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
) {
    init {
        require(title.isNotBlank()) { "Commitment title cannot be blank" }
        require(amountPaise >= 0L) { "Amount cannot be negative: $amountPaise" }
        require(priorPaidCount >= 0) { "Prior paid count cannot be negative: $priorPaidCount" }
        if (cadence == RecurrenceCadence.CUSTOM_DAYS) {
            require(intervalDays != null && intervalDays > 0) {
                "CUSTOM_DAYS cadence requires positive intervalDays"
            }
        }
        if (tenureMonths != null) {
            require(tenureMonths > 0) { "Tenure must be positive: $tenureMonths" }
            require(priorPaidCount <= tenureMonths) {
                "Prior paid count ($priorPaidCount) cannot exceed tenure ($tenureMonths)"
            }
        }
        if (nominalDueDay != null) {
            require(nominalDueDay in 1..31) { "Due day must be 1..31: $nominalDueDay" }
        }
    }

    val isFinite: Boolean
        get() = type == CommitmentType.LOAN_EMI || type == CommitmentType.RD

    val remainingInstallmentsFromStart: Int?
        get() = tenureMonths?.let { (it - priorPaidCount).coerceAtLeast(0) }
}

data class ScheduledPayment(
    val id: Long = 0L,
    val templateId: Long,
    val occurrenceKey: String,
    val installmentNumber: Int? = null,
    val cardStatementMonth: MonthKey? = null,
    val dueDate: LocalDate,
    val paidDate: LocalDate? = null,
    val amountPaise: Long?,
    val principalPaise: Long? = null,
    val interestPaise: Long? = null,
    val isEstimated: Boolean = false,
    val isOverridden: Boolean = false,
    val status: PaymentStatus = PaymentStatus.PENDING,
    val expenseId: Long? = null,
    val parentInterestPaymentId: Long? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
) {
    val dueMonth: MonthKey
        get() = MonthKey.fromDate(dueDate)

    val isOverdueAsOf: (LocalDate) -> Boolean
        get() = { today -> status == PaymentStatus.PENDING && dueDate < today }
}

data class CommitmentSummaryItem(
    val template: CommitmentTemplate,
    val category: Category?,
    val nextDue: ScheduledPayment?,
    val overdueCount: Int,
    val overdueTotalPaise: Long,
    val paidCount: Int,
    val paidTotalPaise: Long,
    val remainingInstallments: Int?,
    val estimatedOutstandingPrincipalPaise: Long?,
)
