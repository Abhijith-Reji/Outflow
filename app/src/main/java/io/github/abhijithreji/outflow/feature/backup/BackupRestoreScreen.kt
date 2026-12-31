package io.github.abhijithreji.outflow.feature.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.abhijithreji.outflow.core.designsystem.LocalOutflowColors
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.SecureDialog
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.data.backup.SafetySnapshotMeta
import io.github.abhijithreji.outflow.data.backup.ValidatedBackup
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    mode: BackupScreenMode,
    onBack: () -> Unit,
    onRestoreComplete: () -> Unit,
    onClearedToOnboarding: () -> Unit = {},
    viewModel: BackupViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = LocalOutflowColors.current
    val nestedInNavHost = mode == BackupScreenMode.SETTINGS

    var showEncryptedExportDialog by remember { mutableStateOf(false) }
    var showPlainJsonWarning by remember { mutableStateOf(false) }
    var showClearStage1 by remember { mutableStateOf(false) }
    var showClearStage2 by remember { mutableStateOf(false) }

    val createEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        viewModel.onExportDestinationSelected(uri)
    }

    val createJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        viewModel.onExportDestinationSelected(uri)
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        viewModel.onImportUriSelected(uri)
    }

    LaunchedEffect(state.pendingSafExport) {
        val pending = state.pendingSafExport ?: return@LaunchedEffect
        if (pending.isEncrypted) {
            createEncryptedLauncher.launch(pending.suggestedFileName)
        } else {
            createJsonLauncher.launch(pending.suggestedFileName)
        }
    }

    LaunchedEffect(state.restoreCompletedEvent) {
        if (state.restoreCompletedEvent) {
            viewModel.consumeRestoreCompletedEvent()
            if (mode != BackupScreenMode.SETTINGS) {
                onRestoreComplete()
            }
        }
    }

    LaunchedEffect(state.clearCompletedEvent) {
        if (state.clearCompletedEvent) {
            viewModel.consumeClearCompletedEvent()
            onClearedToOnboarding()
        }
    }

    if (showEncryptedExportDialog) {
        EncryptedExportDialog(
            onDismiss = { showEncryptedExportDialog = false },
            onConfirm = { chars ->
                showEncryptedExportDialog = false
                viewModel.prepareEncryptedExport(chars, LocalDate.now().toString())
            },
        )
    }

    if (showPlainJsonWarning) {
        PlainJsonWarningDialog(
            onDismiss = { showPlainJsonWarning = false },
            onExportPlain = {
                showPlainJsonWarning = false
                viewModel.preparePlainJsonExport(LocalDate.now().toString())
            },
        )
    }

    if (state.awaitingRestorePassphrase) {
        RestorePassphraseDialog(
            errorText = state.errorMessage,
            isBusy = state.isBusy,
            onDismiss = viewModel::cancelRestorePassphrase,
            onSubmit = viewModel::submitRestorePassphrase,
        )
    }

    state.pendingPreview?.let { preview ->
        RestorePreviewDialog(
            backup = preview,
            mode = mode,
            isBusy = state.isBusy,
            onDismiss = viewModel::dismissPreview,
            onConfirmReplace = { viewModel.confirmReplaceAll(mode) },
        )
    }

    if (showClearStage1) {
        ClearAllStage1Dialog(
            onDismiss = { showClearStage1 = false },
            onContinue = {
                showClearStage1 = false
                showClearStage2 = true
            },
        )
    }

    if (showClearStage2) {
        ClearAllStage2Dialog(
            onDismiss = { showClearStage2 = false },
            onConfirmClear = {
                showClearStage2 = false
                viewModel.confirmClearAll()
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (nestedInNavHost) WindowInsets(0, 0, 0, 0) else TopAppBarDefaults.windowInsets,
        topBar = {
            TopAppBar(
                windowInsets = if (nestedInNavHost) WindowInsets(0, 0, 0, 0) else TopAppBarDefaults.windowInsets,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !state.isBusy) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        when (mode) {
                            BackupScreenMode.SETTINGS -> "Backup & restore"
                            BackupScreenMode.ONBOARDING_RESTORE -> "Restore from backup"
                            BackupScreenMode.RECOVERY_RESTORE -> "Recover from backup"
                        },
                    )
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.busyMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            text = state.busyMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }

            if (state.statusMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semantic.savingsContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = semantic.savings)
                        Text(
                            text = state.statusMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = semantic.onSavingsContainer,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            }

            if (state.errorMessage != null && !state.awaitingRestorePassphrase) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semantic.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = semantic.error)
                        Text(
                            text = state.errorMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = semantic.onErrorContainer,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            }

            if (mode == BackupScreenMode.RECOVERY_RESTORE) {
                OutflowCard {
                    Text(
                        text = "Original file preserved",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Choosing a validated portable backup (.etbackup or .json) and confirming Replace all will archive your unreadable database file untouched before opening a fresh encrypted database.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (mode == BackupScreenMode.SETTINGS) {
                OutflowCard {
                    Text(
                        text = "Last successful backup",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = state.lastBackupAtEpochMs?.let(::formatEpochMs) ?: "No portable backup saved yet",
                        style = MaterialTheme.typography.titleMedium.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                    )
                }

                OutflowCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Export backup",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Prefer encrypted .etbackup files (AES-256-GCM + PBKDF2 600,000 iterations) so your backup stays protected outside Outflow. CSV and Excel reports export from Reports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            viewModel.clearMessages()
                            showEncryptedExportDialog = true
                        },
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Export encrypted (.etbackup)")
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            viewModel.clearMessages()
                            showPlainJsonWarning = true
                        },
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Export plain JSON (.json)")
                    }
                }
            }

            // Restore from portable file
            OutflowCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Restore from file",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Pick an Outflow .etbackup or .json backup. You will preview its timestamp and record counts before anything changes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        viewModel.clearMessages()
                        openDocumentLauncher.launch(arrayOf("*/*"))
                    },
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Choose backup file")
                }
            }

            // Local Safety Snapshots (not shown in Recovery mode since Keystore DB is unreadable)
            if (mode != BackupScreenMode.RECOVERY_RESTORE) {
                OutflowCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Safety Snapshots",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "App-private encrypted rollback copies created before Replace all or Clear all (keeps last 2). Installation-bound — keep a portable .etbackup for reinstalls or a new phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    if (state.snapshots.isEmpty()) {
                        Text(
                            text = "No Safety Snapshots yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.snapshots.forEachIndexed { idx, snap ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                            SnapshotRow(
                                meta = snap,
                                enabled = !state.isBusy,
                                onRestore = { viewModel.selectSafetySnapshot(snap) },
                            )
                        }
                    }
                }
            }

            if (mode == BackupScreenMode.SETTINGS) {
                OutflowCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = semantic.error)
                        Text(
                            text = "Clear all data",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = semantic.error,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Resets active records and returns to onboarding. A verified Safety Snapshot is captured first and kept locally; exported SAF backups remain where you saved them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            viewModel.clearMessages()
                            showClearStage1 = true
                        },
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Clear all data")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SnapshotRow(
    meta: SafetySnapshotMeta,
    enabled: Boolean,
    onRestore: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onRestore)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatEpochMs(meta.createdAtEpochMs),
                style = MaterialTheme.typography.titleSmall.tabularNums(),
            )
            Text(
                text = "${meta.sizeBytes} bytes · Encrypted local copy",
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onRestore, enabled = enabled) {
            Text("Preview")
        }
    }
}

