package io.github.abhijithreji.outflow.data.backup

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.time.Instant

/**
 * Encodes and decodes plain `.json` and encrypted `.etbackup` v1 payloads.
 * Pure Kotlin / JDK 8+ crypto (`minSdk = 26`), testable on JVM without Robolectric.
 */
object BackupCodec {
    private val json = Json {
        ignoreUnknownKeys = false
        isLenient = false
        encodeDefaults = true
    }

    fun buildPayload(
        appVersion: String,
        exportedAtUtc: Instant,
        salaries: List<MonthlySalary>,
        categories: List<Category>,
        expenses: List<ExpenseEntry>,
        portableSettings: PortableSettings,
    ): BackupPayloadDto = BackupPayloadDto(
        format = BackupConstants.PLAIN_FORMAT_ID,
        formatVersion = BackupConstants.CURRENT_FORMAT_VERSION,
        dataSchemaVersion = BackupConstants.CURRENT_DATA_SCHEMA_VERSION,
        appVersion = appVersion,
        exportedAtUtc = exportedAtUtc.toString(),
        records = BackupRecordsDto(
            monthlySalaries = salaries
                .sortedBy { it.monthKey.value }
                .map {
                    BackupMonthlySalaryDto(
                        monthKey = it.monthKey.value,
                        amountPaise = it.amountPaise,
                        updatedAtEpochMs = it.updatedAtEpochMs,
                    )
                },
            categories = categories
                .sortedWith(compareBy<Category> { it.type.name }.thenBy { it.sortOrder }.thenBy { it.id })
                .map {
                    BackupCategoryDto(
                        id = it.id,
                        name = it.name,
                        type = it.type.name,
                        malayalamLabel = it.malayalamLabel,
                        iconKey = it.iconKey,
                        colorHex = it.colorHex,
                        capPaise = it.capPaise,
                        sortOrder = it.sortOrder,
                        isArchived = it.isArchived,
                    )
                },
            expenses = expenses
                .sortedBy { it.id }
                .map {
                    BackupExpenseDto(
                        id = it.id,
                        amountPaise = it.amountPaise,
                        title = it.title,
                        categoryId = it.categoryId,
                        kind = it.kind.name,
                        paymentMethod = it.paymentMethod.name,
                        dateIso = MonthKey.formatIsoDate(it.date),
                        monthKey = MonthKey.fromDate(it.date).value,
                        note = it.note,
                        createdAtEpochMs = it.createdAtEpochMs,
                        updatedAtEpochMs = it.updatedAtEpochMs,
                        openingCardTemplateId = it.openingCardTemplateId,
                    )
                },
            portableSettings = BackupPortableSettingsDto(
                themeMode = portableSettings.themeMode.name,
                fontScale = portableSettings.fontScale.name,
                showMalayalamLabels = portableSettings.showMalayalamLabels,
                remindersEnabled = portableSettings.remindersEnabled,
                reminderLeadDays = portableSettings.reminderLeadDays,
                autoLockTimeoutKey = portableSettings.autoLockTimeoutKey,
                screenshotBlockingEnabled = portableSettings.screenshotBlockingEnabled,
                onboardingCompleted = portableSettings.onboardingCompleted,
            ),
        ),
    )

    fun encodePlainJson(payload: BackupPayloadDto): ByteArray {
        val bytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        require(bytes.size <= BackupConstants.MAX_BACKUP_BYTES) {
            "Backup exceeds the maximum supported size (${BackupConstants.MAX_BACKUP_BYTES} bytes)."
        }
        return bytes
    }

    fun encodeEncrypted(
        payload: BackupPayloadDto,
        passphrase: CharArray,
        secureRandom: SecureRandom = SecureRandom(),
    ): ByteArray {
        require(passphrase.isNotEmpty()) { "Passphrase cannot be empty." }
        val plainBytes = encodePlainJson(payload)
        return try {
            val envelope = BackupCrypto.encrypt(plainBytes, passphrase, secureRandom)
            val envBytes = json.encodeToString(envelope).toByteArray(Charsets.UTF_8)
            require(envBytes.size <= BackupConstants.MAX_BACKUP_BYTES) {
                "Encrypted backup exceeds the maximum supported size (${BackupConstants.MAX_BACKUP_BYTES} bytes)."
            }
            envBytes
        } finally {
            plainBytes.fill(0)
        }
    }

    fun isEncryptedEnvelope(bytes: ByteArray): Boolean {
        val text = runCatching { bytes.toString(Charsets.UTF_8) }.getOrNull() ?: return false
        return text.contains("\"${BackupConstants.ENCRYPTED_MAGIC}\"")
    }

    fun decodePlainJson(
        bytes: ByteArray,
        format: BackupFormat = BackupFormat.PLAIN_JSON,
    ): BackupDecodeResult {
        if (bytes.isEmpty()) {
            return BackupDecodeResult.Failure(BackupErrorCode.INVALID_FORMAT, "Selected backup file is empty.")
        }
        if (bytes.size > BackupConstants.MAX_BACKUP_BYTES) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.PAYLOAD_TOO_LARGE,
                "Backup file exceeds the 20 MB limit.",
            )
        }
        val text = bytes.toString(Charsets.UTF_8)
        val payload = try {
            json.decodeFromString<BackupPayloadDto>(text)
        } catch (_: SerializationException) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.INVALID_FORMAT,
                "File is not a valid Outflow JSON backup.",
            )
        } catch (_: IllegalArgumentException) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.INVALID_FORMAT,
                "File is not a valid Outflow JSON backup.",
            )
        }
        return BackupValidator.validatePayload(payload, format)
    }

    fun decodeEncrypted(
        bytes: ByteArray,
        passphrase: CharArray,
    ): BackupDecodeResult {
        if (passphrase.isEmpty()) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.EMPTY_PASSPHRASE,
                "Enter your backup passphrase to decrypt this file.",
            )
        }
        if (bytes.isEmpty()) {
            return BackupDecodeResult.Failure(BackupErrorCode.INVALID_FORMAT, "Selected backup file is empty.")
        }
        if (bytes.size > BackupConstants.MAX_BACKUP_BYTES) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.PAYLOAD_TOO_LARGE,
                "Backup file exceeds the 20 MB limit.",
            )
        }
        val text = bytes.toString(Charsets.UTF_8)
        val envelope = try {
            json.decodeFromString<EncryptedBackupEnvelopeDto>(text)
        } catch (_: SerializationException) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.INVALID_FORMAT,
                "File is not a valid Outflow encrypted backup.",
            )
        } catch (_: IllegalArgumentException) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.INVALID_FORMAT,
                "File is not a valid Outflow encrypted backup.",
            )
        }

        // Strict pre-derivation validation rejects unsupported versions & bad KDF headers
        // before running 600,000 PBKDF2 iterations.
        val validHeader = when (val result = BackupCrypto.validateEnvelopeHeader(envelope)) {
            is EnvelopeValidationResult.Invalid ->
                return BackupDecodeResult.Failure(result.code, result.message)
            is EnvelopeValidationResult.Valid -> result
        }

        val plaintext = BackupCrypto.decrypt(validHeader, passphrase)
            ?: return BackupDecodeResult.Failure(
                BackupErrorCode.WRONG_PASSPHRASE_OR_CORRUPT,
                "Incorrect passphrase or corrupted encrypted backup. Your current data is intact.",
            )

        return try {
            decodePlainJson(plaintext, format = BackupFormat.ENCRYPTED_ETBACKUP)
        } finally {
            plaintext.fill(0)
        }
    }
}
