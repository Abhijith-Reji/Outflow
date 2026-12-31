package io.github.abhijithreji.outflow.data.backup

import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

object BackupConstants {
    const val PLAIN_FORMAT_ID = "outflow-backup-json"
    const val ENCRYPTED_MAGIC = "OUTFLOW_ETBACKUP"
    const val CURRENT_FORMAT_VERSION = 1
    const val CURRENT_ENVELOPE_VERSION = 1
    const val MIN_DATA_SCHEMA_VERSION = 1
    const val CURRENT_DATA_SCHEMA_VERSION = 2

    const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val KDF_ITERATIONS_V1 = 600_000
    const val SALT_BYTES = 16
    const val NONCE_BYTES = 12
    const val GCM_TAG_BITS = 128
    const val GCM_TAG_BYTES = 16
    const val DERIVED_KEY_BITS = 256
    const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"

    // Shared limits across export and restore (PRD §6).
    const val MAX_BACKUP_BYTES = 20 * 1024 * 1024
    const val MAX_SALARIES = 2_400
    const val MAX_CATEGORIES = 1_000
    const val MAX_TEMPLATES = 1_000
    const val MAX_EXPENSES = 200_000
    const val MAX_PAYMENTS = 200_000
}

enum class BackupFormat(val label: String) {
    ENCRYPTED_ETBACKUP("Encrypted (.etbackup)"),
    PLAIN_JSON("Plain JSON (.json)"),
    SAFETY_SNAPSHOT("Safety Snapshot"),
}

enum class BackupErrorCode {
    PAYLOAD_TOO_LARGE,
    INVALID_FORMAT,
    UNSUPPORTED_VERSION,
    INVALID_KDF_HEADER,
    EMPTY_PASSPHRASE,
    WRONG_PASSPHRASE_OR_CORRUPT,
    INVALID_DATA,
    INVALID_LINK,
}

data class BackupPreview(
    val format: BackupFormat,
    val appVersion: String,
    val dataSchemaVersion: Int,
    val exportedAtUtc: String,
    val salaryCount: Int,
    val categoryCount: Int,
    val expenseCount: Int,
    val templateCount: Int = 0,
    val paymentCount: Int = 0,
)

data class ValidatedBackup(
    val preview: BackupPreview,
    val salaries: List<MonthlySalary>,
    val categories: List<Category>,
    val templates: List<CommitmentTemplate> = emptyList(),
    val expenses: List<ExpenseEntry>,
    val payments: List<ScheduledPayment> = emptyList(),
    val portableSettings: PortableSettings,
)

sealed interface BackupDecodeResult {
    data class Success(val backup: ValidatedBackup) : BackupDecodeResult
    data class Failure(val code: BackupErrorCode, val message: String) : BackupDecodeResult
}

/**
 * Portable versioned envelope for `.etbackup` files (PRD §6).
 * Serialized field names stay stable across releases and independent of Room entities.
 */
@Serializable
data class EncryptedBackupEnvelopeDto(
    @SerialName("magic") val magic: String,
    @SerialName("envelope_version") val envelopeVersion: Int,
    @SerialName("kdf") val kdf: String,
    @SerialName("iterations") val iterations: Int,
    @SerialName("salt_b64") val saltB64: String,
    @SerialName("nonce_b64") val nonceB64: String,
    @SerialName("cipher") val cipher: String,
    @SerialName("tag_bits") val tagBits: Int,
    @SerialName("ciphertext_b64") val ciphertextB64: String,
)

@Serializable
data class BackupPayloadDto(
    @SerialName("format") val format: String,
    @SerialName("format_version") val formatVersion: Int,
    @SerialName("data_schema_version") val dataSchemaVersion: Int,
    @SerialName("app_version") val appVersion: String,
    @SerialName("exported_at_utc") val exportedAtUtc: String,
    @SerialName("records") val records: BackupRecordsDto,
)

@Serializable
data class BackupRecordsDto(
    @SerialName("monthly_salaries") val monthlySalaries: List<BackupMonthlySalaryDto>,
    @SerialName("categories") val categories: List<BackupCategoryDto>,
    @SerialName("templates") val templates: List<BackupTemplateDto> = emptyList(),
    @SerialName("expenses") val expenses: List<BackupExpenseDto>,
    @SerialName("payments") val payments: List<BackupPaymentDto> = emptyList(),
    @SerialName("portable_settings") val portableSettings: BackupPortableSettingsDto,
)

