package io.github.abhijithreji.outflow.feature.backup

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.abhijithreji.outflow.data.backup.BackupConstants
import io.github.abhijithreji.outflow.data.backup.BackupDecodeResult
import io.github.abhijithreji.outflow.data.backup.BackupOperations
import io.github.abhijithreji.outflow.data.backup.ReplaceOrClearResult
import io.github.abhijithreji.outflow.data.backup.SafetySnapshotMeta
import io.github.abhijithreji.outflow.data.backup.ValidatedBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject

enum class BackupScreenMode {
    SETTINGS,
    ONBOARDING_RESTORE,
    RECOVERY_RESTORE,
}

data class PendingSafExport(
    val suggestedFileName: String,
    val mimeType: String,
    val bytes: ByteArray,
    val isEncrypted: Boolean,
)

data class BackupUiState(
    val lastBackupAtEpochMs: Long? = null,
    val snapshots: List<SafetySnapshotMeta> = emptyList(),
    val busyMessage: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val pendingSafExport: PendingSafExport? = null,
    val awaitingRestorePassphrase: Boolean = false,
    val pendingPreview: ValidatedBackup? = null,
    val pendingSnapshotId: String? = null,
    val restoreCompletedEvent: Boolean = false,
    val clearCompletedEvent: Boolean = false,
) {
    val isBusy: Boolean get() = busyMessage != null
}

