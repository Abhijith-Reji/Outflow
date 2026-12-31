package io.github.abhijithreji.outflow.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "templates",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["category_id"]),
        Index(value = ["status", "type"]),
    ],
)
data class CommitmentTemplateEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "type")
    val type: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "category_id")
    val categoryId: Long,
    @ColumnInfo(name = "institution")
    val institution: String?,
    @ColumnInfo(name = "first_tracked_date_iso")
    val firstTrackedDateIso: String,
    @ColumnInfo(name = "first_statement_month")
    val firstStatementMonth: String?,
    @ColumnInfo(name = "schedule_anchor_date_iso")
    val scheduleAnchorDateIso: String,
    @ColumnInfo(name = "generation_boundary_date_iso")
    val generationBoundaryDateIso: String?,
    @ColumnInfo(name = "cadence")
    val cadence: String,
    @ColumnInfo(name = "interval_days")
    val intervalDays: Int?,
    @ColumnInfo(name = "nominal_due_day")
    val nominalDueDay: Int?,
    @ColumnInfo(name = "nominal_statement_day")
    val nominalStatementDay: Int?,
    @ColumnInfo(name = "amount_paise")
    val amountPaise: Long,
    @ColumnInfo(name = "original_principal_paise")
    val originalPrincipalPaise: Long?,
    @ColumnInfo(name = "annual_rate_bps")
    val annualRateBps: Int?,
    @ColumnInfo(name = "tenure_months")
    val tenureMonths: Int?,
    @ColumnInfo(name = "prior_paid_count")
    val priorPaidCount: Int,
    @ColumnInfo(name = "opening_principal_override_paise")
    val openingPrincipalOverridePaise: Long?,
    @ColumnInfo(name = "prior_principal_paid_paise")
    val priorPrincipalPaidPaise: Long?,
    @ColumnInfo(name = "prior_interest_paid_paise")
    val priorInterestPaidPaise: Long?,
    @ColumnInfo(name = "maturity_date_iso")
    val maturityDateIso: String?,
    @ColumnInfo(name = "renewal_count")
    val renewalCount: Int,
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = CommitmentTemplateEntity::class,
            parentColumns = ["id"],
            childColumns = ["template_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = ExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["expense_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        // Single-column ON DELETE RESTRICT FK for gold part-payment parent interest due.
        // Same-template, GOLD_LOAN, and scheduled-interest-due invariants are enforced in
        // both repository write transactions and backup-import validation (PRD §8).
        ForeignKey(
            entity = ScheduledPaymentEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_interest_payment_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["template_id", "occurrence_key"], unique = true),
        Index(value = ["template_id", "due_date_iso"]),
        Index(value = ["status", "due_date_iso"]),
        Index(value = ["expense_id"], unique = true),
        Index(value = ["parent_interest_payment_id"]),
    ],
)
data class ScheduledPaymentEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "template_id")
    val templateId: Long,
    @ColumnInfo(name = "occurrence_key")
    val occurrenceKey: String,
    @ColumnInfo(name = "installment_number")
    val installmentNumber: Int?,
    @ColumnInfo(name = "card_statement_month")
    val cardStatementMonth: String?,
    @ColumnInfo(name = "due_date_iso")
    val dueDateIso: String,
    @ColumnInfo(name = "paid_date_iso")
    val paidDateIso: String?,
    @ColumnInfo(name = "amount_paise")
    val amountPaise: Long?,
    @ColumnInfo(name = "principal_paise")
    val principalPaise: Long?,
    @ColumnInfo(name = "interest_paise")
    val interestPaise: Long?,
    @ColumnInfo(name = "is_estimated")
    val isEstimated: Boolean,
    @ColumnInfo(name = "is_overridden")
    val isOverridden: Boolean,
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "expense_id")
    val expenseId: Long?,
    @ColumnInfo(name = "parent_interest_payment_id")
    val parentInterestPaymentId: Long?,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long,
)
