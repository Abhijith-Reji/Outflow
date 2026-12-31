package io.github.abhijithreji.outflow.data.backup

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

data class SafetySnapshotMeta(
    val id: String,
    val createdAtEpochMs: Long,
    val sizeBytes: Long,
)

sealed interface SafetySnapshotWriteResult {
    data class Success(val meta: SafetySnapshotMeta) : SafetySnapshotWriteResult
    data class Failure(val message: String) : SafetySnapshotWriteResult
}

interface SafetySnapshotCipher {
    fun encrypt(plaintext: ByteArray, aad: ByteArray): ByteArray
    fun decrypt(blob: ByteArray, aad: ByteArray): ByteArray?
}

/**
 * Android Keystore AES-256-GCM cipher dedicated strictly to local Safety Snapshots.
 * Kept separate from the SQLCipher database wrapping key (PRD §6).
 */
class AndroidKeystoreSnapshotCipher : SafetySnapshotCipher {
    override fun encrypt(plaintext: ByteArray, aad: ByteArray): ByteArray {
        val secretKey = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        cipher.updateAAD(aad)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        return ByteBuffer.allocate(MAGIC.size + 2 + iv.size + ciphertext.size)
            .put(MAGIC)
            .put(CURRENT_VERSION.toByte())
            .put(iv.size.toByte())
            .put(iv)
            .put(ciphertext)
            .array()
    }

