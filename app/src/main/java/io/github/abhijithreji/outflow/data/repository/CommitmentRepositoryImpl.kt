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
import io.github.abhijithreji.outflow.domain.schedule.EmiCalculator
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
            db.withTransaction {
                val templates = db.commitmentTemplateDao().getAll().map { it.toDomain() }
                for (template in templates) {
                    if (template.status == TemplateStatus.ACTIVE && template.type != CommitmentType.CREDIT_CARD) {
                        materializeTemplateLocked(db, template, targetDate)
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
    ): CommitmentWriteResult {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) return CommitmentWriteResult.Error("Title cannot be blank.")
        if (amountPaise <= 0L) return CommitmentWriteResult.Error("Amount must be greater than ₹0.")
        if (cadence == RecurrenceCadence.CUSTOM_DAYS && (intervalDays == null || intervalDays <= 0)) {
            return CommitmentWriteResult.Error("Enter a positive day interval for Every N days.")
        }
        if (cadence != RecurrenceCadence.CUSTOM_DAYS &&
            !ScheduleEngine.isValidInitialFirstDue(firstTrackedDate, cadence, nominalDueDay)
        ) {
            return CommitmentWriteResult.Error(
                "First due date must match the clamped nominal due day (${nominalDueDay ?: firstTrackedDate.dayOfMonth}).",
            )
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
                    scheduleAnchorDate = firstTrackedDate,
                    cadence = cadence,
                    intervalDays = if (cadence == RecurrenceCadence.CUSTOM_DAYS) intervalDays else null,
                    nominalDueDay = if (cadence == RecurrenceCadence.CUSTOM_DAYS) null else (nominalDueDay ?: firstTrackedDate.dayOfMonth),
                    amountPaise = amountPaise,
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
                    materializeTemplateLocked(db, persisted, maxOf(today, firstTrackedDate))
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
                if (hasPosted) {
                    return@withTransaction CommitmentWriteResult.Error(
                        "Templates with posted payments cannot be deleted. Archive instead to keep history.",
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
                    val current = db.scheduledPaymentDao().getById(token.payment.id)
                        ?: return@withTransaction LinkedPaymentWriteResult.Error(
                            "Undo unavailable: the scheduled due was replaced by newer changes.",
                        )
                    if (current.status != PaymentStatus.PENDING.name || current.expenseId != null) {
                        return@withTransaction LinkedPaymentWriteResult.Error(
                            "Undo unavailable: this due was already updated or reposted.",
                        )
                    }
                    if (db.expenseDao().getById(token.expense.id) != null) {
                        return@withTransaction LinkedPaymentWriteResult.Error(
                            "Undo unavailable: a newer ledger entry conflicts with this restore.",
                        )
                    }
                    val templateEntity = db.commitmentTemplateDao().getById(token.payment.templateId)
                        ?: return@withTransaction LinkedPaymentWriteResult.Error(
                            "Undo unavailable: the commitment no longer exists.",
                        )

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

    private suspend fun materializeTemplateLocked(
        db: OutflowDatabase,
        template: CommitmentTemplate,
        throughDate: LocalDate,
    ) {
        val existing = db.scheduledPaymentDao().getByTemplate(template.id).map { it.toDomain() }
        val generated = ScheduleEngine.generateOccurrences(
            template = template,
            existing = existing,
            throughDate = throughDate,
            includeNextUpcoming = true,
        )
        if (generated.isEmpty()) return
        val now = System.currentTimeMillis()
        for (occ in generated) {
            db.scheduledPaymentDao().insertIgnore(
                ScheduledPaymentEntity(
                    templateId = template.id,
                    occurrenceKey = occ.occurrenceKey,
                    installmentNumber = occ.installmentNumber,
                    cardStatementMonth = null,
                    dueDateIso = MonthKey.formatIsoDate(occ.dueDate),
                    paidDateIso = null,
                    amountPaise = occ.amountPaise,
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
