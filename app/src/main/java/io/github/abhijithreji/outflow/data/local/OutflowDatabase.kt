package io.github.abhijithreji.outflow.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.model.StarterCategories

@Database(
    entities = [
        MonthlySalaryEntity::class,
        CategoryEntity::class,
        ExpenseEntity::class,
        PortableSettingsEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class OutflowDatabase : RoomDatabase() {
    abstract fun monthlySalaryDao(): MonthlySalaryDao
    abstract fun categoryDao(): CategoryDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun portableSettingsDao(): PortableSettingsDao

    companion object {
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
