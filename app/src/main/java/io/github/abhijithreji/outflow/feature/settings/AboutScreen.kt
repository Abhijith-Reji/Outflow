package io.github.abhijithreji.outflow.feature.settings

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhijithreji.outflow.BuildConfig
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.OutflowWordmark
import io.github.abhijithreji.outflow.core.designsystem.tabularNums

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
) {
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
                title = { Text("About Outflow") },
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    OutflowWordmark()
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleSmall.tabularNums().copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = BuildConfig.APPLICATION_ID,
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Offline-first personal expense tracker for India",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutflowCard {
                AboutSectionHeader(Icons.Default.Person, "Developer")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Abhijith Reji",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    text = "Released under the MIT License",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutflowCard {
                AboutSectionHeader(Icons.Default.CloudOff, "Offline & Privacy")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Outflow has no internet permission (android.permission.INTERNET is absent from the release manifest). No accounts, no cloud sync, no ads, and no analytics leave your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Note: AndroidX WorkManager automatically merges ACCESS_NETWORK_STATE, WAKE_LOCK, RECEIVE_BOOT_COMPLETED, and FOREGROUND_SERVICE for local due-reminder scheduling. Without INTERNET permission, the app cannot connect to any server.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutflowCard {
                AboutSectionHeader(Icons.Default.Storage, "Local Database & Security")
                Spacer(Modifier.height(8.dp))
                AboutRow("Database", "Room 2.8.5 (SQLite) + SQLCipher 4.22.0")
                AboutRow("Encryption key", "32-byte random key wrapped in Android Keystore (AES-256-GCM)")
                AboutRow("Local state", "Preferences DataStore (App Lock & reminder dedup)")
                AboutRow("Backups", "Encrypted .etbackup (PBKDF2 600k + AES-256-GCM) & plain JSON")
                AboutRow("App Lock", "4–6 digit PIN (PBKDF2 120k) + optional strong biometric")
            }

            OutflowCard {
                AboutSectionHeader(Icons.Default.Code, "Tech Stack")
                Spacer(Modifier.height(8.dp))
                AboutRow("Language", "Kotlin 2.3.21 · Coroutines 1.11.0 · KSP 2.3.16")
                AboutRow("UI", "Jetpack Compose · Material 3 (BOM 2026.09.00)")
                AboutRow("Architecture", "Hilt 2.61 · ViewModel · StateFlow · Navigation Compose")
                AboutRow("Background", "WorkManager 2.12.0 · Hilt Worker")
                AboutRow("Charts", "Vico Compose 3.4.0 (Donut & Cartesian)")
                AboutRow("Exports", "FastExcel 0.20.4 (.xlsx) · Kotlin CSV writer")
                AboutRow("Serialization", "kotlinx.serialization 1.11.0")
                AboutRow("Android SDK", "minSdk 26 · compileSdk 37 · targetSdk 37")
            }

            OutflowCard {
                Text(
                    text = "Open-source licenses",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(8.dp))
                Text("Outflow — MIT License", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Kotlin, Coroutines, Serialization, AndroidX, Material 3, Room, Hilt, WorkManager, Vico Compose, and FastExcel (org.dhatim:fastexcel) — Apache License 2.0.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "SQLCipher for Android (net.zetetic:sqlcipher-android) — BSD-style / Zetetic License.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AboutSectionHeader(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
