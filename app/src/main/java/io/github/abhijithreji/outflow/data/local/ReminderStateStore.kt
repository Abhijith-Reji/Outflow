package io.github.abhijithreji.outflow.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.reminderStateDataStore by preferencesDataStore(name = "outflow_reminder_state")

/**
 * Transient device-local notification delivery bookkeeping kept strictly OUTSIDE
 * portable backups so restoring on another device schedules reminders cleanly (PRD §6 & §8).
 */
@Singleton
class ReminderStateStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    suspend fun deliveredKeys(): Set<String> =
        context.reminderStateDataStore.data.first()[KEY_DELIVERED].orEmpty()

    suspend fun markDelivered(key: String) {
        context.reminderStateDataStore.edit { prefs ->
            val current = prefs[KEY_DELIVERED].orEmpty()
            prefs[KEY_DELIVERED] = current + key
        }
    }

    suspend fun removeForPaymentId(paymentId: Long) {
        val prefix = "${paymentId}|"
        context.reminderStateDataStore.edit { prefs ->
            val current = prefs[KEY_DELIVERED].orEmpty()
            prefs[KEY_DELIVERED] = current.filterNot { it.startsWith(prefix) }.toSet()
        }
    }

    suspend fun clearAll() {
        context.reminderStateDataStore.edit { prefs ->
            prefs.remove(KEY_DELIVERED)
        }
    }

    companion object {
        private val KEY_DELIVERED = stringSetPreferencesKey("delivered_stage_keys")

        fun keyFor(paymentId: Long, dueDateIso: String, stage: String): String =
            "$paymentId|$dueDateIso|$stage"
    }
}