@Composable
private fun EncryptedExportDialog(
    onDismiss: () -> Unit,
    onConfirm: (CharArray) -> Unit,
) {
    var pass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var acknowledged by remember { mutableStateOf(false) }

    val mismatch = confirmPass.isNotEmpty() && pass != confirmPass
    val canExport = pass.length >= 8 && pass == confirmPass && acknowledged

    SecureDialog(onDismissRequest = onDismiss, usePlatformDefaultWidth = false) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Encrypt backup (.etbackup)", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Use a long, unique passphrase. Key derivation runs with PBKDF2-HMAC-SHA256 (600,000 iterations).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("Passphrase (min 8 characters)") },
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (visible) "Hide passphrase" else "Show passphrase",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it },
                    label = { Text("Confirm passphrase") },
                    isError = mismatch,
                    supportingText = if (mismatch) {
                        { Text("Passphrases do not match.") }
                    } else null,
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { acknowledged = !acknowledged },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = acknowledged, onCheckedChange = { acknowledged = it })
                    Text(
                        text = "I understand a forgotten passphrase cannot be recovered.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.size(8.dp))
                    Button(
                        enabled = canExport,
                        onClick = {
                            val chars = pass.toCharArray()
                            pass = ""
                            confirmPass = ""
                            onConfirm(chars)
                        },
                    ) {
                        Text("Encrypt & save")
                    }
                }
            }
        }
    }
}

