package io.github.abhijithreji.outflow

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.abhijithreji.outflow.core.designsystem.LocalScreenshotBlockingEnabled
import io.github.abhijithreji.outflow.core.designsystem.OutflowTheme
import io.github.abhijithreji.outflow.core.designsystem.resolveIsDark
import io.github.abhijithreji.outflow.core.security.AutoLockTimeout
import io.github.abhijithreji.outflow.data.reminder.DueReminderWorker
import io.github.abhijithreji.outflow.feature.backup.BackupRestoreScreen
import io.github.abhijithreji.outflow.feature.backup.BackupScreenMode
import io.github.abhijithreji.outflow.feature.lock.AppLockScreen
import io.github.abhijithreji.outflow.feature.lock.AppLockViewModel
import io.github.abhijithreji.outflow.feature.onboarding.OnboardingScreen
import io.github.abhijithreji.outflow.navigation.AppRootViewModel
import io.github.abhijithreji.outflow.navigation.AppStartupState
import io.github.abhijithreji.outflow.navigation.DatabaseRecoveryScreen
import io.github.abhijithreji.outflow.navigation.OutflowNavHost
import io.github.abhijithreji.outflow.navigation.StartupLoadingScreen

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val rootViewModel: AppRootViewModel by viewModels()
    private val appLockViewModel: AppLockViewModel by viewModels()
    private val pendingTemplateId = mutableStateOf<Long?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractReminderTemplateId(intent)
    }

    private fun extractReminderTemplateId(intent: Intent?) {
        if (intent != null && intent.hasExtra(DueReminderWorker.EXTRA_TEMPLATE_ID)) {
            val id = intent.getLongExtra(DueReminderWorker.EXTRA_TEMPLATE_ID, -1L)
            if (id > 0L) {
                pendingTemplateId.value = id
            }
            intent.removeExtra(DueReminderWorker.EXTRA_TEMPLATE_ID)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractReminderTemplateId(intent)
        // Enable screenshot blocking before any frame renders per PRD §7.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val uiState by rootViewModel.uiState.collectAsStateWithLifecycle()
            val appLockState by appLockViewModel.uiState.collectAsStateWithLifecycle()
            val blockingEnabled = uiState.settings.screenshotBlockingEnabled
            val isDark = resolveIsDark(uiState.settings.themeMode)
            val deepLinkTemplateId by pendingTemplateId
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(lifecycleOwner, uiState.settings.autoLockTimeoutKey) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> appLockViewModel.onAppBackgrounded()
                        Lifecycle.Event.ON_START -> appLockViewModel.onAppResumed(
                            AutoLockTimeout.fromKey(uiState.settings.autoLockTimeoutKey),
                        )
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            LaunchedEffect(blockingEnabled) {
                if (blockingEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            CompositionLocalProvider(LocalScreenshotBlockingEnabled provides blockingEnabled) {
                OutflowTheme(
                    themeMode = uiState.settings.themeMode,
                    fontScaleOption = uiState.settings.fontScale,
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        var showRecoveryRestore by remember { mutableStateOf(false) }
                        var showOnboardingRestore by remember { mutableStateOf(false) }

                        when (val startup = uiState.startupState) {
                            AppStartupState.Loading -> StartupLoadingScreen()
                            is AppStartupState.RecoveryRequired -> {
                                if (showRecoveryRestore) {
                                    BackupRestoreScreen(
                                        mode = BackupScreenMode.RECOVERY_RESTORE,
                                        onBack = { showRecoveryRestore = false },
                                        onRestoreComplete = {
                                            showRecoveryRestore = false
                                            rootViewModel.startStartupAndObserve()
                                        },
                                    )
                                } else {
                                    DatabaseRecoveryScreen(
                                        reason = startup.reason,
                                        onOpenRecoveryRestore = { showRecoveryRestore = true },
                                    )
                                }
                            }
                            AppStartupState.Ready -> {
                                if (!appLockState.initialized) {
                                    StartupLoadingScreen()
                                } else if (!uiState.settings.onboardingCompleted) {
                                    if (showOnboardingRestore) {
                                        BackupRestoreScreen(
                                            mode = BackupScreenMode.ONBOARDING_RESTORE,
                                            onBack = { showOnboardingRestore = false },
                                            onRestoreComplete = { showOnboardingRestore = false },
                                        )
                                    } else {
                                        OnboardingScreen(
                                            currentMonth = uiState.selectedMonth,
                                            onComplete = rootViewModel::completeOnboarding,
                                            onRestoreBackup = { showOnboardingRestore = true },
                                        )
                                    }
                                } else if (appLockState.isLocked) {
                                    AppLockScreen(
                                        uiState = appLockState,
                                        onUnlockWithPin = appLockViewModel::verifyAndUnlock,
                                        onBiometricSuccess = appLockViewModel::onBiometricUnlockSuccess,
                                        onForgotPinSuccess = appLockViewModel::beginResetAfterDeviceCredential,
                                        onCancelReset = appLockViewModel::cancelReset,
                                        onSaveResetPin = appLockViewModel::saveNewPin,
                                        onReportError = appLockViewModel::setError,
                                        onClearError = appLockViewModel::clearError,
                                    )
                                } else {
                                    OutflowNavHost(
                                        uiState = uiState,
                                        viewModel = rootViewModel,
                                        appLockViewModel = appLockViewModel,
                                        appLockState = appLockState,
                                        initialTemplateId = deepLinkTemplateId,
                                        onConsumedTemplateId = { pendingTemplateId.value = null },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
