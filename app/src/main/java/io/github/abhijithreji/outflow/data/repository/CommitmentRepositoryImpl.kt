package io.github.abhijithreji.outflow.data.repository

import androidx.room.withTransaction
import io.github.abhijithreji.outflow.core.common.OutflowWriteGate
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.data.local.ExpenseEntity
import io.github.abhijithreji.outflow.data.local.OutflowDatabase
import io.github.abhijithreji.outflow.data.local.OutflowDatabaseHolder
import io.github.abhijithreji.outflow.data.local.ScheduledPaymentEntity
import io.github.abhijithreji.outflow.data.local.toDomain
import io.github.abhijithreji.outflow.data.local.toEntity
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.model.TemplateStatus
import io.github.abhijithreji.outflow.domain.repository.CommitmentRepository
import io.github.abhijithreji.outflow.domain.repository.CommitmentWriteResult
import io.github.abhijithreji.outflow.domain.repository.LinkedPaymentUndoToken
import io.github.abhijithreji.outflow.domain.repository.LinkedPaymentWriteResult
import io.github.abhijithreji.outflow.domain.schedule.CardCycleEngine
import io.github.abhijithreji.outflow.domain.schedule.EmiCalculator
import io.github.abhijithreji.outflow.domain.schedule.GoldLoanEngine
import io.github.abhijithreji.outflow.domain.schedule.ScheduleEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommitmentRepositoryImpl @Inject constructor(
    private val holder: OutflowDatabaseHolder,
    private val writeGate: OutflowWriteGate,
) : CommitmentRepository {

    override fun observeTemplates(): Flow<List<CommitmentTemplate>> =
        holder.requireOpenDatabase().commitmentTemplateDao().observeAll().map { rows ->
            rows.map { it.toDomain() }
        }

    override fun observeAllPayments(): Flow<List<ScheduledPayment>> =
        holder.requireOpenDatabase().scheduledPaymentDao().observeAll().map { rows ->
            rows.map { it.toDomain() }
        }

    override fun observePaymentsForTemplate(templateId: Long): Flow<List<ScheduledPayment>> =
        holder.requireOpenDatabase().scheduledPaymentDao().observeByTemplate(templateId).map { rows ->
            rows.map { it.toDomain() }
        }

    override suspend fun getPaymentByExpenseId(expenseId: Long): ScheduledPayment? =
        holder.requireOpenDatabase().scheduledPaymentDao().getByExpenseId(expenseId)?.toDomain()

    override suspend fun getTemplateById(id: Long): CommitmentTemplate? =
        holder.requireOpenDatabase().commitmentTemplateDao().getById(id)?.toDomain()

    override suspend fun materializeThrough(month: MonthKey, today: LocalDate) =
        writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            val targetDate = maxOf(month.endDate(), today)
            val targetMonth = MonthKey.fromDate(targetDate)
            db.withTransaction {
                val templates = db.commitmentTemplateDao().getAll().map { it.toDomain() }
                for (template in templates) {
                    if (template.status == TemplateStatus.ACTIVE) {
                        if (template.type == CommitmentType.CREDIT_CARD) {
                            materializeCardCyclesLocked(db, template, targetMonth)
                        } else {
                            materializeTemplateLocked(db, template, targetDate)
                        }
                    }
                }
            }
        }

    override suspend fun createTemplate(
        type: CommitmentType,
        title: String,
        categoryId: Long,
        institution: String?,
        firstTrackedDate: LocalDate,
        firstStatementMonth: MonthKey?,
        cadence: RecurrenceCadence,
        intervalDays: Int?,
        nominalDueDay: Int?,
        nominalStatementDay: Int?,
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
    ): CommitmentWriteResult {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) return CommitmentWriteResult.Error("Title cannot be blank.")
        if (type != CommitmentType.CREDIT_CARD && amountPaise <= 0L) {
            return CommitmentWriteResult.Error("Amount must be greater than ₹0.")
        }
        if (cadence == RecurrenceCadence.CUSTOM_DAYS && (intervalDays == null || intervalDays <= 0)) {
            return CommitmentWriteResult.Error("Enter a positive day interval for Every N days.")
        }
        if (type != CommitmentType.CREDIT_CARD &&
            cadence != RecurrenceCadence.CUSTOM_DAYS &&
            !ScheduleEngine.isValidInitialFirstDue(firstTrackedDate, cadence, nominalDueDay)
        ) {
            return CommitmentWriteResult.Error(
                "First due date must match the clamped nominal due day (${nominalDueDay ?: firstTrackedDate.dayOfMonth}).",
            )
        }
        if (type == CommitmentType.CREDIT_CARD) {
            val sDay = nominalStatementDay ?: firstTrackedDate.dayOfMonth
            val dDay = nominalDueDay ?: sDay
            if (sDay !in 1..31 || dDay !in 1..31) {
                return CommitmentWriteResult.Error("Statement and due days must be between 1 and 31.")
            }
        }
        if (type == CommitmentType.GOLD_LOAN) {
            if (originalPrincipalPaise == null || originalPrincipalPaise <= 0L) {
                return CommitmentWriteResult.Error("Enter a positive original gold loan principal.")
            }
            if (annualRateBps == null || annualRateBps < 0) {
                return CommitmentWriteResult.Error("Enter a valid annual interest rate.")
            }
            if (maturityDate != null && maturityDate < firstTrackedDate) {
                return CommitmentWriteResult.Error("Maturity date cannot be earlier than first due date.")
            }
        }
        if (type == CommitmentType.LOAN_EMI || type == CommitmentType.RD) {
            if (tenureMonths == null || tenureMonths <= 0) {
                return CommitmentWriteResult.Error("Enter a positive tenure in months.")
            }
            if (priorPaidCount !in 0..tenureMonths) {
                return CommitmentWriteResult.Error("Prior paid count must be between 0 and $tenureMonths.")
            }
        }
        if (type == CommitmentType.LOAN_EMI) {
            if (originalPrincipalPaise == null || originalPrincipalPaise <= 0L) {
                return CommitmentWriteResult.Error("Enter a positive original loan principal.")
            }
            if (annualRateBps == null || annualRateBps < 0) {
                return CommitmentWriteResult.Error("Enter a valid annual interest rate.")
            }
        }

        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val category = db.categoryDao().getById(categoryId)
                    ?: return@withTransaction CommitmentWriteResult.Error("Selected category not found.")
                if (category.isArchived) {
                    return@withTransaction CommitmentWriteResult.Error("Archived categories cannot be used for new commitments.")
                }
                val catType = CategoryType.valueOf(category.type)
                val categoryOk = when (type) {
                    CommitmentType.LOAN_EMI, CommitmentType.GOLD_LOAN, CommitmentType.CREDIT_CARD ->
                        catType == CategoryType.COMMITMENT
                    CommitmentType.RD -> catType == CategoryType.SAVINGS
                    CommitmentType.CUSTOM -> catType == CategoryType.COMMITMENT || catType == CategoryType.SAVINGS
                }
                if (!categoryOk) {
                    return@withTransaction CommitmentWriteResult.Error(
                        "Selected category type (${catType.label}) is not valid for ${type.label}.",
                    )
                }

                val now = System.currentTimeMillis()
                val isCompletedOnCreate = (type == CommitmentType.LOAN_EMI || type == CommitmentType.RD) &&
                    tenureMonths != null && priorPaidCount == tenureMonths
                val template = CommitmentTemplate(
                    type = type,
                    title = trimmedTitle,
                    categoryId = categoryId,
                    institution = institution?.trim()?.takeIf { it.isNotEmpty() },
                    firstTrackedDate = firstTrackedDate,
                    firstStatementMonth = if (type == CommitmentType.CREDIT_CARD) (firstStatementMonth ?: MonthKey.fromDate(firstTrackedDate)) else null,
                    scheduleAnchorDate = firstTrackedDate,
                    cadence = if (type == CommitmentType.CREDIT_CARD) RecurrenceCadence.MONTHLY else cadence,
                    intervalDays = if (cadence == RecurrenceCadence.CUSTOM_DAYS) intervalDays else null,
                    nominalDueDay = if (cadence == RecurrenceCadence.CUSTOM_DAYS) null else (nominalDueDay ?: firstTrackedDate.dayOfMonth),
                    nominalStatementDay = if (type == CommitmentType.CREDIT_CARD) (nominalStatementDay ?: firstTrackedDate.dayOfMonth) else null,
                    amountPaise = if (type == CommitmentType.CREDIT_CARD) 0L else amountPaise,
                    originalPrincipalPaise = originalPrincipalPaise,
                    annualRateBps = annualRateBps,
                    tenureMonths = tenureMonths,
                    priorPaidCount = priorPaidCount,
                    openingPrincipalOverridePaise = openingPrincipalOverridePaise,
                    priorPrincipalPaidPaise = priorPrincipalPaidPaise,
                    priorInterestPaidPaise = priorInterestPaidPaise,
                    maturityDate = maturityDate,
                    status = if (isCompletedOnCreate) TemplateStatus.COMPLETED else TemplateStatus.ACTIVE,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                )
                val id = db.commitmentTemplateDao().insert(template.toEntity())
                val persisted = template.copy(id = id)
                if (persisted.status == TemplateStatus.ACTIVE) {
                    if (persisted.type == CommitmentType.CREDIT_CARD) {
                        materializeCardCyclesLocked(db, persisted, MonthKey.fromDate(today))
                    } else {
                        materializeTemplateLocked(db, persisted, maxOf(today, firstTrackedDate))
                    }
                }
                CommitmentWriteResult.Success(id)
            }
        }
    }

    override suspend fun updateMetadata(
        templateId: Long,
        title: String,
        institution: String?,
    ): CommitmentWriteResult {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) return CommitmentWriteResult.Error("Title cannot be blank.")
        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val existing = db.commitmentTemplateDao().getById(templateId)
                    ?: return@withTransaction CommitmentWriteResult.Error("Commitment not found.")
                db.commitmentTemplateDao().update(
                    existing.copy(
                        title = trimmedTitle,
                        institution = institution?.trim()?.takeIf { it.isNotEmpty() },
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
                CommitmentWriteResult.Success(templateId)
            }
        }
    }

    override suspend fun updateTermsWithPreview(
        templateId: Long,
        newAmountPaise: Long,
        newCadence: RecurrenceCadence,
        newNominalDueDay: Int?,
        newIntervalDays: Int?,
        today: LocalDate,
    ): CommitmentWriteResult {
        if (newAmountPaise <= 0L) return CommitmentWriteResult.Error("Amount must be greater than ₹0.")
        if (newCadence == RecurrenceCadence.CUSTOM_DAYS && (newIntervalDays == null || newIntervalDays <= 0)) {
            return CommitmentWriteResult.Error("Enter a positive day interval for Every N days.")
        }
        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val entity = db.commitmentTemplateDao().getById(templateId)
                    ?: return@withTransaction CommitmentWriteResult.Error("Commitment not found.")
                val current = entity.toDomain()
                val existingPayments = db.scheduledPaymentDao().getByTemplate(templateId).map { it.toDomain() }
                val preview = ScheduleEngine.previewTermsEdit(
                    current = current,
                    existing = existingPayments,
                    newAmountPaise = newAmountPaise,
                    newCadence = newCadence,
                    newNominalDueDay = newNominalDueDay,
                    newIntervalDays = newIntervalDays,
                    today = today,
                )
                if (preview.replacedPendingIds.isNotEmpty()) {
                    db.scheduledPaymentDao().deleteByIds(templateId, preview.replacedPendingIds)
                }
                val newAnchor = preview.newAnchorDate ?: current.scheduleAnchorDate
                val updated = current.copy(
                    amountPaise = newAmountPaise,
                    cadence = newCadence,
                    nominalDueDay = if (newCadence == RecurrenceCadence.CUSTOM_DAYS) null else (newNominalDueDay ?: newAnchor.dayOfMonth),
                    intervalDays = if (newCadence == RecurrenceCadence.CUSTOM_DAYS) newIntervalDays else null,
                    scheduleAnchorDate = newAnchor,
                    generationBoundaryDate = newAnchor,
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
                db.commitmentTemplateDao().update(updated.toEntity())
                if (updated.status == TemplateStatus.ACTIVE) {
                    materializeTemplateLocked(db, updated, maxOf(today, newAnchor))
                }
                CommitmentWriteResult.Success(templateId)
            }
        }
    }

    override suspend fun setArchived(
        templateId: Long,
        archived: Boolean,
        today: LocalDate,
    ): CommitmentWriteResult = writeGate.withExclusiveAccess {
        val db = holder.requireOpenDatabase()
        db.withTransaction {
            val entity = db.commitmentTemplateDao().getById(templateId)
                ?: return@withTransaction CommitmentWriteResult.Error("Commitment not found.")
            val current = entity.toDomain()
            val payments = db.scheduledPaymentDao().getByTemplate(templateId)
            val now = System.currentTimeMillis()
            if (archived) {
                // Cancel open pending occurrences while preserving posted history (PRD §4).
                payments.filter { it.status == PaymentStatus.PENDING.name }.forEach { row ->
                    db.scheduledPaymentDao().update(
                        row.copy(status = PaymentStatus.CANCELLED.name, updatedAtEpochMs = now),
                    )
                }
                db.commitmentTemplateDao().update(
                    entity.copy(status = TemplateStatus.ARCHIVED.name, updatedAtEpochMs = now),
                )
            } else {
                val paidCount = payments.count { it.status == PaymentStatus.PAID.name }
                val isCompleted = current.isFinite && current.tenureMonths != null &&
                    (current.priorPaidCount + paidCount) >= current.tenureMonths
                val newStatus = if (isCompleted) TemplateStatus.COMPLETED else TemplateStatus.ACTIVE
                val updated = current.copy(status = newStatus, updatedAtEpochMs = now)
                db.commitmentTemplateDao().update(updated.toEntity())
                if (newStatus == TemplateStatus.ACTIVE) {
                    // Reopen any cancelled rows with no linked expense or materialize missing ones.
                    materializeTemplateLocked(db, updated, today)
                }
            }
            CommitmentWriteResult.Success(templateId)
        }
    }

    override suspend fun deleteUnusedTemplate(templateId: Long): CommitmentWriteResult =
        writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val entity = db.commitmentTemplateDao().getById(templateId)
                    ?: return@withTransaction CommitmentWriteResult.Error("Commitment not found.")
                val payments = db.scheduledPaymentDao().getByTemplate(templateId)
                val hasPosted = payments.any { it.status == PaymentStatus.PAID.name || it.expenseId != null }
                val hasOpening = db.expenseDao().getByOpeningCardTemplateId(templateId) != null
                if (hasPosted || hasOpening) {
                    return@withTransaction CommitmentWriteResult.Error(
                        "Templates with posted payments or opening balances cannot be deleted. Archive instead to keep history.",
                    )
                }
                db.scheduledPaymentDao().deleteByTemplate(templateId)
                db.commitmentTemplateDao().deleteById(templateId)
                CommitmentWriteResult.Success(entity.id)
            }
        }

    override suspend fun overridePendingAmount(
        paymentId: Long,
        newAmountPaise: Long,
    ): CommitmentWriteResult {
        if (newAmountPaise <= 0L) return CommitmentWriteResult.Error("Amount must be greater than ₹0.")
        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val payment = db.scheduledPaymentDao().getById(paymentId)
                    ?: return@withTransaction CommitmentWriteResult.Error("Scheduled due not found.")
                if (payment.status != PaymentStatus.PENDING.name) {
                    return@withTransaction CommitmentWriteResult.Error("Only pending dues can be adjusted.")
                }
                db.scheduledPaymentDao().update(
                    payment.copy(
                        amountPaise = newAmountPaise,
                        isOverridden = true,
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
                CommitmentWriteResult.Success(paymentId)
            }
        }
    }

    override suspend fun markAsPaid(
        paymentId: Long,
        amountPaise: Long,
        paidDate: LocalDate,
        paymentMethod: PaymentMethod,
        principalPaise: Long?,
        interestPaise: Long?,
        isEstimated: Boolean,
        today: LocalDate,
    ): LinkedPaymentWriteResult {
        if (amountPaise <= 0L) return LinkedPaymentWriteResult.Error("Payment amount must be greater than ₹0.")
        if (paidDate > today) return LinkedPaymentWriteResult.Error("Payment date cannot be in the future.")

        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val paymentEntity = db.scheduledPaymentDao().getById(paymentId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Scheduled due not found.")
                if (paymentEntity.status != PaymentStatus.PENDING.name || paymentEntity.expenseId != null) {
                    return@withTransaction LinkedPaymentWriteResult.Error("This due has already been posted or cancelled.")
                }
                val templateEntity = db.commitmentTemplateDao().getById(paymentEntity.templateId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Parent commitment not found.")
                val template = templateEntity.toDomain()

                if (template.type == CommitmentType.LOAN_EMI) {
                    val allPayments = db.scheduledPaymentDao().getByTemplate(template.id).map { it.toDomain() }
                    val opening = EmiCalculator.currentOutstandingPrincipalPaise(template, allPayments, excludePaymentId = paymentId)
                    val p = principalPaise ?: 0L
                    val i = interestPaise ?: amountPaise
                    EmiCalculator.validateManualSplit(amountPaise, p, i, opening)?.let {
                        return@withTransaction LinkedPaymentWriteResult.Error(it)
                    }
                }

                val now = System.currentTimeMillis()
                val title = buildPaymentTitle(template, paymentEntity.installmentNumber)
                val expenseEntity = ExpenseEntity(
                    amountPaise = amountPaise,
                    title = title,
                    categoryId = template.categoryId,
                    kind = EntryKind.STANDARD.name,
                    paymentMethod = paymentMethod.name,
                    dateIso = MonthKey.formatIsoDate(paidDate),
                    monthKey = MonthKey.fromDate(paidDate).value,
                    note = template.institution,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                )
                val expenseId = db.expenseDao().insert(expenseEntity)
                val updatedPayment = paymentEntity.copy(
                    amountPaise = amountPaise,
                    paidDateIso = MonthKey.formatIsoDate(paidDate),
                    principalPaise = principalPaise,
                    interestPaise = interestPaise,
                    isEstimated = isEstimated,
                    status = PaymentStatus.PAID.name,
                    expenseId = expenseId,
                    updatedAtEpochMs = now,
                )
                db.scheduledPaymentDao().update(updatedPayment)

                recomputeTemplateCompletionLocked(db, template, today, now)
                LinkedPaymentWriteResult.Success(
                    payment = updatedPayment.toDomain(),
                    expense = expenseEntity.copy(id = expenseId).toDomain(),
                )
            }
        }
    }

    override suspend fun updateLinkedPayment(
        paymentId: Long,
        amountPaise: Long,
        paidDate: LocalDate,
        paymentMethod: PaymentMethod,
        principalPaise: Long?,
        interestPaise: Long?,
        isEstimated: Boolean,
        today: LocalDate,
    ): LinkedPaymentWriteResult {
        if (amountPaise <= 0L) return LinkedPaymentWriteResult.Error("Payment amount must be greater than ₹0.")
        if (paidDate > today) return LinkedPaymentWriteResult.Error("Payment date cannot be in the future.")

        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val paymentEntity = db.scheduledPaymentDao().getById(paymentId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Payment not found.")
                val expenseId = paymentEntity.expenseId
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Payment is not linked to a ledger entry.")
                val expenseEntity = db.expenseDao().getById(expenseId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Linked ledger entry not found.")
                val templateEntity = db.commitmentTemplateDao().getById(paymentEntity.templateId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Parent commitment not found.")
                val template = templateEntity.toDomain()

                if (template.type == CommitmentType.LOAN_EMI) {
                    val allPayments = db.scheduledPaymentDao().getByTemplate(template.id).map { it.toDomain() }
                    val opening = EmiCalculator.currentOutstandingPrincipalPaise(template, allPayments, excludePaymentId = paymentId)
                    val p = principalPaise ?: 0L
                    val i = interestPaise ?: amountPaise
                    EmiCalculator.validateManualSplit(amountPaise, p, i, opening)?.let {
                        return@withTransaction LinkedPaymentWriteResult.Error(it)
                    }
                }

                val now = System.currentTimeMillis()
                val updatedExpense = expenseEntity.copy(
                    amountPaise = amountPaise,
                    paymentMethod = paymentMethod.name,
                    dateIso = MonthKey.formatIsoDate(paidDate),
                    monthKey = MonthKey.fromDate(paidDate).value,
                    updatedAtEpochMs = now,
                )
                db.expenseDao().update(updatedExpense)

                val updatedPayment = paymentEntity.copy(
                    amountPaise = amountPaise,
                    paidDateIso = MonthKey.formatIsoDate(paidDate),
                    principalPaise = principalPaise,
                    interestPaise = interestPaise,
                    isEstimated = isEstimated,
                    updatedAtEpochMs = now,
                )
                db.scheduledPaymentDao().update(updatedPayment)

                LinkedPaymentWriteResult.Success(updatedPayment.toDomain(), updatedExpense.toDomain())
            }
        }
    }

    override suspend fun deleteLinkedPayment(paymentId: Long): LinkedPaymentWriteResult =
        writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val paymentEntity = db.scheduledPaymentDao().getById(paymentId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Payment not found.")
                val expenseId = paymentEntity.expenseId
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Payment is not linked to a ledger entry.")
                val expenseEntity = db.expenseDao().getById(expenseId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Linked ledger entry not found.")
                val templateEntity = db.commitmentTemplateDao().getById(paymentEntity.templateId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Parent commitment not found.")
                val template = templateEntity.toDomain()

                val undoToken = LinkedPaymentUndoToken(
                    payment = paymentEntity.toDomain(),
                    expense = expenseEntity.toDomain(),
                    previousTemplateStatus = template.status,
                )

                val now = System.currentTimeMillis()
                // Detach & reopen occurrence FIRST, then delete the ledger row in the same transaction.
                db.scheduledPaymentDao().update(
                    paymentEntity.copy(
                        paidDateIso = null,
                        principalPaise = null,
                        interestPaise = null,
                        isEstimated = false,
                        status = PaymentStatus.PENDING.name,
                        expenseId = null,
                        updatedAtEpochMs = now,
                    ),
                )
                db.expenseDao().deleteById(expenseId)

                // On an archived template, reopening a historical due does NOT restart recurrence (PRD §4).
                if (template.status == TemplateStatus.COMPLETED) {
                    db.commitmentTemplateDao().update(
                        templateEntity.copy(status = TemplateStatus.ACTIVE.name, updatedAtEpochMs = now),
                    )
                }

                LinkedPaymentWriteResult.Deleted(
                    undoToken = undoToken,
                    reopenedDueDate = MonthKey.parseIsoDate(paymentEntity.dueDateIso),
                )
            }
        }

    override suspend fun undoDeleteLinkedPayment(token: LinkedPaymentUndoToken): LinkedPaymentWriteResult =
        writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            try {
                db.withTransaction {
                    val templateEntity = db.commitmentTemplateDao().getById(token.payment.templateId)
                        ?: return@withTransaction LinkedPaymentWriteResult.Error(
                            "Undo unavailable: the commitment no longer exists.",
                        )
                    if (db.expenseDao().getById(token.expense.id) != null) {
                        return@withTransaction LinkedPaymentWriteResult.Error(
                            "Undo unavailable: a newer ledger entry conflicts with this restore.",
                        )
                    }
                    if (GoldLoanEngine.isPartPayment(token.payment)) {
                        val tmpl = templateEntity.toDomain()
                        val allPayments = db.scheduledPaymentDao().getByTemplate(tmpl.id).map { it.toDomain() }
                        val newPrincipal = token.payment.principalPaise ?: 0L
                        GoldLoanEngine.validatePrincipalHistoryAfterChange(tmpl, allPayments, token.payment.id, newPrincipal)
                            ?.let { return@withTransaction LinkedPaymentWriteResult.Error("Undo unavailable: $it") }
                        val parentId = token.payment.parentInterestPaymentId
                        if (parentId != null) {
                            val parent = db.scheduledPaymentDao().getById(parentId)
                                ?: return@withTransaction LinkedPaymentWriteResult.Error("Undo unavailable: parent interest due no longer exists.")
                            GoldLoanEngine.validatePartPaymentParent(tmpl, parent.toDomain())
                                ?.let { return@withTransaction LinkedPaymentWriteResult.Error("Undo unavailable: $it") }
                        }
                        db.expenseDao().insertExact(token.expense.toEntity())
                        db.scheduledPaymentDao().insertExact(token.payment.toEntity())
                        recomputeGoldInterestEstimatesLocked(db, tmpl, System.currentTimeMillis())
                        return@withTransaction LinkedPaymentWriteResult.Success(token.payment, token.expense)
                    }
                    val current = db.scheduledPaymentDao().getById(token.payment.id)
                        ?: return@withTransaction LinkedPaymentWriteResult.Error(
                            "Undo unavailable: the scheduled due was replaced by newer changes.",
                        )
                    if (current.status != PaymentStatus.PENDING.name || current.expenseId != null) {
                        return@withTransaction LinkedPaymentWriteResult.Error(
                            "Undo unavailable: this due was already updated or reposted.",
                        )
                    }

                    db.expenseDao().insertExact(token.expense.toEntity())
                    db.scheduledPaymentDao().update(token.payment.toEntity())
                    db.commitmentTemplateDao().update(
                        templateEntity.copy(
                            status = token.previousTemplateStatus.name,
                            updatedAtEpochMs = System.currentTimeMillis(),
                        ),
                    )
                    LinkedPaymentWriteResult.Success(token.payment, token.expense)
                }
            } catch (t: Throwable) {
                LinkedPaymentWriteResult.Error(
                    "Undo unavailable due to conflicting newer data (${t::class.java.simpleName}).",
                )
            }
        }

    private suspend fun materializeCardCyclesLocked(
        db: OutflowDatabase,
        template: CommitmentTemplate,
        throughMonth: MonthKey,
    ) {
        val existing = db.scheduledPaymentDao().getByTemplate(template.id).map { it.toDomain() }
        val cycles = CardCycleEngine.generateMissingCycles(template, existing, throughMonth)
        if (cycles.isEmpty()) return
        val now = System.currentTimeMillis()
        for (cycle in cycles) {
            db.scheduledPaymentDao().insertIgnore(
                ScheduledPaymentEntity(
                    templateId = template.id,
                    occurrenceKey = cycle.occurrenceKey,
                    installmentNumber = null,
                    cardStatementMonth = cycle.statementMonth.value,
                    dueDateIso = MonthKey.formatIsoDate(cycle.dueDate),
                    paidDateIso = null,
                    amountPaise = null, // Unknown until entered manually (PRD §4).
                    principalPaise = null,
                    interestPaise = null,
                    isEstimated = false,
                    isOverridden = false,
                    status = PaymentStatus.PENDING.name,
                    expenseId = null,
                    parentInterestPaymentId = null,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                ),
            )
        }
    }

    override suspend fun updateCardStatement(
        paymentId: Long,
        amountPaise: Long?,
        actualDueDate: LocalDate?,
    ): CommitmentWriteResult = writeGate.withExclusiveAccess {
        if (amountPaise != null && amountPaise < 0L) {
            return@withExclusiveAccess CommitmentWriteResult.Error("Statement amount cannot be negative.")
        }
        val db = holder.requireOpenDatabase()
        db.withTransaction {
            val row = db.scheduledPaymentDao().getById(paymentId)
                ?: return@withTransaction CommitmentWriteResult.Error("Card statement not found.")
            if (row.status != PaymentStatus.PENDING.name) {
                return@withTransaction CommitmentWriteResult.Error("Only unpaid statements can be updated.")
            }
            val tmpl = db.commitmentTemplateDao().getById(row.templateId)?.toDomain()
                ?: return@withTransaction CommitmentWriteResult.Error("Card template not found.")
            if (tmpl.type != CommitmentType.CREDIT_CARD) {
                return@withTransaction CommitmentWriteResult.Error("Not a credit card statement.")
            }
            val stmtMonth = row.cardStatementMonth?.let(MonthKey::parse)
                ?: return@withTransaction CommitmentWriteResult.Error("Statement month missing.")
            val stmtDay = tmpl.nominalStatementDay ?: tmpl.firstTrackedDate.dayOfMonth
            val stmtDate = CardCycleEngine.statementDateFor(stmtMonth, stmtDay)
            val newDueDate = actualDueDate ?: MonthKey.parseIsoDate(row.dueDateIso)
            if (!CardCycleEngine.isValidActualDueDate(newDueDate, stmtDate)) {
                return@withTransaction CommitmentWriteResult.Error(
                    "Actual due date must be on or after the statement date ($stmtDate).",
                )
            }
            db.scheduledPaymentDao().update(
                row.copy(
                    amountPaise = amountPaise,
                    dueDateIso = MonthKey.formatIsoDate(newDueDate),
                    isOverridden = actualDueDate != null,
                    updatedAtEpochMs = System.currentTimeMillis(),
                ),
            )
            CommitmentWriteResult.Success(paymentId)
        }
    }

    override suspend fun settleCardStatement(
        paymentId: Long,
        paidDate: LocalDate,
        paymentMethod: PaymentMethod,
        today: LocalDate,
    ): LinkedPaymentWriteResult {
        if (paidDate > today) return LinkedPaymentWriteResult.Error("Settlement date cannot be in the future.")
        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val row = db.scheduledPaymentDao().getById(paymentId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Statement not found.")
                if (row.status != PaymentStatus.PENDING.name) {
                    return@withTransaction LinkedPaymentWriteResult.Error("Statement is already settled or cancelled.")
                }
                val tmpl = db.commitmentTemplateDao().getById(row.templateId)?.toDomain()
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Card template not found.")
                if (tmpl.type != CommitmentType.CREDIT_CARD) {
                    return@withTransaction LinkedPaymentWriteResult.Error("Not a credit card statement.")
                }
                val amount = row.amountPaise
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Enter the statement amount before settling.")
                val now = System.currentTimeMillis()
                if (amount == 0L) {
                    // Zero statement settles with NO ledger row (PRD §4).
                    val settled = row.copy(
                        paidDateIso = MonthKey.formatIsoDate(paidDate),
                        status = PaymentStatus.PAID.name,
                        expenseId = null,
                        updatedAtEpochMs = now,
                    )
                    db.scheduledPaymentDao().update(settled)
                    return@withTransaction LinkedPaymentWriteResult.Success(
                        payment = settled.toDomain(),
                        expense = io.github.abhijithreji.outflow.domain.model.ExpenseEntry(
                            id = 0L,
                            amountPaise = 1L,
                            title = "${tmpl.title} (₹0 statement)",
                            categoryId = tmpl.categoryId,
                            kind = EntryKind.SETTLEMENT,
                            paymentMethod = paymentMethod,
                            date = paidDate,
                            createdAtEpochMs = now,
                            updatedAtEpochMs = now,
                        ),
                    )
                }
                val expenseEntity = ExpenseEntity(
                    amountPaise = amount,
                    title = "${tmpl.title} statement (${row.cardStatementMonth ?: ""})",
                    categoryId = tmpl.categoryId,
                    kind = EntryKind.SETTLEMENT.name,
                    paymentMethod = paymentMethod.name,
                    dateIso = MonthKey.formatIsoDate(paidDate),
                    monthKey = MonthKey.fromDate(paidDate).value,
                    note = tmpl.institution,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                )
                val expenseId = db.expenseDao().insert(expenseEntity)
                val settled = row.copy(
                    paidDateIso = MonthKey.formatIsoDate(paidDate),
                    status = PaymentStatus.PAID.name,
                    expenseId = expenseId,
                    updatedAtEpochMs = now,
                )
                db.scheduledPaymentDao().update(settled)
                LinkedPaymentWriteResult.Success(settled.toDomain(), expenseEntity.copy(id = expenseId).toDomain())
            }
        }
    }

    override suspend fun getOpeningCardBalance(templateId: Long): io.github.abhijithreji.outflow.domain.model.ExpenseEntry? =
        holder.requireOpenDatabase().expenseDao().getByOpeningCardTemplateId(templateId)?.toDomain()

    override suspend fun upsertOpeningCardBalance(
        templateId: Long,
        amountPaise: Long,
        categoryId: Long,
        date: LocalDate,
    ): CommitmentWriteResult {
        if (amountPaise <= 0L) return CommitmentWriteResult.Error("Opening balance must be greater than ₹0.")
        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val card = db.commitmentTemplateDao().getById(templateId)?.toDomain()
                    ?: return@withTransaction CommitmentWriteResult.Error("Card template not found.")
                if (card.type != CommitmentType.CREDIT_CARD) {
                    return@withTransaction CommitmentWriteResult.Error("Opening balance applies only to credit cards.")
                }
                val cat = db.categoryDao().getById(categoryId)
                    ?: return@withTransaction CommitmentWriteResult.Error("Selected category not found.")
                if (CategoryType.valueOf(cat.type) != CategoryType.EXPENSE) {
                    return@withTransaction CommitmentWriteResult.Error("Choose an Expense category for opening card balance.")
                }
                val now = System.currentTimeMillis()
                val existing = db.expenseDao().getByOpeningCardTemplateId(templateId)
                if (existing != null) {
                    db.expenseDao().update(
                        existing.copy(
                            amountPaise = amountPaise,
                            categoryId = categoryId,
                            dateIso = MonthKey.formatIsoDate(date),
                            monthKey = MonthKey.fromDate(date).value,
                            updatedAtEpochMs = now,
                        ),
                    )
                    CommitmentWriteResult.Success(existing.id)
                } else {
                    val id = db.expenseDao().insert(
                        ExpenseEntity(
                            amountPaise = amountPaise,
                            title = "${card.title} opening balance",
                            categoryId = categoryId,
                            kind = EntryKind.STANDARD.name,
                            paymentMethod = PaymentMethod.CREDIT_CARD.name,
                            dateIso = MonthKey.formatIsoDate(date),
                            monthKey = MonthKey.fromDate(date).value,
                            note = "Older unrecorded card purchases",
                            createdAtEpochMs = now,
                            updatedAtEpochMs = now,
                            openingCardTemplateId = templateId,
                        ),
                    )
                    CommitmentWriteResult.Success(id)
                }
            }
        }
    }

    override suspend fun recordGoldPartPayment(
        templateId: Long,
        totalAmountPaise: Long,
        interestPaise: Long,
        principalPaise: Long,
        parentInterestPaymentId: Long?,
        paidDate: LocalDate,
        paymentMethod: PaymentMethod,
        today: LocalDate,
    ): LinkedPaymentWriteResult {
        if (paidDate > today) return LinkedPaymentWriteResult.Error("Payment date cannot be in the future.")
        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val tmpl = db.commitmentTemplateDao().getById(templateId)?.toDomain()
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Gold loan not found.")
                if (tmpl.type != CommitmentType.GOLD_LOAN) {
                    return@withTransaction LinkedPaymentWriteResult.Error("Not a gold loan.")
                }
                val allPayments = db.scheduledPaymentDao().getByTemplate(templateId).map { it.toDomain() }
                val outstanding = GoldLoanEngine.outstandingPrincipalPaise(tmpl, allPayments)
                var remainingDuePaise: Long? = null
                var parentEntity: ScheduledPaymentEntity? = null

                if (interestPaise > 0L) {
                    val pId = parentInterestPaymentId
                        ?: return@withTransaction LinkedPaymentWriteResult.Error("Select a scheduled interest due for the interest component.")
                    val loaded = db.scheduledPaymentDao().getById(pId)
                        ?: return@withTransaction LinkedPaymentWriteResult.Error("Selected interest due not found.")
                    // Explicit parent-link invariants alongside ON DELETE RESTRICT FK (PRD §8).
                    GoldLoanEngine.validatePartPaymentParent(tmpl, loaded.toDomain())?.let {
                        return@withTransaction LinkedPaymentWriteResult.Error(it)
                    }
                    val dueSummary = GoldLoanEngine.summarizeInterestDues(allPayments)
                        .firstOrNull { it.scheduledDue.id == pId }
                        ?: return@withTransaction LinkedPaymentWriteResult.Error("Selected due is invalid.")
                    remainingDuePaise = dueSummary.remainingInterestPaise
                    parentEntity = loaded
                } else if (parentInterestPaymentId != null) {
                    val loaded = db.scheduledPaymentDao().getById(parentInterestPaymentId)
                        ?: return@withTransaction LinkedPaymentWriteResult.Error("Selected parent due not found.")
                    GoldLoanEngine.validatePartPaymentParent(tmpl, loaded.toDomain())?.let {
                        return@withTransaction LinkedPaymentWriteResult.Error(it)
                    }
                }

                GoldLoanEngine.validatePartPaymentAmounts(
                    totalAmountPaise = totalAmountPaise,
                    interestPaise = interestPaise,
                    principalPaise = principalPaise,
                    outstandingPrincipalPaise = outstanding,
                    selectedDueRemainingPaise = remainingDuePaise,
                )?.let { return@withTransaction LinkedPaymentWriteResult.Error(it) }

                val now = System.currentTimeMillis()
                val title = if (interestPaise > 0L && principalPaise > 0L) {
                    "${tmpl.title} part-payment"
                } else if (principalPaise > 0L) {
                    "${tmpl.title} principal payment"
                } else {
                    "${tmpl.title} interest"
                }
                val expenseEntity = ExpenseEntity(
                    amountPaise = totalAmountPaise,
                    title = title,
                    categoryId = tmpl.categoryId,
                    kind = EntryKind.STANDARD.name,
                    paymentMethod = paymentMethod.name,
                    dateIso = MonthKey.formatIsoDate(paidDate),
                    monthKey = MonthKey.fromDate(paidDate).value,
                    note = tmpl.institution,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                )
                val expenseId = db.expenseDao().insert(expenseEntity)
                val occKey = "part_${now}_${java.util.UUID.randomUUID().toString().take(6)}"
                val childEntity = ScheduledPaymentEntity(
                    templateId = templateId,
                    occurrenceKey = occKey,
                    installmentNumber = null,
                    cardStatementMonth = null,
                    dueDateIso = parentEntity?.dueDateIso ?: MonthKey.formatIsoDate(paidDate),
                    paidDateIso = MonthKey.formatIsoDate(paidDate),
                    amountPaise = totalAmountPaise,
                    principalPaise = principalPaise,
                    interestPaise = interestPaise,
                    isEstimated = false,
                    isOverridden = false,
                    status = PaymentStatus.PAID.name,
                    expenseId = expenseId,
                    parentInterestPaymentId = if (interestPaise > 0L) parentInterestPaymentId else null,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                )
                val childId = db.scheduledPaymentDao().insertExact(childEntity)

                recomputeGoldInterestEstimatesLocked(db, tmpl, now)
                LinkedPaymentWriteResult.Success(childEntity.copy(id = childId).toDomain(), expenseEntity.copy(id = expenseId).toDomain())
            }
        }
    }

    override suspend fun updateGoldPartPayment(
        partPaymentId: Long,
        totalAmountPaise: Long,
        interestPaise: Long,
        principalPaise: Long,
        parentInterestPaymentId: Long?,
        paidDate: LocalDate,
        paymentMethod: PaymentMethod,
        today: LocalDate,
    ): LinkedPaymentWriteResult {
        if (paidDate > today) return LinkedPaymentWriteResult.Error("Payment date cannot be in the future.")
        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val existing = db.scheduledPaymentDao().getById(partPaymentId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Part-payment not found.")
                val expenseId = existing.expenseId
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Part-payment is missing linked ledger row.")
                val expenseEntity = db.expenseDao().getById(expenseId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Linked ledger row not found.")
                val tmpl = db.commitmentTemplateDao().getById(existing.templateId)?.toDomain()
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Gold loan not found.")

                val allPayments = db.scheduledPaymentDao().getByTemplate(tmpl.id).map { it.toDomain() }
                GoldLoanEngine.validatePrincipalHistoryAfterChange(tmpl, allPayments, partPaymentId, principalPaise)
                    ?.let { return@withTransaction LinkedPaymentWriteResult.Error(it) }

                val withoutSelf = allPayments.filter { it.id != partPaymentId }
                val outstandingExSelf = GoldLoanEngine.outstandingPrincipalPaise(tmpl, withoutSelf)
                var remainingDuePaise: Long? = null
                if (interestPaise > 0L) {
                    val pId = parentInterestPaymentId
                        ?: return@withTransaction LinkedPaymentWriteResult.Error("Select a scheduled interest due.")
                    val loaded = db.scheduledPaymentDao().getById(pId)
                        ?: return@withTransaction LinkedPaymentWriteResult.Error("Parent interest due not found.")
                    GoldLoanEngine.validatePartPaymentParent(tmpl, loaded.toDomain())?.let {
                        return@withTransaction LinkedPaymentWriteResult.Error(it)
                    }
                    remainingDuePaise = GoldLoanEngine.summarizeInterestDues(withoutSelf)
                        .firstOrNull { it.scheduledDue.id == pId }?.remainingInterestPaise
                        ?: return@withTransaction LinkedPaymentWriteResult.Error("Selected due is invalid.")
                }

                GoldLoanEngine.validatePartPaymentAmounts(
                    totalAmountPaise = totalAmountPaise,
                    interestPaise = interestPaise,
                    principalPaise = principalPaise,
                    outstandingPrincipalPaise = outstandingExSelf,
                    selectedDueRemainingPaise = remainingDuePaise,
                )?.let { return@withTransaction LinkedPaymentWriteResult.Error(it) }

                val now = System.currentTimeMillis()
                val updatedExp = expenseEntity.copy(
                    amountPaise = totalAmountPaise,
                    paymentMethod = paymentMethod.name,
                    dateIso = MonthKey.formatIsoDate(paidDate),
                    monthKey = MonthKey.fromDate(paidDate).value,
                    updatedAtEpochMs = now,
                )
                db.expenseDao().update(updatedExp)
                val updatedChild = existing.copy(
                    paidDateIso = MonthKey.formatIsoDate(paidDate),
                    amountPaise = totalAmountPaise,
                    principalPaise = principalPaise,
                    interestPaise = interestPaise,
                    parentInterestPaymentId = if (interestPaise > 0L) parentInterestPaymentId else null,
                    updatedAtEpochMs = now,
                )
                db.scheduledPaymentDao().update(updatedChild)
                recomputeGoldInterestEstimatesLocked(db, tmpl, now)
                LinkedPaymentWriteResult.Success(updatedChild.toDomain(), updatedExp.toDomain())
            }
        }
    }

    override suspend fun deleteGoldPartPayment(partPaymentId: Long): LinkedPaymentWriteResult =
        writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val existing = db.scheduledPaymentDao().getById(partPaymentId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Part-payment not found.")
                val expenseId = existing.expenseId
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Missing linked ledger entry.")
                val expenseEntity = db.expenseDao().getById(expenseId)
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Linked ledger entry not found.")
                val tmpl = db.commitmentTemplateDao().getById(existing.templateId)?.toDomain()
                    ?: return@withTransaction LinkedPaymentWriteResult.Error("Gold loan not found.")

                val undoToken = LinkedPaymentUndoToken(
                    payment = existing.toDomain(),
                    expense = expenseEntity.toDomain(),
                    previousTemplateStatus = tmpl.status,
                )
                db.scheduledPaymentDao().deleteById(partPaymentId)
                db.expenseDao().deleteById(expenseId)
                recomputeGoldInterestEstimatesLocked(db, tmpl, System.currentTimeMillis())
                LinkedPaymentWriteResult.Deleted(undoToken, MonthKey.parseIsoDate(existing.dueDateIso))
            }
        }

    override suspend fun correctGoldScheduledInterest(
        paymentId: Long,
        newAmountPaise: Long,
    ): CommitmentWriteResult {
        if (newAmountPaise <= 0L) return CommitmentWriteResult.Error("Interest amount must be greater than ₹0.")
        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val row = db.scheduledPaymentDao().getById(paymentId)
                    ?: return@withTransaction CommitmentWriteResult.Error("Interest due not found.")
                val allPayments = db.scheduledPaymentDao().getByTemplate(row.templateId).map { it.toDomain() }
                val paidSoFar = allPayments
                    .filter { it.parentInterestPaymentId == paymentId && it.status == PaymentStatus.PAID }
                    .sumOf { it.interestPaise ?: 0L }
                if (newAmountPaise < paidSoFar) {
                    return@withTransaction CommitmentWriteResult.Error(
                        "Cannot reduce interest below the already-paid amount (${io.github.abhijithreji.outflow.core.money.Money.formatInr(paidSoFar)}).",
                    )
                }
                db.scheduledPaymentDao().update(
                    row.copy(
                        amountPaise = newAmountPaise,
                        isEstimated = false,
                        isOverridden = true,
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
                CommitmentWriteResult.Success(paymentId)
            }
        }
    }

    override suspend fun renewGoldMaturity(
        templateId: Long,
        newMaturityDate: LocalDate,
        renewedFirstDueDate: LocalDate,
        today: LocalDate,
    ): CommitmentWriteResult = writeGate.withExclusiveAccess {
        val db = holder.requireOpenDatabase()
        db.withTransaction {
            val entity = db.commitmentTemplateDao().getById(templateId)
                ?: return@withTransaction CommitmentWriteResult.Error("Gold loan not found.")
            val tmpl = entity.toDomain()
            val existing = db.scheduledPaymentDao().getByTemplate(templateId).map { it.toDomain() }
            GoldLoanEngine.validateRenewal(tmpl, existing, newMaturityDate, renewedFirstDueDate)
                ?.let { return@withTransaction CommitmentWriteResult.Error(it) }

            val oldMaturity = tmpl.maturityDate!!
            // 1. Materialize any remaining old-schedule dues strictly through the old maturity date.
            materializeTemplateLocked(db, tmpl, oldMaturity)
            // 2. Extend existing template in place, preserving principal, open dues & history.
            val updated = tmpl.copy(
                scheduleAnchorDate = renewedFirstDueDate,
                generationBoundaryDate = renewedFirstDueDate,
                maturityDate = newMaturityDate,
                renewalCount = tmpl.renewalCount + 1,
                updatedAtEpochMs = System.currentTimeMillis(),
            )
            db.commitmentTemplateDao().update(updated.toEntity())
            // 3. Materialize renewed schedule starting at the renewed anchor.
            materializeTemplateLocked(db, updated, maxOf(today, renewedFirstDueDate))
            CommitmentWriteResult.Success(templateId)
        }
    }

    private suspend fun recomputeGoldInterestEstimatesLocked(
        db: OutflowDatabase,
        template: CommitmentTemplate,
        nowEpochMs: Long,
    ) {
        if (template.type != CommitmentType.GOLD_LOAN) return
        val all = db.scheduledPaymentDao().getByTemplate(template.id).map { it.toDomain() }
        val paidByParent = all
            .filter { it.parentInterestPaymentId != null && it.status == PaymentStatus.PAID }
            .groupBy { it.parentInterestPaymentId!! }

        for (due in all.filter { GoldLoanEngine.isScheduledInterestDue(it) && it.status == PaymentStatus.PENDING }) {
            val hasParts = paidByParent[due.id].orEmpty().isNotEmpty()
            // Freeze estimate once paid against or manually overridden (PRD §4).
            if (due.isOverridden || hasParts) continue
            val outstandingOnDue = GoldLoanEngine.outstandingPrincipalPaise(template, all, upToDateInclusive = due.dueDate)
            val scaled = GoldLoanEngine.estimateScaledInterestPaise(template, outstandingOnDue)
            val changed = due.amountPaise != scaled || !due.isEstimated
            if (changed && scaled > 0L) {
                db.scheduledPaymentDao().update(
                    due.copy(
                        amountPaise = scaled,
                        isEstimated = true,
                        updatedAtEpochMs = nowEpochMs,
                    ).toEntity(),
                )
            }
        }
    }

    private suspend fun materializeTemplateLocked(
        db: OutflowDatabase,
        template: CommitmentTemplate,
        throughDate: LocalDate,
    ) {
        val existing = db.scheduledPaymentDao().getByTemplate(template.id).map { it.toDomain() }
        if (template.type == CommitmentType.GOLD_LOAN &&
            GoldLoanEngine.outstandingPrincipalPaise(template, existing) <= 0L
        ) {
            return // Zero principal stops future automatic interest generation (PRD §4).
        }
        val generated = ScheduleEngine.generateOccurrences(
            template = template,
            existing = existing,
            throughDate = throughDate,
            includeNextUpcoming = true,
        )
        if (generated.isEmpty()) return
        val now = System.currentTimeMillis()
        for (occ in generated) {
            val isGold = template.type == CommitmentType.GOLD_LOAN
            val outstandingOnDue = if (isGold) {
                GoldLoanEngine.outstandingPrincipalPaise(template, existing, upToDateInclusive = occ.dueDate)
            } else 0L
            val occAmount = if (isGold) {
                GoldLoanEngine.estimateScaledInterestPaise(template, outstandingOnDue)
            } else occ.amountPaise
            val isEstimatedGold = isGold && template.originalPrincipalPaise != null && outstandingOnDue != template.originalPrincipalPaise

            db.scheduledPaymentDao().insertIgnore(
                ScheduledPaymentEntity(
                    templateId = template.id,
                    occurrenceKey = occ.occurrenceKey,
                    installmentNumber = occ.installmentNumber,
                    cardStatementMonth = null,
                    dueDateIso = MonthKey.formatIsoDate(occ.dueDate),
                    paidDateIso = null,
                    amountPaise = occAmount,
                    principalPaise = null,
                    interestPaise = null,
                    isEstimated = isEstimatedGold,
                    isOverridden = false,
                    status = PaymentStatus.PENDING.name,
                    expenseId = null,
                    parentInterestPaymentId = null,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                ),
            )
        }
    }

    private suspend fun recomputeTemplateCompletionLocked(
        db: OutflowDatabase,
        template: CommitmentTemplate,
        today: LocalDate,
        nowEpochMs: Long,
    ) {
        if (!template.isFinite || template.tenureMonths == null) return
        val paidCount = db.scheduledPaymentDao().countPaidByTemplate(template.id)
        if (template.priorPaidCount + paidCount >= template.tenureMonths) {
            db.commitmentTemplateDao().update(
                template.copy(status = TemplateStatus.COMPLETED, updatedAtEpochMs = nowEpochMs).toEntity(),
            )
        } else if (template.status == TemplateStatus.ACTIVE) {
            materializeTemplateLocked(db, template, today)
        }
    }

    private fun buildPaymentTitle(template: CommitmentTemplate, installmentNumber: Int?): String =
        if (installmentNumber != null && template.tenureMonths != null) {
            "${template.title} (#$installmentNumber/${template.tenureMonths})"
        } else {
            template.title
        }
}
