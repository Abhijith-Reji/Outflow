package io.github.abhijithreji.outflow.domain.repository

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

sealed interface CommitmentWriteResult {
    data class Success(val id: Long) : CommitmentWriteResult
    data class Error(val message: String) : CommitmentWriteResult
}

data class LinkedPaymentUndoToken(
    val payment: ScheduledPayment,
    val expense: ExpenseEntry,
    val previousTemplateStatus: io.github.abhijithreji.outflow.domain.model.TemplateStatus,
)

sealed interface LinkedPaymentWriteResult {
    data class Success(val payment: ScheduledPayment, val expense: ExpenseEntry) : LinkedPaymentWriteResult
    data class Deleted(val undoToken: LinkedPaymentUndoToken, val reopenedDueDate: LocalDate) : LinkedPaymentWriteResult
    data class Error(val message: String) : LinkedPaymentWriteResult
}

interface CommitmentRepository {
    fun observeTemplates(): Flow<List<CommitmentTemplate>>
    fun observeAllPayments(): Flow<List<ScheduledPayment>>
    fun observePaymentsForTemplate(templateId: Long): Flow<List<ScheduledPayment>>
    suspend fun getPaymentByExpenseId(expenseId: Long): ScheduledPayment?
    suspend fun getTemplateById(id: Long): CommitmentTemplate?
    suspend fun materializeThrough(month: MonthKey, today: LocalDate)

    suspend fun createTemplate(
        type: CommitmentType,
        title: String,
        categoryId: Long,
        institution: String?,
        firstTrackedDate: LocalDate,
        cadence: RecurrenceCadence,
        intervalDays: Int?,
        nominalDueDay: Int?,
        amountPaise: Long,
        originalPrincipalPaise: Long?,
        annualRateBps: Int?,
        tenureMonths: Int?,
        priorPaidCount: Int,
        openingPrincipalOverridePaise: Long?,
        priorPrincipalPaidPaise: Long?,
        priorInterestPaidPaise: Long?,
        maturityDate: LocalDate?,
        today: LocalDate,
    ): CommitmentWriteResult

    suspend fun updateMetadata(
        templateId: Long,
        title: String,
        institution: String?,
    ): CommitmentWriteResult

    suspend fun updateTermsWithPreview(
        templateId: Long,
        newAmountPaise: Long,
        newCadence: RecurrenceCadence,
        newNominalDueDay: Int?,
        newIntervalDays: Int?,
        today: LocalDate,
    ): CommitmentWriteResult

    suspend fun setArchived(templateId: Long, archived: Boolean, today: LocalDate): CommitmentWriteResult

    suspend fun deleteUnusedTemplate(templateId: Long): CommitmentWriteResult

    suspend fun overridePendingAmount(paymentId: Long, newAmountPaise: Long): CommitmentWriteResult

    suspend fun markAsPaid(
        paymentId: Long,
        amountPaise: Long,
        paidDate: LocalDate,
        paymentMethod: PaymentMethod,
        principalPaise: Long?,
        interestPaise: Long?,
        isEstimated: Boolean,
        today: LocalDate,
    ): LinkedPaymentWriteResult

    suspend fun updateLinkedPayment(
        paymentId: Long,
        amountPaise: Long,
        paidDate: LocalDate,
        paymentMethod: PaymentMethod,
        principalPaise: Long?,
        interestPaise: Long?,
        isEstimated: Boolean,
        today: LocalDate,
    ): LinkedPaymentWriteResult

    suspend fun deleteLinkedPayment(paymentId: Long): LinkedPaymentWriteResult

    suspend fun undoDeleteLinkedPayment(token: LinkedPaymentUndoToken): LinkedPaymentWriteResult
}
