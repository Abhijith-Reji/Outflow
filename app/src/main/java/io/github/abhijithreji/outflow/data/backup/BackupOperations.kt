package io.github.abhijithreji.outflow.data.backup

import androidx.room.withTransaction
import io.github.abhijithreji.outflow.BuildConfig
import io.github.abhijithreji.outflow.core.common.OutflowWriteGate
import io.github.abhijithreji.outflow.core.security.DatabaseKeyManager
import io.github.abhijithreji.outflow.data.local.CategoryEntity
import io.github.abhijithreji.outflow.data.local.DatabaseOpenState
import io.github.abhijithreji.outflow.data.local.OutflowDatabase
import io.github.abhijithreji.outflow.data.local.OutflowDatabaseHolder
import io.github.abhijithreji.outflow.data.local.toDomain
import io.github.abhijithreji.outflow.data.local.toEntity
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.model.StarterCategories
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ReplaceOrClearResult {
    data class Success(val createdSnapshotId: String?) : ReplaceOrClearResult
    data class SnapshotFailed(val message: String) : ReplaceOrClearResult
    data class TransactionFailed(val message: String) : ReplaceOrClearResult
}

/**
 * Coordinates backup exports, validation previews, Safety Snapshots, atomic Replace All,
 * and Clear All under [OutflowWriteGate] (PRD §6).
 */