@HiltViewModel
class BackupViewModel @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    private val backupOperations: BackupOperations,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    private var pendingEncryptedBytes: ByteArray? = null

    init {
        viewModelScope.launch {
            backupOperations.observeLastBackupTimestamp().collect { ts ->
                _uiState.update { it.copy(lastBackupAtEpochMs = ts) }
            }
        }
        refreshSnapshots()
    }

    fun refreshSnapshots() {
        viewModelScope.launch {
            val list = backupOperations.listSafetySnapshots()
            _uiState.update { it.copy(snapshots = list) }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun consumeRestoreCompletedEvent() {
        _uiState.update { it.copy(restoreCompletedEvent = false) }
    }

    fun consumeClearCompletedEvent() {
        _uiState.update { it.copy(clearCompletedEvent = false) }
    }

    fun prepareEncryptedExport(passphraseChars: CharArray, suggestedDate: String) {
        if (passphraseChars.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Passphrase cannot be empty.") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    busyMessage = "Encrypting backup (600,000 KDF iterations)…",
                    errorMessage = null,
                    statusMessage = null,
                )
            }
            try {
                val bytes = backupOperations.exportEncryptedBytes(passphraseChars)
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        pendingSafExport = PendingSafExport(
                            suggestedFileName = "outflow-backup-$suggestedDate.etbackup",
                            mimeType = "application/octet-stream",
                            bytes = bytes,
                            isEncrypted = true,
                        ),
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        errorMessage = "Could not encrypt backup (${t.message ?: t::class.java.simpleName}).",
                    )
                }
            } finally {
                passphraseChars.fill('\u0000')
            }
        }
    }

    fun preparePlainJsonExport(suggestedDate: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(busyMessage = "Preparing JSON backup…", errorMessage = null, statusMessage = null)
            }
            try {
                val bytes = backupOperations.exportPlainJsonBytes()
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        pendingSafExport = PendingSafExport(
                            suggestedFileName = "outflow-backup-$suggestedDate.json",
                            mimeType = "application/json",
                            bytes = bytes,
                            isEncrypted = false,
                        ),
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        errorMessage = "Could not prepare JSON backup (${t.message ?: t::class.java.simpleName}).",
                    )
                }
            }
        }
    }

    fun onExportDestinationSelected(uri: Uri?) {
        val pending = _uiState.value.pendingSafExport
        if (pending == null) return
        if (uri == null) {
            pending.bytes.fill(0)
            _uiState.update {
                it.copy(pendingSafExport = null, statusMessage = "Export cancelled. No file was written.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Saving backup file…", errorMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val out = appContext.contentResolver.openOutputStream(uri)
                        ?: error("Destination stream could not be opened.")
                    out.use { stream ->
                        stream.write(pending.bytes)
                        stream.flush()
                    }
                }
            }
            pending.bytes.fill(0)
            if (result.isSuccess) {
                val now = System.currentTimeMillis()
                backupOperations.recordBackupCompleted(now)
                val label = if (pending.isEncrypted) "Encrypted backup (.etbackup)" else "Plain JSON backup"
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        pendingSafExport = null,
                        statusMessage = "$label saved successfully.",
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        pendingSafExport = null,
                        errorMessage = "Could not save backup file (${result.exceptionOrNull()?.message ?: "write error"}). Please try again.",
                    )
                }
            }
        }
    }

    fun onImportUriSelected(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    busyMessage = "Reading selected file…",
                    errorMessage = null,
                    statusMessage = null,
                    pendingPreview = null,
                    awaitingRestorePassphrase = false,
                )
            }
            val bytes = readBoundedBytes(uri)
            if (bytes == null) {
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        errorMessage = "Could not read file or it exceeds the 20 MB backup limit. Your current data is intact.",
                    )
                }
                return@launch
            }
            if (backupOperations.isEncryptedBytes(bytes)) {
                pendingEncryptedBytes = bytes
                _uiState.update {
                    it.copy(busyMessage = null, awaitingRestorePassphrase = true)
                }
            } else {
                _uiState.update { it.copy(busyMessage = "Validating backup…") }
                when (val decoded = backupOperations.decodeBackupBytes(bytes, passphrase = null)) {
                    is BackupDecodeResult.Success -> _uiState.update {
                        it.copy(busyMessage = null, pendingPreview = decoded.backup, pendingSnapshotId = null)
                    }
                    is BackupDecodeResult.Failure -> _uiState.update {
                        it.copy(busyMessage = null, errorMessage = "${decoded.message} Current data is intact.")
                    }
                }
            }
        }
    }

    fun submitRestorePassphrase(passphraseChars: CharArray) {
        val bytes = pendingEncryptedBytes
        if (bytes == null) {
            passphraseChars.fill('\u0000')
            _uiState.update { it.copy(awaitingRestorePassphrase = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    busyMessage = "Decrypting and validating backup…",
                    errorMessage = null,
                )
            }
            val decoded = try {
                backupOperations.decodeBackupBytes(bytes, passphraseChars)
            } finally {
                passphraseChars.fill('\u0000')
            }
            when (decoded) {
                is BackupDecodeResult.Success -> {
                    pendingEncryptedBytes = null
                    _uiState.update {
                        it.copy(
                            busyMessage = null,
                            awaitingRestorePassphrase = false,
                            pendingPreview = decoded.backup,
                            pendingSnapshotId = null,
                        )
                    }
                }
                is BackupDecodeResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            busyMessage = null,
                            errorMessage = decoded.message,
                        )
                    }
                }
            }
        }
    }

    fun cancelRestorePassphrase() {
        pendingEncryptedBytes?.fill(0)
        pendingEncryptedBytes = null
        _uiState.update { it.copy(awaitingRestorePassphrase = false) }
    }

    fun selectSafetySnapshot(meta: SafetySnapshotMeta) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(busyMessage = "Verifying Safety Snapshot…", errorMessage = null, statusMessage = null)
            }
            when (val decoded = backupOperations.decodeSafetySnapshot(meta.id)) {
                is BackupDecodeResult.Success -> _uiState.update {
                    it.copy(busyMessage = null, pendingPreview = decoded.backup, pendingSnapshotId = meta.id)
                }
                is BackupDecodeResult.Failure -> _uiState.update {
                    it.copy(busyMessage = null, errorMessage = decoded.message)
                }
            }
        }
    }

    fun dismissPreview() {
        _uiState.update { it.copy(pendingPreview = null, pendingSnapshotId = null) }
    }

    fun confirmReplaceAll(mode: BackupScreenMode) {
        val validated = _uiState.value.pendingPreview ?: return
        viewModelScope.launch {
            val label = when (mode) {
                BackupScreenMode.RECOVERY_RESTORE -> "Archiving unreadable file and restoring backup…"
                BackupScreenMode.ONBOARDING_RESTORE -> "Restoring backup…"
                BackupScreenMode.SETTINGS -> "Creating Safety Snapshot and replacing data…"
            }
            _uiState.update { it.copy(busyMessage = label, errorMessage = null, statusMessage = null) }
            val result = if (mode == BackupScreenMode.RECOVERY_RESTORE) {
                backupOperations.restoreFromRecovery(validated)
            } else {
                backupOperations.replaceAll(validated)
            }
            val snapshots = if (mode == BackupScreenMode.RECOVERY_RESTORE) emptyList() else backupOperations.listSafetySnapshots()
            when (result) {
                is ReplaceOrClearResult.Success -> _uiState.update {
                    it.copy(
                        busyMessage = null,
                        pendingPreview = null,
                        pendingSnapshotId = null,
                        snapshots = snapshots,
                        statusMessage = "Restore completed successfully.",
                        restoreCompletedEvent = true,
                    )
                }
                is ReplaceOrClearResult.SnapshotFailed -> _uiState.update {
                    it.copy(
                        busyMessage = null,
                        pendingPreview = null,
                        pendingSnapshotId = null,
                        errorMessage = "${result.message} Replace all was aborted.",
                    )
                }
                is ReplaceOrClearResult.TransactionFailed -> _uiState.update {
                    it.copy(
                        busyMessage = null,
                        pendingPreview = null,
                        pendingSnapshotId = null,
                        errorMessage = result.message,
                    )
                }
            }
        }
    }

    fun confirmClearAll() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    busyMessage = "Creating Safety Snapshot and clearing active data…",
                    errorMessage = null,
                    statusMessage = null,
                )
            }
            val result = backupOperations.clearAllData()
            val snapshots = backupOperations.listSafetySnapshots()
            when (result) {
                is ReplaceOrClearResult.Success -> _uiState.update {
                    it.copy(
                        busyMessage = null,
                        snapshots = snapshots,
                        statusMessage = "All active data cleared. Local Safety Snapshots remain available.",
                        clearCompletedEvent = true,
                    )
                }
                is ReplaceOrClearResult.SnapshotFailed -> _uiState.update {
                    it.copy(
                        busyMessage = null,
                        errorMessage = "${result.message} Clear all was aborted.",
                    )
                }
                is ReplaceOrClearResult.TransactionFailed -> _uiState.update {
                    it.copy(
                        busyMessage = null,
                        errorMessage = result.message,
                    )
                }
            }
        }
    }

    private suspend fun readBoundedBytes(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val input = appContext.contentResolver.openInputStream(uri) ?: return@runCatching null
            input.use { stream ->
                val buffer = ByteArray(8192)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = stream.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > BackupConstants.MAX_BACKUP_BYTES) {
                        return@runCatching null
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    override fun onCleared() {
        pendingEncryptedBytes?.fill(0)
        pendingEncryptedBytes = null
        _uiState.value.pendingSafExport?.bytes?.fill(0)
        super.onCleared()
    }
}