@Serializable
data class BackupTemplateDto(
    @SerialName("id") val id: Long,
    @SerialName("type") val type: String,
    @SerialName("title") val title: String,
    @SerialName("category_id") val categoryId: Long,
    @SerialName("institution") val institution: String? = null,
    @SerialName("first_tracked_date_iso") val firstTrackedDateIso: String,
    @SerialName("first_statement_month") val firstStatementMonth: String? = null,
    @SerialName("schedule_anchor_date_iso") val scheduleAnchorDateIso: String,
    @SerialName("generation_boundary_date_iso") val generationBoundaryDateIso: String? = null,
    @SerialName("cadence") val cadence: String,
    @SerialName("interval_days") val intervalDays: Int? = null,
    @SerialName("nominal_due_day") val nominalDueDay: Int? = null,
    @SerialName("nominal_statement_day") val nominalStatementDay: Int? = null,
    @SerialName("amount_paise") val amountPaise: Long,
    @SerialName("original_principal_paise") val originalPrincipalPaise: Long? = null,
    @SerialName("annual_rate_bps") val annualRateBps: Int? = null,
    @SerialName("tenure_months") val tenureMonths: Int? = null,
    @SerialName("prior_paid_count") val priorPaidCount: Int,
    @SerialName("opening_principal_override_paise") val openingPrincipalOverridePaise: Long? = null,
    @SerialName("prior_principal_paid_paise") val priorPrincipalPaidPaise: Long? = null,
    @SerialName("prior_interest_paid_paise") val priorInterestPaidPaise: Long? = null,
    @SerialName("maturity_date_iso") val maturityDateIso: String? = null,
    @SerialName("renewal_count") val renewalCount: Int = 0,
    @SerialName("status") val status: String,
    @SerialName("created_at_epoch_ms") val createdAtEpochMs: Long,
    @SerialName("updated_at_epoch_ms") val updatedAtEpochMs: Long,
)

@Serializable
data class BackupPaymentDto(
    @SerialName("id") val id: Long,
    @SerialName("template_id") val templateId: Long,
    @SerialName("occurrence_key") val occurrenceKey: String,
    @SerialName("installment_number") val installmentNumber: Int? = null,
    @SerialName("card_statement_month") val cardStatementMonth: String? = null,
    @SerialName("due_date_iso") val dueDateIso: String,
    @SerialName("paid_date_iso") val paidDateIso: String? = null,
    @SerialName("amount_paise") val amountPaise: Long? = null,
    @SerialName("principal_paise") val principalPaise: Long? = null,
    @SerialName("interest_paise") val interestPaise: Long? = null,
    @SerialName("is_estimated") val isEstimated: Boolean = false,
    @SerialName("is_overridden") val isOverridden: Boolean = false,
    @SerialName("status") val status: String,
    @SerialName("expense_id") val expenseId: Long? = null,
    @SerialName("parent_interest_payment_id") val parentInterestPaymentId: Long? = null,
    @SerialName("created_at_epoch_ms") val createdAtEpochMs: Long,
    @SerialName("updated_at_epoch_ms") val updatedAtEpochMs: Long,
)

@Serializable
data class BackupMonthlySalaryDto(
    @SerialName("month_key") val monthKey: String,
    @SerialName("amount_paise") val amountPaise: Long,
    @SerialName("updated_at_epoch_ms") val updatedAtEpochMs: Long,
)

@Serializable
data class BackupCategoryDto(
    @SerialName("id") val id: Long,
    @SerialName("name") val name: String,
    @SerialName("type") val type: String,
    @SerialName("malayalam_label") val malayalamLabel: String? = null,
    @SerialName("icon_key") val iconKey: String,
    @SerialName("color_hex") val colorHex: Long,
    @SerialName("cap_paise") val capPaise: Long? = null,
    @SerialName("sort_order") val sortOrder: Int,
    @SerialName("is_archived") val isArchived: Boolean,
)

@Serializable
data class BackupExpenseDto(
    @SerialName("id") val id: Long,
    @SerialName("amount_paise") val amountPaise: Long,
    @SerialName("title") val title: String,
    @SerialName("category_id") val categoryId: Long,
    @SerialName("kind") val kind: String,
    @SerialName("payment_method") val paymentMethod: String,
    @SerialName("date_iso") val dateIso: String,
    @SerialName("month_key") val monthKey: String,
    @SerialName("note") val note: String? = null,
    @SerialName("created_at_epoch_ms") val createdAtEpochMs: Long,
    @SerialName("updated_at_epoch_ms") val updatedAtEpochMs: Long,
    @SerialName("opening_card_template_id") val openingCardTemplateId: Long? = null,
)

@Serializable
data class BackupPortableSettingsDto(
    @SerialName("theme_mode") val themeMode: String,
    @SerialName("font_scale") val fontScale: String,
    @SerialName("show_malayalam_labels") val showMalayalamLabels: Boolean,
    @SerialName("reminders_enabled") val remindersEnabled: Boolean,
    @SerialName("reminder_lead_days") val reminderLeadDays: Int,
    @SerialName("auto_lock_timeout_key") val autoLockTimeoutKey: String,
    @SerialName("screenshot_blocking_enabled") val screenshotBlockingEnabled: Boolean,
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean,
)
