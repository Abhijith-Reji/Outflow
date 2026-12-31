package io.github.abhijithreji.outflow.data.backup

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

sealed interface EnvelopeValidationResult {
    data class Valid(
        val envelope: EncryptedBackupEnvelopeDto,
        val salt: ByteArray,
        val nonce: ByteArray,
        val ciphertext: ByteArray,
        val aad: ByteArray,
    ) : EnvelopeValidationResult

    data class Invalid(val code: BackupErrorCode, val message: String) : EnvelopeValidationResult
}

/**
 * Cryptographic primitives for portable `.etbackup` v1 files (PRD §6):
 * - AES-256-GCM with fresh 12-byte nonce and 128-bit tag
 * - PBKDF2WithHmacSHA256 with fresh 16-byte salt and exactly 600,000 iterations
 * - Canonical AAD authenticating all envelope metadata
 * - Strict header validation before key derivation runs
 */
object BackupCrypto {

    fun encrypt(
        plaintextUtf8: ByteArray,
        passphrase: CharArray,
        secureRandom: SecureRandom = SecureRandom(),
    ): EncryptedBackupEnvelopeDto {
        require(passphrase.isNotEmpty()) { "Passphrase cannot be empty." }
        val salt = ByteArray(BackupConstants.SALT_BYTES).also { secureRandom.nextBytes(it) }
        val nonce = ByteArray(BackupConstants.NONCE_BYTES).also { secureRandom.nextBytes(it) }
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        val nonceB64 = Base64.getEncoder().encodeToString(nonce)
        val aad = buildCanonicalAad(
            envelopeVersion = BackupConstants.CURRENT_ENVELOPE_VERSION,
            kdf = BackupConstants.KDF_ALGORITHM,
            iterations = BackupConstants.KDF_ITERATIONS_V1,
            cipher = BackupConstants.CIPHER_TRANSFORMATION,
            tagBits = BackupConstants.GCM_TAG_BITS,
            saltB64 = saltB64,
            nonceB64 = nonceB64,
        )
        val keyBytes = deriveKeyBytes(passphrase, salt, BackupConstants.KDF_ITERATIONS_V1)
        try {
            val cipher = Cipher.getInstance(BackupConstants.CIPHER_TRANSFORMATION)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(BackupConstants.GCM_TAG_BITS, nonce),
            )
            cipher.updateAAD(aad)
            val ciphertext = cipher.doFinal(plaintextUtf8)
            return EncryptedBackupEnvelopeDto(
                magic = BackupConstants.ENCRYPTED_MAGIC,
                envelopeVersion = BackupConstants.CURRENT_ENVELOPE_VERSION,
                kdf = BackupConstants.KDF_ALGORITHM,
                iterations = BackupConstants.KDF_ITERATIONS_V1,
                saltB64 = saltB64,
                nonceB64 = nonceB64,
                cipher = BackupConstants.CIPHER_TRANSFORMATION,
                tagBits = BackupConstants.GCM_TAG_BITS,
                ciphertextB64 = Base64.getEncoder().encodeToString(ciphertext),
            )
        } finally {
            keyBytes.fill(0)
        }
    }

    /**
     * Validates all v1 envelope metadata **before** running PBKDF2 work.
     */
    fun validateEnvelopeHeader(envelope: EncryptedBackupEnvelopeDto): EnvelopeValidationResult {
        if (envelope.magic != BackupConstants.ENCRYPTED_MAGIC) {
            return EnvelopeValidationResult.Invalid(
                BackupErrorCode.INVALID_FORMAT,
                "This file is not a valid Outflow encrypted backup.",
            )
        }
        if (envelope.envelopeVersion != BackupConstants.CURRENT_ENVELOPE_VERSION) {
            return EnvelopeValidationResult.Invalid(
                BackupErrorCode.UNSUPPORTED_VERSION,
                "Unsupported encrypted backup version (${envelope.envelopeVersion}). Update Outflow to restore it.",
            )
        }
        if (envelope.kdf != BackupConstants.KDF_ALGORITHM) {
            return EnvelopeValidationResult.Invalid(
                BackupErrorCode.INVALID_KDF_HEADER,
                "Unsupported key derivation algorithm in backup header.",
            )
        }
        if (envelope.iterations != BackupConstants.KDF_ITERATIONS_V1) {
            return EnvelopeValidationResult.Invalid(
                BackupErrorCode.INVALID_KDF_HEADER,
                "Invalid iteration count in backup header (expected ${BackupConstants.KDF_ITERATIONS_V1}).",
            )
        }
        if (envelope.cipher != BackupConstants.CIPHER_TRANSFORMATION ||
            envelope.tagBits != BackupConstants.GCM_TAG_BITS
        ) {
            return EnvelopeValidationResult.Invalid(
                BackupErrorCode.INVALID_KDF_HEADER,
                "Unsupported cipher settings in backup header.",
            )
        }

        val decoder = Base64.getDecoder()
        val salt = runCatching { decoder.decode(envelope.saltB64) }.getOrNull()
            ?: return EnvelopeValidationResult.Invalid(
                BackupErrorCode.INVALID_KDF_HEADER,
                "Backup salt is not valid Base64.",
            )
        if (salt.size != BackupConstants.SALT_BYTES) {
            return EnvelopeValidationResult.Invalid(
                BackupErrorCode.INVALID_KDF_HEADER,
                "Backup salt length must be ${BackupConstants.SALT_BYTES} bytes.",
            )
        }
        val nonce = runCatching { decoder.decode(envelope.nonceB64) }.getOrNull()
            ?: return EnvelopeValidationResult.Invalid(
                BackupErrorCode.INVALID_KDF_HEADER,
                "Backup nonce is not valid Base64.",
            )
        if (nonce.size != BackupConstants.NONCE_BYTES) {
            return EnvelopeValidationResult.Invalid(
                BackupErrorCode.INVALID_KDF_HEADER,
                "Backup nonce length must be ${BackupConstants.NONCE_BYTES} bytes.",
            )
        }
        val ciphertext = runCatching { decoder.decode(envelope.ciphertextB64) }.getOrNull()
            ?: return EnvelopeValidationResult.Invalid(
                BackupErrorCode.WRONG_PASSPHRASE_OR_CORRUPT,
                "Encrypted backup payload is corrupt.",
            )
        if (ciphertext.size < BackupConstants.GCM_TAG_BYTES) {
            return EnvelopeValidationResult.Invalid(
                BackupErrorCode.WRONG_PASSPHRASE_OR_CORRUPT,
                "Encrypted backup payload is truncated or corrupt.",
            )
        }

        val aad = buildCanonicalAad(
            envelopeVersion = envelope.envelopeVersion,
            kdf = envelope.kdf,
            iterations = envelope.iterations,
            cipher = envelope.cipher,
            tagBits = envelope.tagBits,
            saltB64 = envelope.saltB64,
            nonceB64 = envelope.nonceB64,
        )
        return EnvelopeValidationResult.Valid(
            envelope = envelope,
            salt = salt,
            nonce = nonce,
            ciphertext = ciphertext,
            aad = aad,
        )
    }

    fun decrypt(
        validated: EnvelopeValidationResult.Valid,
        passphrase: CharArray,
    ): ByteArray? {
        val keyBytes = deriveKeyBytes(passphrase, validated.salt, validated.envelope.iterations)
        return try {
            val cipher = Cipher.getInstance(BackupConstants.CIPHER_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(validated.envelope.tagBits, validated.nonce),
            )
            cipher.updateAAD(validated.aad)
            cipher.doFinal(validated.ciphertext)
        } catch (_: GeneralSecurityException) {
            null
        } finally {
            keyBytes.fill(0)
        }
    }

    internal fun deriveKeyBytes(
        passphrase: CharArray,
        salt: ByteArray,
        iterations: Int,
    ): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, BackupConstants.DERIVED_KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(BackupConstants.KDF_ALGORITHM)
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }

    internal fun buildCanonicalAad(
        envelopeVersion: Int,
        kdf: String,
        iterations: Int,
        cipher: String,
        tagBits: Int,
        saltB64: String,
        nonceB64: String,
    ): ByteArray = buildString {
        append(BackupConstants.ENCRYPTED_MAGIC)
        append("|v=").append(envelopeVersion)
        append("|kdf=").append(kdf)
        append("|iter=").append(iterations)
        append("|cipher=").append(cipher)
        append("|tag=").append(tagBits)
        append("|salt=").append(saltB64)
        append("|nonce=").append(nonceB64)
    }.toByteArray(Charsets.UTF_8)
}