@Composable
private fun PlainJsonWarningDialog(
    onDismiss: () -> Unit,
    onExportPlain: () -> Unit,
) {
    val semantic = LocalOutflowColors.current
    SecureDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = semantic.warning)
                    Text(
                        "Plaintext backup warning",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                Text(
                    text = "A .json backup is NOT encrypted. Anyone with access to the file can read your salary, categories, and ledger entries. Use encrypted .etbackup whenever possible.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.size(8.dp))
                    Button(onClick = onExportPlain) { Text("Export unencrypted") }
                }
            }
        }
    }
}

@Composable
private fun RestorePassphraseDialog(
    errorText: String?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (CharArray) -> Unit,
) {
    var pass by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    SecureDialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Enter backup passphrase", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("Passphrase") },
                    isError = errorText != null,
                    supportingText = errorText?.let { { Text(it) } },
                    singleLine = true,
                    enabled = !isBusy,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (visible) "Hide passphrase" else "Show passphrase",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
                    Spacer(Modifier.size(8.dp))
                    Button(
                        enabled = !isBusy && pass.isNotEmpty(),
                        onClick = {
                            val chars = pass.toCharArray()
                            pass = ""
                            onSubmit(chars)
                        },
                    ) {
                        Text(if (isBusy) "Decrypting…" else "Unlock & preview")
                    }
                }
            }
        }
    }
}

@Composable
private fun RestorePreviewDialog(
    backup: ValidatedBackup,
    mode: BackupScreenMode,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmReplace: () -> Unit,
) {
    val p = backup.preview
    val semantic = LocalOutflowColors.current
    SecureDialog(onDismissRequest = { if (!isBusy) onDismiss() }, usePlatformDefaultWidth = false) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Preview restore", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${p.format.label} · Schema v${p.dataSchemaVersion} · App ${p.appVersion}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Exported: ${formatIsoUtc(p.exportedAtUtc)}",
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PreviewCountRow("Monthly salaries", p.salaryCount)
                PreviewCountRow("Categories", p.categoryCount)
                PreviewCountRow("Ledger entries", p.expenseCount)
                PreviewCountRow("Commitment templates", p.templateCount)
                PreviewCountRow("Scheduled payments", p.paymentCount)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = when (mode) {
                        BackupScreenMode.SETTINGS -> "Confirming Replace all creates a verified local Safety Snapshot first, then replaces all records and portable settings atomically."
                        BackupScreenMode.ONBOARDING_RESTORE -> "Replaces the empty setup with this backup and portable settings."
                        BackupScreenMode.RECOVERY_RESTORE -> "Archives the unreadable DB file untouched, opens a fresh encrypted database, and loads this backup."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.warning,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
                    Spacer(Modifier.size(8.dp))
                    Button(onClick = onConfirmReplace, enabled = !isBusy) {
                        Text(if (isBusy) "Restoring…" else "Replace all")
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewCountRow(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            count.toString(),
            style = MaterialTheme.typography.bodyMedium.tabularNums().copy(fontWeight = FontWeight.SemiBold),
        )
    }
}

@Composable
private fun ClearAllStage1Dialog(
    onDismiss: () -> Unit,
    onContinue: () -> Unit,
) {
    SecureDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Clear all active data?", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "This removes all monthly salaries, custom categories, and ledger entries, resets preferences, and returns you to onboarding. Local Safety Snapshots and exported SAF files remain available.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.size(8.dp))
                    Button(onClick = onContinue) { Text("Continue") }
                }
            }
        }
    }
}

@Composable
private fun ClearAllStage2Dialog(
    onDismiss: () -> Unit,
    onConfirmClear: () -> Unit,
) {
    val semantic = LocalOutflowColors.current
    SecureDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Final confirmation", style = MaterialTheme.typography.titleLarge, color = semantic.error)
                Text(
                    text = "A verified encrypted Safety Snapshot will be created before anything is erased. If that snapshot fails, active data remains untouched. Clear all data now?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.size(8.dp))
                    Button(
                        onClick = onConfirmClear,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text("Clear all data")
                    }
                }
            }
        }
    }
}

private fun formatEpochMs(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(TIMESTAMP_FORMAT)

private fun formatIsoUtc(isoUtc: String): String = runCatching {
    Instant.parse(isoUtc).atZone(ZoneId.systemDefault()).format(TIMESTAMP_FORMAT)
}.getOrDefault(isoUtc)
