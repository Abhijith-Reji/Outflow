package io.github.abhijithreji.outflow.feature.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.OutflowWordmark
import io.github.abhijithreji.outflow.core.designsystem.SecureDialog
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.core.money.MoneyParseError
import io.github.abhijithreji.outflow.core.money.MoneyParseResult
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.StarterCategories

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    currentMonth: MonthKey,
    onComplete: (initialSalaryPaise: Long?) -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var salaryInput by rememberSaveable { mutableStateOf("") }
    var salaryError by rememberSaveable { mutableStateOf<String?>(null) }
    var showRestoreNotice by rememberSaveable { mutableStateOf(false) }

    if (showRestoreNotice) {
        SecureDialog(onDismissRequest = { showRestoreNotice = false }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "Restore from backup",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Encrypted (.etbackup) and plain JSON backup restore arrives in Phase 2, before you enter real financial data.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(onClick = { showRestoreNotice = false }) {
                            Text("OK")
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (step > 0) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                    navigationIcon = {
                        IconButton(onClick = { step -= 1 }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Text(
                            text = when (step) {
                                1 -> "Monthly salary"
                                else -> "Starter categories"
                            },
                        )
                    },
                    actions = {
                        Text(
                            text = "${step + 1} of 3",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 16.dp),
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        when (step) {
            0 -> WelcomeStep(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                onStartSetup = { step = 1 },
                onRestoreClick = { showRestoreNotice = true },
            )
            1 -> SalaryStep(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                currentMonth = currentMonth,
                salaryInput = salaryInput,
                errorText = salaryError,
                onInputChange = {
                    salaryInput = it
                    salaryError = null
                },
                onContinue = {
                    if (salaryInput.isBlank()) {
                        salaryError = "Enter a salary amount or tap Skip for now."
                    } else {
                        when (val parsed = Money.parseRupeesToPaise(salaryInput, allowZero = true)) {
                            is MoneyParseResult.Success -> {
                                salaryError = null
                                step = 2
                            }
                            is MoneyParseResult.Error -> {
                                salaryError = when (parsed.reason) {
                                    MoneyParseError.TOO_MANY_DECIMALS -> "Use up to 2 decimal places."
                                    MoneyParseError.OVERFLOW -> "Amount is too large."
                                    else -> "Enter a valid non-negative rupee amount."
                                }
                            }
                        }
                    }
                },
                onSkip = {
                    salaryInput = ""
                    salaryError = null
                    step = 2
                },
            )
            else -> CategoriesReviewStep(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                hasSalary = salaryInput.isNotBlank(),
                salaryDisplay = if (salaryInput.isNotBlank()) {
                    (Money.parseRupeesToPaise(salaryInput, allowZero = true) as? MoneyParseResult.Success)
                        ?.let { Money.formatInr(it.paise) }
                } else {
                    null
                },
                onFinish = {
                    val paise = if (salaryInput.isBlank()) {
                        null
                    } else {
                        (Money.parseRupeesToPaise(salaryInput, allowZero = true) as? MoneyParseResult.Success)?.paise
                    }
                    onComplete(paise)
                },
            )
        }
    }
}

@Composable
private fun WelcomeStep(
    modifier: Modifier = Modifier,
    onStartSetup: () -> Unit,
    onRestoreClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Spacer(modifier = Modifier.height(24.dp))
            OutflowWordmark()
            Spacer(modifier = Modifier.height(32.dp))
            Text(
                text = "Know what is safe to spend this month.",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Track salary, daily expenses, EMIs, gold loans, RDs, and credit card bills in an encrypted offline ledger on your phone.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(28.dp))
            OutflowCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.padding(start = 14.dp)) {
                        Text(
                            text = "Offline & encrypted",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Your records stay on your device. No cloud sync, no bank scraping, no ads.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutflowCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.padding(start = 14.dp)) {
                        Text(
                            text = "Built for Indian obligations",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Separates monthly spending from card settlements, EMIs, RDs, and gold loan interest.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.padding(top = 32.dp)) {
            Button(
                onClick = onStartSetup,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Set up Outflow")
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onRestoreClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Restore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text("Restore from backup")
            }
        }
    }
}

@Composable
private fun SalaryStep(
    modifier: Modifier = Modifier,
    currentMonth: MonthKey,
    salaryInput: String,
    errorText: String?,
    onInputChange: (String) -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit,
) {
    Column(
        modifier = modifier
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                text = "Start with your monthly salary",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "For ${currentMonth.displayLabel()}. Later uninitialized months inherit this value, and editing one month never changes earlier ones.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(24.dp))
            OutlinedTextField(
                value = salaryInput,
                onValueChange = onInputChange,
                label = { Text("Monthly salary (₹)") },
                placeholder = { Text("e.g. 50000") },
                isError = errorText != null,
                supportingText = {
                    Text(
                        text = errorText
                            ?: "₹0 is a valid configured salary. Skip to leave salary unset until later.",
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Column(modifier = Modifier.padding(top = 24.dp)) {
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Continue")
            }
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = onSkip,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("Skip for now")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoriesReviewStep(
    modifier: Modifier = Modifier,
    hasSalary: Boolean,
    salaryDisplay: String?,
    onFinish: () -> Unit,
) {
    Column(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                text = "15 starter categories ready",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "You can rename, add caps, enable Malayalam labels, or archive categories anytime in Settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            CategoryType.entries.forEach { type ->
                Text(
                    text = type.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StarterCategories.all
                        .filter { it.type == type }
                        .forEach { seed ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text(
                                    text = seed.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            OutflowCard {
                Text(
                    text = if (hasSalary && salaryDisplay != null) {
                        "Starting salary: $salaryDisplay"
                    } else {
                        "Starting salary: Not set (you can set it on Home)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Due reminders (Phase 3B) and optional App Lock (Phase 4) can be enabled later from Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Button(
            onClick = onFinish,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp, bottom = 8.dp)
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text("Finish setup")
        }
    }
}
