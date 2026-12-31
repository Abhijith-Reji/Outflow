package io.github.abhijithreji.outflow.core.security

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.appLockDataStore by preferencesDataStore(name = "outflow_app_lock")

data class AppLockSnapshot(
    val isEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val pinLength: Int = 0,
    val verifier: PinVerifier? = null,
    val lockoutState: LockoutState = LockoutState(),
)

/**
 * Device-local App Lock credential and lockout persistence.
 * Stored outside Room and excluded from portable backups (PRD §6 & §7).
 */
@Singleton
class AppLockStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    val stateFlow: Flow<AppLockSnapshot> = context.appLockDataStore.data.map { prefs ->
        val version = prefs[KEY_VERSION]
        val iterations = prefs[KEY_ITERATIONS]
        val salt = prefs[KEY_SALT]
        val hash = prefs[KEY_HASH]
        val verifier = if (version != null && iterations != null && salt != null && hash != null) {
            PinVerifier(version, iterations, salt, hash)
        } else null
        AppLockSnapshot(
            isEnabled = prefs[KEY_ENABLED] == true && verifier != null,
            biometricEnabled = prefs[KEY_BIOMETRIC_ENABLED] == true,
            pinLength = prefs[KEY_PIN_LENGTH] ?: 0,
            verifier = verifier,
            lockoutState = LockoutState(
                failedAttempts = prefs[KEY_FAILED_ATTEMPTS] ?: 0,
                lockoutDurationMs = prefs[KEY_LOCKOUT_DURATION_MS] ?: 0L,
                deadlineElapsedMs = prefs[KEY_LOCKOUT_DEADLINE_ELAPSED_MS] ?: 0L,
                bootId = prefs[KEY_LOCKOUT_BOOT_ID],
            ),
        )
    }

    suspend fun getSnapshot(): AppLockSnapshot = stateFlow.first()

    fun currentBootId(): String = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT).toString()
    }.getOrElse {
        "fallback_${(System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 10_000L}"
    }

    fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()

    suspend fun savePin(verifier: PinVerifier, biometricEnabled: Boolean, pinLength: Int) {
        context.appLockDataStore.edit { prefs ->
            prefs[KEY_ENABLED] = true
            prefs[KEY_BIOMETRIC_ENABLED] = biometricEnabled
            prefs[KEY_PIN_LENGTH] = pinLength
            prefs[KEY_VERSION] = verifier.version
            prefs[KEY_ITERATIONS] = verifier.iterations
            prefs[KEY_SALT] = verifier.saltBase64
            prefs[KEY_HASH] = verifier.hashBase64
            prefs.remove(KEY_FAILED_ATTEMPTS)
            prefs.remove(KEY_LOCKOUT_DURATION_MS)
            prefs.remove(KEY_LOCKOUT_DEADLINE_ELAPSED_MS)
            prefs.remove(KEY_LOCKOUT_BOOT_ID)
        }
    }

    suspend fun saveLegacyPinLength(pinLength: Int) {
        context.appLockDataStore.edit { prefs ->
            prefs[KEY_PIN_LENGTH] = pinLength
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.appLockDataStore.edit { prefs ->
            prefs[KEY_BIOMETRIC_ENABLED] = enabled
        }
    }

    suspend fun disableAndClearPin() {
        context.appLockDataStore.edit { it.clear() }
    }

    suspend fun persistLockout(lockout: LockoutState) {
        context.appLockDataStore.edit { prefs ->
            prefs[KEY_FAILED_ATTEMPTS] = lockout.failedAttempts
            prefs[KEY_LOCKOUT_DURATION_MS] = lockout.lockoutDurationMs
            prefs[KEY_LOCKOUT_DEADLINE_ELAPSED_MS] = lockout.deadlineElapsedMs
            if (lockout.bootId != null) {
                prefs[KEY_LOCKOUT_BOOT_ID] = lockout.bootId
            } else {
                prefs.remove(KEY_LOCKOUT_BOOT_ID)
            }
        }
    }

    suspend fun clearLockout() {
        context.appLockDataStore.edit { prefs ->
            prefs.remove(KEY_FAILED_ATTEMPTS)
            prefs.remove(KEY_LOCKOUT_DURATION_MS)
            prefs.remove(KEY_LOCKOUT_DEADLINE_ELAPSED_MS)
            prefs.remove(KEY_LOCKOUT_BOOT_ID)
        }
    }

    companion object {
        private val KEY_ENABLED = booleanPreferencesKey("lock_enabled")
        private val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("lock_biometric_enabled")
        private val KEY_PIN_LENGTH = intPreferencesKey("lock_pin_length")
        private val KEY_VERSION = intPreferencesKey("lock_verifier_version")
        private val KEY_ITERATIONS = intPreferencesKey("lock_iterations")
        private val KEY_SALT = stringPreferencesKey("lock_salt_b64")
        private val KEY_HASH = stringPreferencesKey("lock_hash_b64")
        private val KEY_FAILED_ATTEMPTS = intPreferencesKey("lock_failed_attempts")
        private val KEY_LOCKOUT_DURATION_MS = longPreferencesKey("lock_out_duration_ms")
        private val KEY_LOCKOUT_DEADLINE_ELAPSED_MS = longPreferencesKey("lock_out_deadline_elapsed_ms")
        private val KEY_LOCKOUT_BOOT_ID = stringPreferencesKey("lock_out_boot_id")
    }
}
