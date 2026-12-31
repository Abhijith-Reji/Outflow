package io.github.abhijithreji.outflow.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.model.StarterCategories

@Database(
    entities = [
        MonthlySalaryEntity::class,
        CategoryEntity::class,
        ExpenseEntity::class,
        PortableSettingsEntity::class,
        CommitmentTemplateEntity::class,
        ScheduledPaymentEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class OutflowDatabase : RoomDatabase() {
    abstract fun monthlySalaryDao(): MonthlySalaryDao
    abstract fun categoryDao(): CategoryDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun portableSettingsDao(): PortableSettingsDao
    abstract fun commitmentTemplateDao(): CommitmentTemplateDao
    abstract fun scheduledPaymentDao(): ScheduledPaymentDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `templates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category_id` INTEGER NOT NULL,
                        `institution` TEXT,
                        `first_tracked_date_iso` TEXT NOT NULL,
                        `first_statement_month` TEXT,
                        `schedule_anchor_date_iso` TEXT NOT NULL,
                        `generation_boundary_date_iso` TEXT,
                        `cadence` TEXT NOT NULL,
                        `interval_days` INTEGER,
                        `nominal_due_day` INTEGER,
                        `nominal_statement_day` INTEGER,
                        `amount_paise` INTEGER NOT NULL,
                        `original_principal_paise` INTEGER,
                        `annual_rate_bps` INTEGER,
                        `tenure_months` INTEGER,
                        `prior_paid_count` INTEGER NOT NULL,
                        `opening_principal_override_paise` INTEGER,
                        `prior_principal_paid_paise` INTEGER,
                        `prior_interest_paid_paise` INTEGER,
                        `maturity_date_iso` TEXT,
                        `renewal_count` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        FOREIGN KEY(`category_id`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_templates_category_id` ON `templates` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_templates_status_type` ON `templates` (`status`, `type`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `payments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `template_id` INTEGER NOT NULL,
                        `occurrence_key` TEXT NOT NULL,
                        `installment_number` INTEGER,
                        `card_statement_month` TEXT,
                        `due_date_iso` TEXT NOT NULL,
                        `paid_date_iso` TEXT,
                        `amount_paise` INTEGER,
                        `principal_paise` INTEGER,
                        `interest_paise` INTEGER,
                        `is_estimated` INTEGER NOT NULL,
                        `is_overridden` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `expense_id` INTEGER,
                        `parent_interest_payment_id` INTEGER,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        FOREIGN KEY(`template_id`) REFERENCES `templates`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`expense_id`) REFERENCES `expenses`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`parent_interest_payment_id`) REFERENCES `payments`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payments_template_id_occurrence_key` ON `payments` (`template_id`, `occurrence_key`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_template_id_due_date_iso` ON `payments` (`template_id`, `due_date_iso`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_status_due_date_iso` ON `payments` (`status`, `due_date_iso`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payments_expense_id` ON `payments` (`expense_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_parent_interest_payment_id` ON `payments` (`parent_interest_payment_id`)")
            }
        }

        fun callback(): Callback = object : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                db.execSQL("PRAGMA foreign_keys = ON;")
            }

            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                db.execSQL("PRAGMA foreign_keys = ON;")
                db.beginTransaction()
                try {
                    val sortCounters = mutableMapOf<String, Int>()
                    StarterCategories.all.forEach { seed ->
                        val nextOrder = sortCounters.getOrDefault(seed.type.name, 0)
                        sortCounters[seed.type.name] = nextOrder + 1
                        val values = ContentValues().apply {
                            put("name", seed.name)
                            put("type", seed.type.name)
                            put("malayalam_label", seed.malayalamLabel)
                            put("icon_key", seed.iconKey)
                            put("color_hex", seed.colorHex)
                            putNull("cap_paise")
                            put("sort_order", nextOrder)
                            put("is_archived", 0)
                        }
                        db.insert("categories", SQLiteDatabase.CONFLICT_ABORT, values)
                    }

                    val defaults = PortableSettings()
                    val settingsValues = ContentValues().apply {
                        put("id", PortableSettingsEntity.SINGLETON_ID)
                        put("theme_mode", defaults.themeMode.name)
                        put("font_scale", defaults.fontScale.name)
                        put("show_malayalam_labels", if (defaults.showMalayalamLabels) 1 else 0)
                        put("reminders_enabled", if (defaults.remindersEnabled) 1 else 0)
                        put("reminder_lead_days", defaults.reminderLeadDays)
                        put("auto_lock_timeout_key", defaults.autoLockTimeoutKey)
                        put("screenshot_blocking_enabled", if (defaults.screenshotBlockingEnabled) 1 else 0)
                        put("onboarding_completed", if (defaults.onboardingCompleted) 1 else 0)
                    }
                    db.insert("portable_settings", SQLiteDatabase.CONFLICT_REPLACE, settingsValues)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }
    }
}
