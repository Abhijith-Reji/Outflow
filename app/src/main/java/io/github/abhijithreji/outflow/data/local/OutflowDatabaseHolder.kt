package io.github.abhijithreji.outflow.data.local

import android.content.Context
import androidx.room.Room
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.abhijithreji.outflow.core.security.DatabaseKeyManager
import io.github.abhijithreji.outflow.core.security.DatabaseKeyResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Inject
import javax.inject.Singleton

sealed interface DatabaseOpenState {
    data class Ready(val database: OutflowDatabase) : DatabaseOpenState
    data class RecoveryRequired(val reason: String) : DatabaseOpenState
}

/**
 * Lazily opens the encrypted SQLCipher Room database without crashing at DI creation,
 * allowing startup UI to enter an explicit recovery state when key unwrap fails.
 * Never uses `fallbackToDestructiveMigration()`.
 */
@Singleton
class OutflowDatabaseHolder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val keyManager: DatabaseKeyManager,
) {
    private val mutex = Mutex()
    @Volatile
    private var cached: DatabaseOpenState.Ready? = null

    suspend fun open(): DatabaseOpenState = withContext(Dispatchers.IO) {
        cached?.let { return@withContext it }
        mutex.withLock {
            cached?.let { return@withLock it }
            when (val keyResult = keyManager.getOrCreatePassphrase()) {
                is DatabaseKeyResult.RecoveryRequired ->
                    DatabaseOpenState.RecoveryRequired(keyResult.reason)
                is DatabaseKeyResult.Ready -> {
                    val passphrase = keyResult.passphrase
                    try {
                        System.loadLibrary("sqlcipher")
                        val dbFile = keyManager.databaseFile()
                        dbFile.parentFile?.mkdirs()
                        val db = Room.databaseBuilder(
                            context,
                            OutflowDatabase::class.java,
                            dbFile.absolutePath,
                        )
                            .openHelperFactory(SupportOpenHelperFactory(passphrase.copyOf()))
                            .addMigrations(OutflowDatabase.MIGRATION_1_2)
                            .addCallback(OutflowDatabase.callback())
                            .build()
                        // Verify open & passphrase right away so corrupt/wrong key triggers recovery cleanly.
                        db.openHelper.writableDatabase
                        val ready = DatabaseOpenState.Ready(db)
                        cached = ready
                        ready
                    } catch (t: Throwable) {
                        DatabaseOpenState.RecoveryRequired(
                            "Unable to open encrypted local database (${t::class.java.simpleName}). Existing data has been preserved.",
                        )
                    } finally {
                        passphrase.fill(0)
                    }
                }
            }
        }
    }

    fun requireOpenDatabase(): OutflowDatabase =
        checkNotNull(cached) { "Database has not been opened yet." }.database

    /**
     * Archives an unreadable database file (and WAL/SHM sidecars) untouched with a timestamp
     * suffix, generates a fresh Keystore-wrapped passphrase, and opens a clean encrypted database
     * so an explicit user-confirmed portable backup restore can proceed (PRD §7).
     */
    suspend fun archiveUnreadableAndReopenForRecovery(): DatabaseOpenState = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching { cached?.database?.close() }
            cached = null

            val dbFile = keyManager.databaseFile()
            val ts = System.currentTimeMillis()
            val sidecars = listOf("", "-wal", "-shm", "-journal")
            for (suffix in sidecars) {
                val src = java.io.File(dbFile.parentFile, "${dbFile.name}$suffix")
                if (src.exists()) {
                    val dst = java.io.File(dbFile.parentFile, "${dbFile.name}.unreadable.$ts$suffix")
                    if (!src.renameTo(dst)) {
                        return@withLock DatabaseOpenState.RecoveryRequired(
                            "Could not preserve unreadable database file before recovery. Existing data is untouched.",
                        )
                    }
                }
            }

            when (val keyResult = keyManager.replaceKeyForRecovery()) {
                is DatabaseKeyResult.RecoveryRequired ->
                    DatabaseOpenState.RecoveryRequired(keyResult.reason)
                is DatabaseKeyResult.Ready -> {
                    val passphrase = keyResult.passphrase
                    try {
                        System.loadLibrary("sqlcipher")
                        dbFile.parentFile?.mkdirs()
                        val db = Room.databaseBuilder(
                            context,
                            OutflowDatabase::class.java,
                            dbFile.absolutePath,
                        )
                            .openHelperFactory(SupportOpenHelperFactory(passphrase.copyOf()))
                            .addMigrations(OutflowDatabase.MIGRATION_1_2)
                            .addCallback(OutflowDatabase.callback())
                            .build()
                        db.openHelper.writableDatabase
                        val ready = DatabaseOpenState.Ready(db)
                        cached = ready
                        ready
                    } catch (t: Throwable) {
                        DatabaseOpenState.RecoveryRequired(
                            "Unable to initialize recovered database (${t::class.java.simpleName}).",
                        )
                    } finally {
                        passphrase.fill(0)
                    }
                }
            }
        }
    }
}
