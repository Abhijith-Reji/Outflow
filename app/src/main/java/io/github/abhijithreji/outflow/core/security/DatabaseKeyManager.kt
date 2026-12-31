package io.github.abhijithreji.outflow.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

private val Context.deviceSecurityDataStore by preferencesDataStore(name = "outflow_device_security")

sealed interface DatabaseKeyResult {
    class Ready(val passphrase: ByteArray) : DatabaseKeyResult
    data class RecoveryRequired(val reason: String) : DatabaseKeyResult
}

/**
 * Manages the 32-byte random SQLCipher database passphrase wrapped by an
 * app-specific Android Keystore AES-256-GCM key.
 *
 * Plaintext key bytes are never persisted to disk or logged. If an existing
 * encrypted database is present and its key cannot be loaded or unwrapped,
 * [getOrCreatePassphrase] returns [DatabaseKeyResult.RecoveryRequired] while
 * leaving the database file untouched.
 */
@Singleton
class DatabaseKeyManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val secureRandom = SecureRandom()

    fun databaseFile(): File = File(context.noBackupFilesDir, DB_FILE_NAME)

    fun observeLastBackupTimestamp(): Flow<Long?> =
        context.deviceSecurityDataStore.data.map { prefs -> prefs[KEY_LAST_BACKUP_EPOCH_MS] }

    suspend fun recordLastBackupTimestamp(epochMs: Long) {
        context.deviceSecurityDataStore.edit { mutable ->
            mutable[KEY_LAST_BACKUP_EPOCH_MS] = epochMs
        }
    }

    /**
     * Generates a fresh 32-byte passphrase wrapped by the Android Keystore key.
     * Used only during explicit user-confirmed recovery after archiving an unreadable DB file.
     */
    suspend fun replaceKeyForRecovery(): DatabaseKeyResult = try {
        val secretKey = runCatching { getOrCreateKeystoreKey() }.getOrElse {
            // Recreate missing/invalidated wrapping alias only during explicit recovery.
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            runCatching { ks.deleteEntry(KEY_ALIAS) }
            getOrCreateKeystoreKey()
        }
        val raw = ByteArray(PASSPHRASE_BYTES)
        secureRandom.nextBytes(raw)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val wrapped = cipher.doFinal(raw)
        val iv = cipher.iv
        context.deviceSecurityDataStore.edit { mutable ->
            mutable[KEY_WRAPPED_PASSPHRASE] = Base64.encodeToString(wrapped, Base64.NO_WRAP)
            mutable[KEY_WRAPPED_IV] = Base64.encodeToString(iv, Base64.NO_WRAP)
            mutable[KEY_WRAP_VERSION] = CURRENT_WRAP_VERSION
        }
        DatabaseKeyResult.Ready(raw)
    } catch (t: Throwable) {
        DatabaseKeyResult.RecoveryRequired(
            "Failed to generate a fresh encryption key (${t::class.java.simpleName}).",
        )
    }

    suspend fun getOrCreatePassphrase(): DatabaseKeyResult {
        val dbExists = databaseFile().exists()
        val prefs = context.deviceSecurityDataStore.data.first()
        val wrappedB64 = prefs[KEY_WRAPPED_PASSPHRASE]
        val ivB64 = prefs[KEY_WRAPPED_IV]

        return if (wrappedB64 != null && ivB64 != null) {
            try {
                val secretKey = getExistingKeystoreKey()
                    ?: return DatabaseKeyResult.RecoveryRequired("Database encryption key is missing from Android Keystore.")
                val wrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
                val iv = Base64.decode(ivB64, Base64.NO_WRAP)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                val unwrapped = cipher.doFinal(wrapped)
                if (unwrapped.size != PASSPHRASE_BYTES) {
                    unwrapped.fill(0)
                    return DatabaseKeyResult.RecoveryRequired("Stored database passphrase metadata is invalid.")
                }
                DatabaseKeyResult.Ready(unwrapped)
            } catch (t: Throwable) {
                DatabaseKeyResult.RecoveryRequired(
                    "Unable to unwrap local database key (${t::class.java.simpleName}). Existing data has been preserved.",
                )
            }
        } else if (dbExists) {
            DatabaseKeyResult.RecoveryRequired(
                "Local database exists without key metadata. Restore from a portable backup to recover.",
            )
        } else {
            try {
                val secretKey = getOrCreateKeystoreKey()
                val raw = ByteArray(PASSPHRASE_BYTES)
                secureRandom.nextBytes(raw)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                val wrapped = cipher.doFinal(raw)
                val iv = cipher.iv
                context.deviceSecurityDataStore.edit { mutable ->
                    mutable[KEY_WRAPPED_PASSPHRASE] = Base64.encodeToString(wrapped, Base64.NO_WRAP)
                    mutable[KEY_WRAPPED_IV] = Base64.encodeToString(iv, Base64.NO_WRAP)
                    mutable[KEY_WRAP_VERSION] = CURRENT_WRAP_VERSION
                }
                DatabaseKeyResult.Ready(raw)
            } catch (t: Throwable) {
                DatabaseKeyResult.RecoveryRequired(
                    "Failed to initialize Android Keystore encryption (${t::class.java.simpleName}).",
                )
            }
        }
    }

    private fun getExistingKeystoreKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return ks.getKey(KEY_ALIAS, null) as? SecretKey
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        getExistingKeystoreKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            // Keep accessible to background WorkManager reminder checks without unlocking UI.
            .setUserAuthenticationRequired(false)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        const val DB_FILE_NAME = "outflow_encrypted.db"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "outflow_db_wrap_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PASSPHRASE_BYTES = 32
        private const val CURRENT_WRAP_VERSION = 1

        private val KEY_WRAPPED_PASSPHRASE = stringPreferencesKey("db_pass_wrapped")
        private val KEY_WRAPPED_IV = stringPreferencesKey("db_pass_iv")
        private val KEY_WRAP_VERSION = intPreferencesKey("db_key_version")
        private val KEY_LAST_BACKUP_EPOCH_MS = longPreferencesKey("last_backup_epoch_ms")
    }
}
