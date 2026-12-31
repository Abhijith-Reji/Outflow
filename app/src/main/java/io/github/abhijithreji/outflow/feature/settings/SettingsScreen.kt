package io.github.abhijithreji.outflow.feature.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import io.github.abhijithreji.outflow.data.reminder.DueReminderWorker
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.abhijithreji.outflow.BuildConfig
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.SecureDialog
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.core.money.MoneyParseError
import io.github.abhijithreji.outflow.core.money.MoneyParseResult
import io.github.abhijithreji.outflow.core.security.AutoLockTimeout
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.FontScaleOption
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.model.ThemeMode
import io.github.abhijithreji.outflow.feature.lock.AppLockUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    selectedMonth: MonthKey,
    salaryPaise: Long?,
    activeCategoryCount: Int,
    settings: PortableSettings,
    onBack: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenBackup: () -> Unit,
    onSaveSalary: (Long) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onFontScaleChange: (FontScaleOption) -> Unit,
    onMalayalamToggle: (Boolean) -> Unit,
    onScreenshotBlockingToggle: (Boolean) -> Unit,
    onRemindersToggle: (Boolean) -> Unit = {},
    onReminderLeadDaysChange: (Int) -> Unit = {},
    appLockState: AppLockUiState = AppLockUiState(),
    onAutoLockTimeoutChange: (String) -> Unit = {},
    onEnableAppLock: () -> Unit = {},
    onChangeAppLockPin: () -> Unit = {},
    onDisableAppLock: () -> Unit = {},
    onAppLockBiometricToggle: (Boolean) -> Unit = {},
    onOpenReportsExport: () -> Unit = {},
) {
    val context = LocalContext.current
    var showSalaryDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionDenied = !granted
        onRemindersToggle(granted)
    }
    val hasNotifPerm = DueReminderWorker.hasNotificationPermission(context)
    val channelBlocked = DueReminderWorker.isChannelBlocked(context)

    if (showLicensesDialog) {
        SecureDialog(onDismissRequest = { showLicensesDialog = false }) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(
                    modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Open-source licenses", style = MaterialTheme.typography.titleLarge)
                    Text("Outflow — MIT License", style = MaterialTheme.typography.titleSmall)
                    Text("Kotlin, Coroutines, Serialization, AndroidX, Material 3, Room, Hilt, WorkManager, Vico Compose, FastExcel (org.dhatim:fastexcel) — Apache License 2.0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("SQLCipher for Android (net.zetetic:sqlcipher-android) — BSD-style / Zetetic License", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showLicensesDialog = false }) { Text("Close") }
                    }
                }
            }
        }
    }

    if (showSalaryDialog) {
        SalaryEditDialog(
            month = selectedMonth,
            currentPaise = salaryPaise,
            onDismiss = { showSalaryDialog = false },
            onSave = {
                onSaveSalary(it)
                showSalaryDialog = false
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Settings") },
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
            OutflowCard {
                SettingsRow(
                    icon = Icons.Default.AccountBalanceWallet,
                    title = "Monthly salary",
                    subtitle = if (salaryPaise != null) {
                        "${Money.formatInr(salaryPaise)} for ${selectedMonth.displayLabel()}"
                    } else {
                        "Not set for ${selectedMonth.displayLabel()}"
                    },
                    onClick = { showSalaryDialog = true },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                SettingsRow(
                    icon = Icons.Default.Category,
                    title = "Categories",
                    subtitle = "$activeCategoryCount active · Caps & Malayalam labels",
                    onClick = onOpenCategories,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 14.dp),
                    ) {
                        Text(text = "Due reminders", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = when {
                                channelBlocked -> "Notification channel blocked in Android settings"
                                permissionDenied || (settings.remindersEnabled && !hasNotifPerm) ->
                                    "Permission off — dues remain visible inside Outflow"
                                settings.remindersEnabled -> "Generic lock-screen alerts enabled"
                                else -> "Best-effort local alerts before & on due dates"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.remindersEnabled && hasNotifPerm,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onRemindersToggle(wantEnabled)
                            }
                        },
                    )
                }
                if (settings.remindersEnabled || permissionDenied || channelBlocked) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Lead time (days before due)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 1, 2, 3, 5).forEach { days ->
                            FilterChip(
                                selected = settings.reminderLeadDays == days,
                                onClick = { onReminderLeadDaysChange(days) },
                                label = { Text(if (days == 0) "Due day" else "${days}d") },
                            )
                        }
                    }
                    if (!hasNotifPerm || channelBlocked) {
                        TextButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                context.startActivity(intent)
                            },
                        ) { Text("Open Android settings") }
                    }
                }
            }

            OutflowCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 14.dp),
                    ) {
                        Text(
                            text = "Screenshot blocking",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Hides Outflow from screenshots and Recents (FLAG_SECURE + modal sheets)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.screenshotBlockingEnabled,
                        onCheckedChange = onScreenshotBlockingToggle,
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "App Lock", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (appLockState.isEnabled) {
                                "PIN lock active · ${AutoLockTimeout.fromKey(settings.autoLockTimeoutKey).label}"
                            } else {
                                "Require a 4–6 digit PIN (or biometric) to open Outflow"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = appLockState.isEnabled,
                        onCheckedChange = { enable ->
                            if (enable) onEnableAppLock() else onDisableAppLock()
                        },
                    )
                }
                if (appLockState.isEnabled) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Auto-lock timeout",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AutoLockTimeout.entries.forEach { option ->
                            FilterChip(
                                selected = settings.autoLockTimeoutKey == option.key,
                                onClick = { onAutoLockTimeoutChange(option.key) },
                                label = { Text(option.label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Strong biometric unlock", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = appLockState.biometricEnabled,
                            onCheckedChange = onAppLockBiometricToggle,
                        )
                    }
                    TextButton(onClick = onChangeAppLockPin) {
                        Text("Change PIN")
                    }
                }
            }

            OutflowCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 14.dp),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Theme",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Text size",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    FontScaleOption.entries.forEach { option ->
                        FilterChip(
                            selected = settings.fontScale == option,
                            onClick = { onFontScaleChange(option) },
                            label = { Text(option.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Malayalam category labels",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Show optional labels such as പലചരക്ക്",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.showMalayalamLabels,
                        onCheckedChange = onMalayalamToggle,
                    )
                }
            }

            OutflowCard {
                SettingsRow(
                    icon = Icons.Default.CloudOff,
                    title = "Backup & restore",
                    subtitle = "Encrypted .etbackup, plain JSON, Safety Snapshots & Clear all",
                    onClick = onOpenBackup,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                SettingsRow(
                    icon = Icons.Default.AccountBalanceWallet,
                    title = "Export Excel / CSV reports",
                    subtitle = "Jump to Reports for ${selectedMonth.displayLabel()} exports",
                    onClick = onOpenReportsExport,
                )
            }

            OutflowCard {
                SettingsRow(
                    icon = Icons.Default.Info,
                    title = "About Outflow & Licenses",
                    subtitle = "v${BuildConfig.VERSION_NAME} · MIT License · 100% offline",
                    onClick = { showLicensesDialog = true },
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = BuildConfig.APPLICATION_ID,
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onClick != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SalaryEditDialog(
    month: MonthKey,
    currentPaise: Long?,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
) {
    var input by remember(currentPaise) {
        mutableStateOf(currentPaise?.let { Money.formatEditableRupees(it) } ?: "")
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    SecureDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "Salary for ${month.displayLabel()}",
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Applies to this month only. Earlier initialized months stay unchanged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        errorText = null
                    },
                    label = { Text("Salary (₹)") },
                    isError = errorText != null,
                    supportingText = {
                        Text(errorText ?: "₹0 is allowed as a configured salary.")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    Button(
                        onClick = {
                            when (val parsed = Money.parseRupeesToPaise(input, allowZero = true)) {
                                is MoneyParseResult.Success -> onSave(parsed.paise)
                                is MoneyParseResult.Error -> {
                                    errorText = when (parsed.reason) {
                                        MoneyParseError.TOO_MANY_DECIMALS -> "Use up to 2 decimal places."
                                        MoneyParseError.OVERFLOW -> "Amount is too large."
                                        else -> "Enter a valid non-negative rupee amount."
                                    }
                                }
                            }
                        },
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}
