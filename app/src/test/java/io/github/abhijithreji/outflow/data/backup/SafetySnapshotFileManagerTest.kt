package io.github.abhijithreji.outflow.data.backup

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class SafetySnapshotFileManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeSnapshotCipher(
        var failDecrypt: Boolean = false,
        var throwOnEncrypt: Boolean = false,
    ) : SafetySnapshotCipher {
        private val key = SecretKeySpec(ByteArray(32) { 0x42 }, "AES")

        override fun encrypt(plaintext: ByteArray, aad: ByteArray): ByteArray {
            if (throwOnEncrypt) error("Simulated out-of-space failure")
            val nonce = ByteArray(12) { 0x11 }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce))
                updateAAD(aad)
            }
            return nonce + cipher.doFinal(plaintext)
        }

        override fun decrypt(blob: ByteArray, aad: ByteArray): ByteArray? {
            if (failDecrypt || blob.size < 28) return null
            return runCatching {
                val nonce = blob.copyOfRange(0, 12)
                val ct = blob.copyOfRange(12, blob.size)
                Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce))
                    updateAAD(aad)
                }.doFinal(ct)
            }.getOrNull()
        }
    }

    private fun payloadWithExpense(title: String, amountPaise: Long): BackupPayloadDto =
        BackupCodec.buildPayload(
            appVersion = "0.1.0",
            exportedAtUtc = Instant.parse("2026-12-31T15:00:00Z"),
            salaries = listOf(MonthlySalary(MonthKey.parse("2026-12"), 50_000_00L, 1_700_000_000_000L)),
            categories = listOf(Category(1L, "Groceries", CategoryType.EXPENSE, "പലചരക്ക്", "shopping_basket", 0xFFF5BE62)),
            expenses = listOf(
                ExpenseEntry(
                    id = 1L,
                    amountPaise = amountPaise,
                    title = title,
                    categoryId = 1L,
                    paymentMethod = PaymentMethod.UPI,
                    date = LocalDate.of(2026, 12, 12),
                    createdAtEpochMs = 1_700_000_001_000L,
                    updatedAtEpochMs = 1_700_000_001_000L,
                ),
            ),
            portableSettings = PortableSettings(onboardingCompleted = true),
        )

    @Test
    fun retainsOnlyLastTwoVerifiedSnapshotsAndReadsLatestBack() {
        var now = 1_000L
        val dir = tempFolder.newFolder("snaps")
        val cipher = FakeSnapshotCipher()
        val manager = SafetySnapshotFileManager(dir, cipher, maxSnapshots = 2, clockEpochMs = { now++ })

        val s1 = manager.writeVerified(payloadWithExpense("One", 100_00L)) as SafetySnapshotWriteResult.Success
        val s2 = manager.writeVerified(payloadWithExpense("Two", 200_00L)) as SafetySnapshotWriteResult.Success
        val s3 = manager.writeVerified(payloadWithExpense("Three", 300_00L)) as SafetySnapshotWriteResult.Success

        val listed = manager.listSnapshots()
        assertEquals(2, listed.size)
        assertEquals(listOf(s3.meta.id, s2.meta.id), listed.map { it.id })
        assertFalse(File(dir, "${s1.meta.id}.otsnap").exists())

        val decoded = manager.readAndValidate(s2.meta.id) as BackupDecodeResult.Success
        assertEquals("Two", decoded.backup.expenses.single().title)
        assertEquals(200_00L, decoded.backup.expenses.single().amountPaise)
        assertEquals(BackupFormat.SAFETY_SNAPSHOT, decoded.backup.preview.format)
    }

    @Test
    fun failedVerificationOrOutOfSpacePreservesExistingTwoSnapshotsAndLeavesNoTmpFiles() {
        var now = 2_000L
        val dir = tempFolder.newFolder("snaps_fail")
        val cipher = FakeSnapshotCipher()
        val manager = SafetySnapshotFileManager(dir, cipher, maxSnapshots = 2, clockEpochMs = { now++ })

        val s1 = manager.writeVerified(payloadWithExpense("First", 100_00L)) as SafetySnapshotWriteResult.Success
        val s2 = manager.writeVerified(payloadWithExpense("Second", 200_00L)) as SafetySnapshotWriteResult.Success

        cipher.failDecrypt = true
        val verifyFail = manager.writeVerified(payloadWithExpense("Bad", 300_00L))
        assertTrue(verifyFail is SafetySnapshotWriteResult.Failure)

        cipher.failDecrypt = false
        cipher.throwOnEncrypt = true
        val ioFail = manager.writeVerified(payloadWithExpense("NoSpace", 400_00L))
        assertTrue(ioFail is SafetySnapshotWriteResult.Failure)

        cipher.throwOnEncrypt = false
        val listed = manager.listSnapshots()
        assertEquals(listOf(s2.meta.id, s1.meta.id), listed.map { it.id })
        assertTrue(dir.listFiles { f -> f.name.endsWith(".tmp") }.orEmpty().isEmpty())
    }

    @Test
    fun hasExistingUserDataSkipsSnapshotOnlyForCleanFreshInstall() {
        val fresh = BackupCodec.buildPayload(
            appVersion = "0.1.0",
            exportedAtUtc = Instant.parse("2026-12-31T15:00:00Z"),
            salaries = emptyList(),
            categories = listOf(Category(1L, "Groceries", CategoryType.EXPENSE, null, "shopping_basket", 0xFFF5BE62)),
            expenses = emptyList(),
            portableSettings = PortableSettings(onboardingCompleted = false),
        )
        assertFalse(BackupOperations.hasExistingUserData(fresh))
        assertTrue(BackupOperations.hasExistingUserData(payloadWithExpense("Coffee", 50_00L)))
    }
}
