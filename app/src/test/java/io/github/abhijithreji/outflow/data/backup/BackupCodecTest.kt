package io.github.abhijithreji.outflow.data.backup

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.FontScaleOption
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.model.ThemeMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDate
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class BackupCodecTest {
    private val json = Json { encodeDefaults = true }

    private fun samplePayload(): BackupPayloadDto {
        val salaries = listOf(
            MonthlySalary(MonthKey.parse("2026-10"), 48_00_000L, 1_700_000_000_000L),
            MonthlySalary(MonthKey.parse("2026-11"), 50_00_000L, 1_700_000_001_000L),
            MonthlySalary(MonthKey.parse("2026-12"), 0L, 1_700_000_002_000L),
        )
        val categories = listOf(
            Category(1L, "Groceries", CategoryType.EXPENSE, "പലചരക്ക്", "shopping_basket", 0xFFF5BE62, 7_00_000L, 0, false),
            Category(2L, "Home Loan / EMI", CategoryType.COMMITMENT, "ഭവന വായ്പ", "home", 0xFF8AB4F8, null, 0, false),
            Category(3L, "Recurring Deposit", CategoryType.SAVINGS, "റിക്കറിംഗ് ഡെപ്പോസിറ്റ്", "account_balance_wallet", 0xFF81C995, 3_00_000L, 0, false),
        )
        val expenses = listOf(
            ExpenseEntry(
                id = 10L,
                amountPaise = 125_50L,
                title = "Milk & \"fresh\" vegetables",
                categoryId = 1L,
                kind = EntryKind.STANDARD,
                paymentMethod = PaymentMethod.UPI,
                date = LocalDate.of(2026, 12, 5),
                note = "പലചരക്ക്\nline 2",
                createdAtEpochMs = 1_700_000_003_000L,
                updatedAtEpochMs = 1_700_000_004_000L,
            ),
            ExpenseEntry(
                id = 11L,
                amountPaise = 4_300_00L,
                title = "Card statement settlement",
                categoryId = 2L,
                kind = EntryKind.SETTLEMENT,
                paymentMethod = PaymentMethod.BANK_TRANSFER,
                date = LocalDate.of(2026, 12, 10),
                note = null,
                createdAtEpochMs = 1_700_000_005_000L,
                updatedAtEpochMs = 1_700_000_005_000L,
            ),
        )
        val settings = PortableSettings(
            themeMode = ThemeMode.LIGHT,
            fontScale = FontScaleOption.LARGE,
            showMalayalamLabels = true,
            remindersEnabled = true,
            reminderLeadDays = 3,
            autoLockTimeoutKey = "FIVE_MINUTES",
            screenshotBlockingEnabled = true,
            onboardingCompleted = true,
        )
        return BackupCodec.buildPayload(
            appVersion = "0.1.0",
            exportedAtUtc = Instant.parse("2026-12-31T14:46:47Z"),
            salaries = salaries,
            categories = categories,
            expenses = expenses,
            portableSettings = settings,
        )
    }

    @Test
    fun plainJsonRoundTripPreservesSalariesCategoriesEntriesAndSettings() {
        val bytes = BackupCodec.encodePlainJson(samplePayload())
        assertFalse(BackupCodec.isEncryptedEnvelope(bytes))

        val result = BackupCodec.decodePlainJson(bytes)
        assertTrue(result is BackupDecodeResult.Success)
        val backup = (result as BackupDecodeResult.Success).backup

        assertEquals(3, backup.preview.salaryCount)
        assertEquals(3, backup.preview.categoryCount)
        assertEquals(2, backup.preview.expenseCount)
        assertEquals(0L, backup.salaries.last().amountPaise) // explicit ₹0 preserved
        assertEquals("പലചരക്ക്", backup.categories.first { it.id == 1L }.malayalamLabel)
        assertEquals(EntryKind.SETTLEMENT, backup.expenses.last().kind)
        assertEquals(ThemeMode.LIGHT, backup.portableSettings.themeMode)
        assertEquals(FontScaleOption.LARGE, backup.portableSettings.fontScale)
        assertTrue(backup.portableSettings.showMalayalamLabels)
        assertEquals(3, backup.portableSettings.reminderLeadDays)
    }

    @Test
    fun encryptedRoundTripSupportsNonAsciiPassphrase() {
        val payload = samplePayload()
        val passphrase = "Outflow-പലചരക്ക്-₹2026-🔐".toCharArray()
        val encrypted = BackupCodec.encodeEncrypted(payload, passphrase, SecureRandom(ByteArray(8) { 7 }))
        assertTrue(BackupCodec.isEncryptedEnvelope(encrypted))

        val decoded = BackupCodec.decodeEncrypted(encrypted, passphrase)
        assertTrue(decoded is BackupDecodeResult.Success)
        val backup = (decoded as BackupDecodeResult.Success).backup
        assertEquals(BackupFormat.ENCRYPTED_ETBACKUP, backup.preview.format)
        assertEquals(2, backup.expenses.size)
        assertEquals("Milk & \"fresh\" vegetables", backup.expenses.first().title)
        assertEquals("പലചരക്ക്\nline 2", backup.expenses.first().note)
    }

    @Test
    fun wrongPassphraseAndTamperedMetadataFailAuthentication() {
        val encrypted = BackupCodec.encodeEncrypted(samplePayload(), "correct-passphrase".toCharArray())

        val wrong = BackupCodec.decodeEncrypted(encrypted, "wrong-passphrase".toCharArray())
        assertTrue(wrong is BackupDecodeResult.Failure)
        assertEquals(BackupErrorCode.WRONG_PASSPHRASE_OR_CORRUPT, (wrong as BackupDecodeResult.Failure).code)

        // Tamper ciphertext byte
        val env = json.decodeFromString<EncryptedBackupEnvelopeDto>(encrypted.toString(Charsets.UTF_8))
        val ct = Base64.getDecoder().decode(env.ciphertextB64)
        ct[0] = (ct[0].toInt() xor 0xFF).toByte()
        val tamperedCt = json.encodeToString(env.copy(ciphertextB64 = Base64.getEncoder().encodeToString(ct)))
            .toByteArray(Charsets.UTF_8)
        val ctResult = BackupCodec.decodeEncrypted(tamperedCt, "correct-passphrase".toCharArray())
        assertEquals(BackupErrorCode.WRONG_PASSPHRASE_OR_CORRUPT, (ctResult as BackupDecodeResult.Failure).code)
    }

    @Test
    fun invalidKdfHeaderAndUnsupportedEnvelopeVersionRejectedBeforeKdf() {
        val encrypted = BackupCodec.encodeEncrypted(samplePayload(), "pass".toCharArray())
        val base = json.decodeFromString<EncryptedBackupEnvelopeDto>(encrypted.toString(Charsets.UTF_8))

        val badVersion = json.encodeToString(base.copy(envelopeVersion = 99)).toByteArray(Charsets.UTF_8)
        assertEquals(
            BackupErrorCode.UNSUPPORTED_VERSION,
            (BackupCodec.decodeEncrypted(badVersion, "pass".toCharArray()) as BackupDecodeResult.Failure).code,
        )

        val badIter = json.encodeToString(base.copy(iterations = 1000)).toByteArray(Charsets.UTF_8)
        assertEquals(
            BackupErrorCode.INVALID_KDF_HEADER,
            (BackupCodec.decodeEncrypted(badIter, "pass".toCharArray()) as BackupDecodeResult.Failure).code,
        )

        val badSalt = json.encodeToString(base.copy(saltB64 = Base64.getEncoder().encodeToString(ByteArray(8))))
            .toByteArray(Charsets.UTF_8)
        assertEquals(
            BackupErrorCode.INVALID_KDF_HEADER,
            (BackupCodec.decodeEncrypted(badSalt, "pass".toCharArray()) as BackupDecodeResult.Failure).code,
        )

        val badNonce = json.encodeToString(base.copy(nonceB64 = Base64.getEncoder().encodeToString(ByteArray(16))))
            .toByteArray(Charsets.UTF_8)
        assertEquals(
            BackupErrorCode.INVALID_KDF_HEADER,
            (BackupCodec.decodeEncrypted(badNonce, "pass".toCharArray()) as BackupDecodeResult.Failure).code,
        )
    }

    @Test
    fun validatorRejectsUnsupportedSchemaMissingCategoryFkAndMismatchedMonthKey() {
        val base = samplePayload()

        val futureSchema = base.copy(dataSchemaVersion = 2)
        assertEquals(
            BackupErrorCode.UNSUPPORTED_VERSION,
            (BackupValidator.validatePayload(futureSchema, BackupFormat.PLAIN_JSON) as BackupDecodeResult.Failure).code,
        )

        val brokenCategoryFk = base.copy(
            records = base.records.copy(
                expenses = listOf(base.records.expenses.first().copy(categoryId = 999L)),
            ),
        )
        assertEquals(
            BackupErrorCode.INVALID_LINK,
            (BackupValidator.validatePayload(brokenCategoryFk, BackupFormat.PLAIN_JSON) as BackupDecodeResult.Failure).code,
        )

        val badMonthKey = base.copy(
            records = base.records.copy(
                expenses = listOf(base.records.expenses.first().copy(monthKey = "2026-11")),
            ),
        )
        assertEquals(
            BackupErrorCode.INVALID_DATA,
            (BackupValidator.validatePayload(badMonthKey, BackupFormat.PLAIN_JSON) as BackupDecodeResult.Failure).code,
        )

        val negativeAmount = base.copy(
            records = base.records.copy(
                expenses = listOf(base.records.expenses.first().copy(amountPaise = 0L)),
            ),
        )
        assertEquals(
            BackupErrorCode.INVALID_DATA,
            (BackupValidator.validatePayload(negativeAmount, BackupFormat.PLAIN_JSON) as BackupDecodeResult.Failure).code,
        )

        val unexpectedOpeningLink = base.copy(
            records = base.records.copy(
                expenses = listOf(base.records.expenses.first().copy(openingCardTemplateId = 5L)),
            ),
        )
        assertEquals(
            BackupErrorCode.INVALID_LINK,
            (BackupValidator.validatePayload(unexpectedOpeningLink, BackupFormat.PLAIN_JSON) as BackupDecodeResult.Failure).code,
        )
    }

    @Test
    fun pbkdf2WithHmacSha256MatchesUtf8Rfc2898ReferenceForNonAscii() {
        val password = "മലയാളം-₹-pass🔐"
        val salt = ByteArray(16) { (it + 1).toByte() }
        val iterations = 1_000

        val jcaKey = BackupCrypto.deriveKeyBytes(password.toCharArray(), salt, iterations)
        val rfcKey = referencePbkdf2HmacSha256(password.toByteArray(Charsets.UTF_8), salt, iterations, 32)
        assertArrayEquals(rfcKey, jcaKey)
    }

    private fun referencePbkdf2HmacSha256(
        passwordUtf8: ByteArray,
        salt: ByteArray,
        iterations: Int,
        dkLen: Int,
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(passwordUtf8, "HmacSHA256"))
        }
        val blockCount = (dkLen + 31) / 32
        val output = ByteArray(blockCount * 32)
        for (block in 1..blockCount) {
            val blockInput = salt + ByteBuffer.allocate(4).putInt(block).array()
            var u = mac.doFinal(blockInput)
            val t = u.copyOf()
            repeat(iterations - 1) {
                u = mac.doFinal(u)
                for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
            }
            System.arraycopy(t, 0, output, (block - 1) * 32, 32)
        }
        return output.copyOf(dkLen)
    }
}
