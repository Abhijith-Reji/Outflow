package io.github.abhijithreji.outflow.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.abhijithreji.outflow.core.designsystem.MonthSelectorBar
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.OutflowEmptyState
import io.github.abhijithreji.outflow.core.designsystem.OutflowWordmark
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.feature.settings.SettingsScreen

enum class OutflowTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME("home", "Home", Icons.Default.Home),
    LEDGER("ledger", "Ledger", Icons.Default.ReceiptLong),
    COMMITMENTS("commitments", "Commitments", Icons.Default.CalendarMonth),
    REPORTS("reports", "Reports", Icons.Default.PieChart),
}

private const val ROUTE_SETTINGS = "settings"

@Composable
fun OutflowNavHost(
    uiState: AppRootUiState,
    viewModel: AppRootViewModel,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = OutflowTab.entries.any { it.route == currentRoute }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    OutflowTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = OutflowTab.HOME.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(OutflowTab.HOME.route) {
                Column(modifier = Modifier.fillMaxSize()) {
                    MonthSelectorBar(
                        monthKey = uiState.selectedMonth,
                        onPrevious = viewModel::selectPreviousMonth,
                        onNext = viewModel::selectNextMonth,
                        trailing = {
                            IconButton(onClick = { navController.navigate(ROUTE_SETTINGS) }) {
                                Icon(Icons.Default.Settings, contentDescription = "Open settings")
                            }
                        },
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutflowCard {
                            Text(
                                text = "Salary this month",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = uiState.selectedSalaryPaise?.let(Money::formatInr) ?: "Not set",
                                style = MaterialTheme.typography.headlineMedium.tabularNums().copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                        OutflowEmptyState(
                            title = "Home dashboard lands in Commit 1D",
                            body = "Encrypted storage, onboarding, theme, navigation, and screenshot blocking are live. Quick Add, Ledger, Categories, and full Home totals are next.",
                            action = {
                                Button(onClick = { navController.navigate(ROUTE_SETTINGS) }) {
                                    Text("Open Settings")
                                }
                            },
                        )
                    }
                }
            }

            composable(OutflowTab.LEDGER.route) {
                OutflowEmptyState(
                    title = "Ledger arrives in Commit 1D",
                    body = "Quick Add modal sheet, search, combined filters, cross-month edit, and Undo delete are next.",
                    icon = {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            composable(OutflowTab.COMMITMENTS.route) {
                OutflowEmptyState(
                    title = "Commitments arrive in Phase 3",
                    body = "Loan EMIs, recurring deposits, custom bills (Phase 3A), credit cards, gold loans, and local reminders (Phase 3B).",
                    icon = {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            composable(OutflowTab.REPORTS.route) {
                OutflowEmptyState(
                    title = "Reports arrive in Phase 4",
                    body = "Spending donut, six-month comparison, cap utilization, and Excel (.xlsx) / CSV exports via SAF.",
                    icon = {
                        Icon(
                            imageVector = Icons.Default.PieChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            composable(ROUTE_SETTINGS) {
                SettingsScreen(
                    selectedMonth = uiState.selectedMonth,
                    salaryPaise = uiState.selectedSalaryPaise,
                    activeCategoryCount = uiState.activeCategoryCount,
                    settings = uiState.settings,
                    onBack = { navController.popBackStack() },
                    onSaveSalary = viewModel::setSalaryForSelectedMonth,
                    onThemeModeChange = viewModel::setThemeMode,
                    onFontScaleChange = viewModel::setFontScale,
                    onMalayalamToggle = viewModel::setShowMalayalamLabels,
                    onScreenshotBlockingToggle = viewModel::setScreenshotBlockingEnabled,
                )
            }
        }
    }
}

@Composable
fun StartupLoadingScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OutflowWordmark()
    }
}

@Composable
fun DatabaseRecoveryScreen(reason: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(40.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Local data needs recovery",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = reason,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        OutflowCard {
            Text(
                text = "Your existing encrypted database file has not been modified or erased. Restore from a portable .etbackup file once backup/restore ships in Phase 2.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
