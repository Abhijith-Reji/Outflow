package io.github.abhijithreji.outflow.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "monthly_salaries")
data class MonthlySalaryEntity(
    @PrimaryKey
    @ColumnInfo(name = "month_key")
    val monthKey: String,
    @ColumnInfo(name = "amount_paise")
    val amountPaise: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["type", "is_archived", "sort_order"]),
    ],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "type")
    val type: String,
    @ColumnInfo(name = "malayalam_label")
    val malayalamLabel: String?,
    @ColumnInfo(name = "icon_key")
    val iconKey: String,
    @ColumnInfo(name = "color_hex")
    val colorHex: Long,
    @ColumnInfo(name = "cap_paise")
    val capPaise: Long?,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,
    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean,
)

@Entity(
    tableName = "expenses",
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
        Index(value = ["month_key"]),
        Index(value = ["date_iso"]),
        Index(value = ["opening_card_template_id"], unique = true),
    ],
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "amount_paise")
    val amountPaise: Long,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "category_id")
    val categoryId: Long,
    @ColumnInfo(name = "kind")
    val kind: String,
    @ColumnInfo(name = "payment_method")
    val paymentMethod: String,
    @ColumnInfo(name = "date_iso")
    val dateIso: String,
    @ColumnInfo(name = "month_key")
    val monthKey: String,
    @ColumnInfo(name = "note")
    val note: String?,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long,
    @ColumnInfo(name = "opening_card_template_id")
    val openingCardTemplateId: Long? = null,
)

@Entity(tableName = "portable_settings")
data class PortableSettingsEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "theme_mode")
    val themeMode: String,
    @ColumnInfo(name = "font_scale")
    val fontScale: String,
    @ColumnInfo(name = "show_malayalam_labels")
    val showMalayalamLabels: Boolean,
    @ColumnInfo(name = "reminders_enabled")
    val remindersEnabled: Boolean,
    @ColumnInfo(name = "reminder_lead_days")
    val reminderLeadDays: Int,
    @ColumnInfo(name = "auto_lock_timeout_key")
    val autoLockTimeoutKey: String,
    @ColumnInfo(name = "screenshot_blocking_enabled")
    val screenshotBlockingEnabled: Boolean,
    @ColumnInfo(name = "onboarding_completed")
    val onboardingCompleted: Boolean,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
