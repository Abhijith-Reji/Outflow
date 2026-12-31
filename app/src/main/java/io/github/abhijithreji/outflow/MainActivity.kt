package io.github.abhijithreji.outflow

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.abhijithreji.outflow.core.designsystem.LocalScreenshotBlockingEnabled
import io.github.abhijithreji.outflow.core.designsystem.OutflowTheme
import io.github.abhijithreji.outflow.core.designsystem.resolveIsDark
import io.github.abhijithreji.outflow.feature.onboarding.OnboardingScreen
import io.github.abhijithreji.outflow.navigation.AppRootViewModel
import io.github.abhijithreji.outflow.navigation.AppStartupState
import io.github.abhijithreji.outflow.navigation.DatabaseRecoveryScreen
import io.github.abhijithreji.outflow.navigation.OutflowNavHost
import io.github.abhijithreji.outflow.navigation.StartupLoadingScreen

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val rootViewModel: AppRootViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Enable screenshot blocking before any frame renders per PRD §7.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val uiState by rootViewModel.uiState.collectAsStateWithLifecycle()
            val blockingEnabled = uiState.settings.screenshotBlockingEnabled
            val isDark = resolveIsDark(uiState.settings.themeMode)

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
                        when (val startup = uiState.startupState) {
                            AppStartupState.Loading -> StartupLoadingScreen()
                            is AppStartupState.RecoveryRequired -> DatabaseRecoveryScreen(startup.reason)
                            AppStartupState.Ready -> {
                                if (!uiState.settings.onboardingCompleted) {
                                    OnboardingScreen(
                                        currentMonth = uiState.selectedMonth,
                                        onComplete = rootViewModel::completeOnboarding,
                                    )
                                } else {
                                    OutflowNavHost(uiState = uiState, viewModel = rootViewModel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