@Singleton
class BackupOperations @Inject constructor(
    private val databaseHolder: OutflowDatabaseHolder,
    private val keyManager: DatabaseKeyManager,
    private val snapshotStore: SafetySnapshotStore,
    private val writeGate: OutflowWriteGate,
) {
    fun observeLastBackupTimestamp(): Flow<Long?> = keyManager.observeLastBackupTimestamp()

    suspend fun recordBackupCompleted(epochMs: Long = System.currentTimeMillis()) {
        keyManager.recordLastBackupTimestamp(epochMs)
    }

    suspend fun listSafetySnapshots(): List<SafetySnapshotMeta> = withContext(Dispatchers.IO) {
        snapshotStore.listSnapshots()
    }

    suspend fun captureCurrentPayload(): BackupPayloadDto = withContext(Dispatchers.IO) {
        writeGate.withExclusiveAccess {
            val db = databaseHolder.requireOpenDatabase()
            snapshotPayloadFromDb(db)
        }
    }

    suspend fun exportPlainJsonBytes(): ByteArray = withContext(Dispatchers.Default) {
        val payload = captureCurrentPayload()
        BackupCodec.encodePlainJson(payload)
    }

    suspend fun exportEncryptedBytes(passphrase: CharArray): ByteArray = withContext(Dispatchers.Default) {
        val payload = captureCurrentPayload()
        BackupCodec.encodeEncrypted(payload, passphrase)
    }

    suspend fun decodeBackupBytes(bytes: ByteArray, passphrase: CharArray?): BackupDecodeResult =
        withContext(Dispatchers.Default) {
            if (passphrase != null) {
                BackupCodec.decodeEncrypted(bytes, passphrase)
            } else {
                BackupCodec.decodePlainJson(bytes, format = BackupFormat.PLAIN_JSON)
            }
        }

    suspend fun isEncryptedBytes(bytes: ByteArray): Boolean = withContext(Dispatchers.Default) {
        BackupCodec.isEncryptedEnvelope(bytes)
    }

    suspend fun decodeSafetySnapshot(snapshotId: String): BackupDecodeResult =
        withContext(Dispatchers.IO) {
            snapshotStore.readAndValidate(snapshotId)
        }

    /**
     * Captures and verifies a Safety Snapshot if user data exists, then atomically replaces
     * financial tables and portable settings in a single Room transaction with FK checks active.
     */
    suspend fun replaceAll(validated: ValidatedBackup): ReplaceOrClearResult =
        withContext(Dispatchers.IO) {
            writeGate.withExclusiveAccess {
                val db = databaseHolder.requireOpenDatabase()
                val snapshotId = when (val snap = createSafetySnapshotIfNeeded(db)) {
                    is SnapshotStep.Skipped -> null
                    is SnapshotStep.Created -> snap.id
                    is SnapshotStep.Failed -> return@withExclusiveAccess ReplaceOrClearResult.SnapshotFailed(snap.message)
                }

                try {
                    db.withTransaction {
                        // Reverse dependency order delete.
                        db.scheduledPaymentDao().deleteAll()
                        db.expenseDao().deleteAll()
                        db.commitmentTemplateDao().deleteAll()
                        db.categoryDao().deleteAll()
                        db.monthlySalaryDao().deleteAll()

                        // Dependency order insert (parents inserted before self-referencing children).
                        db.categoryDao().insertAllExact(validated.categories.map { it.toEntity() })
                        db.commitmentTemplateDao().insertAllExact(validated.templates.map { it.toEntity() })
                        db.expenseDao().insertAllExact(validated.expenses.map { it.toEntity() })
                        val orderedPayments = validated.payments.sortedBy { if (it.parentInterestPaymentId == null) 0 else 1 }
                        db.scheduledPaymentDao().insertAllExact(orderedPayments.map { it.toEntity() })
                        db.monthlySalaryDao().insertAllExact(validated.salaries.map { it.toEntity() })

                        // Restore portable settings in the exact same transaction.
                        db.portableSettingsDao().upsert(validated.portableSettings.toEntity())
                    }
                    ReplaceOrClearResult.Success(snapshotId)
                } catch (t: Throwable) {
                    ReplaceOrClearResult.TransactionFailed(
                        "Restore failed and was rolled back (${t::class.java.simpleName}). Current data is intact.",
                    )
                }
            }
        }

    /**
     * Explicit user-confirmed recovery from an unreadable database state: preserves the old
     * unreadable DB file under a timestamped suffix, opens a fresh encrypted database with a
     * new Keystore-wrapped passphrase, and atomically loads the validated portable backup.
     */
    suspend fun restoreFromRecovery(validated: ValidatedBackup): ReplaceOrClearResult =
        withContext(Dispatchers.IO) {
            writeGate.withExclusiveAccess {
                val reopened = when (val state = databaseHolder.archiveUnreadableAndReopenForRecovery()) {
                    is DatabaseOpenState.Ready -> state.database
                    is DatabaseOpenState.RecoveryRequired ->
                        return@withExclusiveAccess ReplaceOrClearResult.TransactionFailed(state.reason)
                }

                try {
                    reopened.withTransaction {
                        reopened.scheduledPaymentDao().deleteAll()
                        reopened.expenseDao().deleteAll()
                        reopened.commitmentTemplateDao().deleteAll()
                        reopened.categoryDao().deleteAll()
                        reopened.monthlySalaryDao().deleteAll()
                        reopened.categoryDao().insertAllExact(validated.categories.map { it.toEntity() })
                        reopened.commitmentTemplateDao().insertAllExact(validated.templates.map { it.toEntity() })
                        reopened.expenseDao().insertAllExact(validated.expenses.map { it.toEntity() })
                        val orderedPayments = validated.payments.sortedBy { if (it.parentInterestPaymentId == null) 0 else 1 }
                        reopened.scheduledPaymentDao().insertAllExact(orderedPayments.map { it.toEntity() })
                        reopened.monthlySalaryDao().insertAllExact(validated.salaries.map { it.toEntity() })
                        reopened.portableSettingsDao().upsert(validated.portableSettings.toEntity())
                    }
                    ReplaceOrClearResult.Success(createdSnapshotId = null)
                } catch (t: Throwable) {
                    ReplaceOrClearResult.TransactionFailed(
                        "Recovery restore failed (${t::class.java.simpleName}). Your original unreadable file was preserved.",
                    )
                }
            }
        }

    /**
     * Clears active user data back to fresh-start starter categories and onboarding while
     * preserving local Safety Snapshots and device security credentials (PRD §6).
     */
    suspend fun clearAllData(): ReplaceOrClearResult =
        withContext(Dispatchers.IO) {
            writeGate.withExclusiveAccess {
                val db = databaseHolder.requireOpenDatabase()
                val snapshotId = when (val snap = createSafetySnapshotIfNeeded(db)) {
                    is SnapshotStep.Skipped -> null
                    is SnapshotStep.Created -> snap.id
                    is SnapshotStep.Failed -> return@withExclusiveAccess ReplaceOrClearResult.SnapshotFailed(snap.message)
                }

                try {
                    db.withTransaction {
                        db.scheduledPaymentDao().deleteAll()
                        db.expenseDao().deleteAll()
                        db.commitmentTemplateDao().deleteAll()
                        db.categoryDao().deleteAll()
                        db.monthlySalaryDao().deleteAll()

                        val sortCounters = mutableMapOf<String, Int>()
                        val seeded = StarterCategories.all.map { seed ->
                            val nextOrder = sortCounters.getOrDefault(seed.type.name, 0)
                            sortCounters[seed.type.name] = nextOrder + 1
                            CategoryEntity(
                                name = seed.name,
                                type = seed.type.name,
                                malayalamLabel = seed.malayalamLabel,
                                iconKey = seed.iconKey,
                                colorHex = seed.colorHex,
                                capPaise = null,
                                sortOrder = nextOrder,
                                isArchived = false,
                            )
                        }
                        db.categoryDao().insertAllExact(seeded)
                        // Reset portable settings back to onboarding defaults.
                        db.portableSettingsDao().upsert(PortableSettings().toEntity())
                    }
                    ReplaceOrClearResult.Success(snapshotId)
                } catch (t: Throwable) {
                    ReplaceOrClearResult.TransactionFailed(
                        "Clear failed and was rolled back (${t::class.java.simpleName}). Current data is intact.",
                    )
                }
            }
        }

    private suspend fun createSafetySnapshotIfNeeded(db: OutflowDatabase): SnapshotStep {
        val current = snapshotPayloadFromDb(db)
        if (!hasExistingUserData(current)) return SnapshotStep.Skipped
        return when (val result = snapshotStore.writeVerified(current)) {
            is SafetySnapshotWriteResult.Success -> SnapshotStep.Created(result.meta.id)
            is SafetySnapshotWriteResult.Failure -> SnapshotStep.Failed(result.message)
        }
    }

    private suspend fun snapshotPayloadFromDb(db: OutflowDatabase): BackupPayloadDto =
        db.withTransaction {
            val salaries = db.monthlySalaryDao().getAll().map { it.toDomain() }
            val categories = db.categoryDao().getAll().map { it.toDomain() }
            val templates = db.commitmentTemplateDao().getAll().map { it.toDomain() }
            val expenses = db.expenseDao().getAll().map { it.toDomain() }
            val payments = db.scheduledPaymentDao().getAll().map { it.toDomain() }
            val settings = db.portableSettingsDao().get()?.toDomain() ?: PortableSettings()
            BackupCodec.buildPayload(
                appVersion = BuildConfig.VERSION_NAME,
                exportedAtUtc = Instant.now(),
                salaries = salaries,
                categories = categories,
                templates = templates,
                expenses = expenses,
                payments = payments,
                portableSettings = settings,
            )
        }

    private sealed interface SnapshotStep {
        data object Skipped : SnapshotStep
        data class Created(val id: String) : SnapshotStep
        data class Failed(val message: String) : SnapshotStep
    }

    companion object {
        internal fun hasExistingUserData(payload: BackupPayloadDto): Boolean {
            val records = payload.records
            return records.expenses.isNotEmpty() ||
                records.templates.isNotEmpty() ||
                records.payments.isNotEmpty() ||
                records.monthlySalaries.isNotEmpty() ||
                records.portableSettings.onboardingCompleted ||
                records.categories.size > StarterCategories.all.size
        }
    }
}