    override fun decrypt(blob: ByteArray, aad: ByteArray): ByteArray? {
        if (blob.size < MAGIC.size + 2 + 12 + 16) return null
        val buffer = ByteBuffer.wrap(blob)
        val magicBytes = ByteArray(MAGIC.size)
        buffer.get(magicBytes)
        if (!magicBytes.contentEquals(MAGIC)) return null
        val version = buffer.get().toInt() and 0xFF
        if (version != CURRENT_VERSION) return null
        val ivLen = buffer.get().toInt() and 0xFF
        if (ivLen != 12 || buffer.remaining() < ivLen + 16) return null
        val iv = ByteArray(ivLen)
        buffer.get(iv)
        val ciphertext = ByteArray(buffer.remaining())
        buffer.get(ciphertext)
        return try {
            val secretKey = getExistingKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            cipher.doFinal(ciphertext)
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    private fun getExistingKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return ks.getKey(KEY_ALIAS, null) as? SecretKey
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .setUserAuthenticationRequired(false)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "outflow_safety_snapshot_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val CURRENT_VERSION = 1
        private val MAGIC = "OTSNAP01".toByteArray(Charsets.US_ASCII)
    }
}

/**
 * Pure file manager for Safety Snapshots: writes atomically to temp file, fsyncs,
 * reads back & verifies decrypt + schema validation before renaming into place,
 * and prunes to the last [maxSnapshots] (default 2). Testable directly on JVM.
 */
class SafetySnapshotFileManager(
    private val directory: File,
    private val cipher: SafetySnapshotCipher,
    private val maxSnapshots: Int = 2,
    private val clockEpochMs: () -> Long = System::currentTimeMillis,
) {
    fun writeVerified(payload: BackupPayloadDto): SafetySnapshotWriteResult {
        val epochMs = clockEpochMs()
        val id = "${epochMs}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val aad = buildAad(id)
        val plainBytes = try {
            BackupCodec.encodePlainJson(payload)
        } catch (t: Throwable) {
            return SafetySnapshotWriteResult.Failure("Failed to serialize Safety Snapshot: ${t.message}")
        }

        val tmpFile = File(directory, "$id.tmp")
        val finalFile = File(directory, "$id$EXTENSION")
        return try {
            directory.mkdirs()
            cleanupStaleTempFiles()
            val encrypted = cipher.encrypt(plainBytes, aad)
            FileOutputStream(tmpFile).use { fos ->
                fos.write(encrypted)
                fos.flush()
                fos.fd.sync()
            }

            // Mandatory read-back & decrypt + validation before replacing/clearing user data.
            val verifyBytes = tmpFile.readBytes()
            val decrypted = cipher.decrypt(verifyBytes, aad)
                ?: run {
                    tmpFile.delete()
                    return SafetySnapshotWriteResult.Failure(
                        "Safety Snapshot verification failed (decryption check). Current data is intact.",
                    )
                }
            val validated = try {
                BackupCodec.decodePlainJson(decrypted, format = BackupFormat.SAFETY_SNAPSHOT)
            } finally {
                decrypted.fill(0)
            }
            if (validated !is BackupDecodeResult.Success) {
                tmpFile.delete()
                return SafetySnapshotWriteResult.Failure(
                    "Safety Snapshot verification failed (payload validation). Current data is intact.",
                )
            }

            moveAtomically(tmpFile, finalFile)
            pruneOldSnapshots()
            SafetySnapshotWriteResult.Success(
                SafetySnapshotMeta(
                    id = id,
                    createdAtEpochMs = epochMs,
                    sizeBytes = finalFile.length(),
                ),
            )
        } catch (t: Throwable) {
            tmpFile.delete()
            SafetySnapshotWriteResult.Failure(
                "Could not write Safety Snapshot (${t::class.java.simpleName}). Current data is intact.",
            )
        } finally {
            plainBytes.fill(0)
        }
    }

    fun listSnapshots(): List<SafetySnapshotMeta> {
        if (!directory.exists()) return emptyList()
        cleanupStaleTempFiles()
        return directory.listFiles { file -> file.isFile && file.name.endsWith(EXTENSION) }
            .orEmpty()
            .mapNotNull { file ->
                val id = file.name.removeSuffix(EXTENSION)
                val ts = id.substringBefore('_').toLongOrNull() ?: return@mapNotNull null
                SafetySnapshotMeta(id = id, createdAtEpochMs = ts, sizeBytes = file.length())
            }
            .sortedWith(compareByDescending<SafetySnapshotMeta> { it.createdAtEpochMs }.thenByDescending { it.id })
    }

    fun readAndValidate(snapshotId: String): BackupDecodeResult {
        if (snapshotId.contains('/') || snapshotId.contains('\\') || snapshotId.contains("..")) {
            return BackupDecodeResult.Failure(BackupErrorCode.INVALID_FORMAT, "Invalid Safety Snapshot ID.")
        }
        val file = File(directory, "$snapshotId$EXTENSION")
        if (!file.exists()) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.INVALID_FORMAT,
                "Selected Safety Snapshot is no longer available.",
            )
        }
        return try {
            val encrypted = file.readBytes()
            val decrypted = cipher.decrypt(encrypted, buildAad(snapshotId))
                ?: return BackupDecodeResult.Failure(
                    BackupErrorCode.WRONG_PASSPHRASE_OR_CORRUPT,
                    "Safety Snapshot could not be decrypted. Your current data is intact.",
                )
            try {
                BackupCodec.decodePlainJson(decrypted, format = BackupFormat.SAFETY_SNAPSHOT)
            } finally {
                decrypted.fill(0)
            }
        } catch (t: Throwable) {
            BackupDecodeResult.Failure(
                BackupErrorCode.INVALID_DATA,
                "Unable to read Safety Snapshot (${t::class.java.simpleName}). Your current data is intact.",
            )
        }
    }

    private fun pruneOldSnapshots() {
        val all = listSnapshots()
        if (all.size <= maxSnapshots) return
        all.drop(maxSnapshots).forEach { stale ->
            File(directory, "${stale.id}$EXTENSION").delete()
        }
    }

    private fun cleanupStaleTempFiles() {
        directory.listFiles { file -> file.isFile && file.name.endsWith(".tmp") }
            ?.forEach { it.delete() }
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: Exception) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private fun buildAad(id: String): ByteArray =
        "OTSNAP01|v=1|id=$id".toByteArray(Charsets.UTF_8)

    companion object {
        const val EXTENSION = ".otsnap"
    }
}

@Singleton
class SafetySnapshotStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val manager = SafetySnapshotFileManager(
        directory = File(context.noBackupFilesDir, DIR_NAME),
        cipher = AndroidKeystoreSnapshotCipher(),
        maxSnapshots = MAX_SNAPSHOTS,
    )

    fun writeVerified(payload: BackupPayloadDto): SafetySnapshotWriteResult =
        manager.writeVerified(payload)

    fun listSnapshots(): List<SafetySnapshotMeta> = manager.listSnapshots()

    fun readAndValidate(snapshotId: String): BackupDecodeResult =
        manager.readAndValidate(snapshotId)

    companion object {
        const val DIR_NAME = "safety_snapshots"
        const val MAX_SNAPSHOTS = 2
    }
}
