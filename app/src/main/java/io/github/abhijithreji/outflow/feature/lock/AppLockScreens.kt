package io.github.abhijithreji.outflow.feature.lock

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import io.github.abhijithreji.outflow.core.designsystem.SecureDialog
import io.github.abhijithreji.outflow.core.designsystem.SecureModalBottomSheet
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.security.AppLockEngine
import io.github.abhijithreji.outflow.core.security.SystemAuthHelper
import io.github.abhijithreji.outflow.feature.settings.OutflowMarkBadge
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun AppLockScreen(
    uiState: AppLockUiState,
    onUnlockWithPin: (String) -> Unit,
    onBiometricSuccess: () -> Unit,
    onForgotPinSuccess: () -> Unit,
    onCancelReset: () -> Unit,
    onSaveResetPin: suspend (pin: String, biometricEnabled: Boolean) -> Boolean,
    onReportError: (String) -> Unit,
    onClearError: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val haptics = LocalHapticFeedback.current
    val strongBioAvailable = remember(context) { SystemAuthHelper.isStrongBiometricAvailable(context) }

    val knownPinLength = uiState.pinLength.takeIf { it in 4..6 }
    val maxDigits = knownPinLength ?: 6

    var pin by remember { mutableStateOf("") }
    var promptLaunched by remember { mutableStateOf(false) }
    val shakeOffset = remember { Animatable(0f) }

    val legacyRecoveryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onForgotPinSuccess()
        } else {
            onReportError("Device credential check cancelled. App remains locked.")
        }
    }

    LaunchedEffect(uiState.errorTick) {
        if (uiState.errorTick > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            listOf(-18f, 18f, -12f, 12f, -6f, 6f, 0f).forEach { target ->
                shakeOffset.animateTo(target, animationSpec = tween(42))
            }
        }
    }

    LaunchedEffect(uiState.biometricEnabled, strongBioAvailable, uiState.isResettingPin) {
        if (!promptLaunched && !uiState.isResettingPin && uiState.biometricEnabled && strongBioAvailable && activity != null) {
            promptLaunched = true
            SystemAuthHelper.promptStrongBiometric(
                activity = activity,
                onSuccess = onBiometricSuccess,
                onFallbackOrCancel = {},
            )
        }
    }

    if (uiState.isResettingPin) {
        val scope = rememberCoroutineScope()
        AppLockResetContent(
            biometricAvailable = strongBioAvailable,
            defaultBiometric = uiState.biometricEnabled,
            isBusy = uiState.isBusy,
            onCancel = onCancelReset,
            onSave = { newPin, bio ->
                scope.launch { onSaveResetPin(newPin, bio) }
            },
        )
        return
    }

    val lockedOut = uiState.lockoutRemainingSec > 0
    val keypadEnabled = !lockedOut && !uiState.isBusy

    fun appendDigit(digit: String) {
        if (!keypadEnabled || pin.length >= maxDigits) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClearError()
        val next = pin + digit
        if (knownPinLength != null && next.length == knownPinLength) {
            pin = ""
            onUnlockWithPin(next)
        } else {
            pin = next
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 28.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(24.dp))
                OutflowMarkBadge(size = 56.dp)
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Outflow locked",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "App Lock",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Enter your PIN",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                Spacer(Modifier.height(4.dp))
                val ordinal = when (knownPinLength) {
                    4 -> "4th"
                    5 -> "5th"
                    6 -> "6th"
                    else -> null
                }
                Text(
                    text = if (ordinal != null) {
                        "Unlocks automatically on the $ordinal digit"
                    } else {
                        "Enter 4–6 digits and tap Unlock"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
                Box(modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) }) {
                    PinDotsRow(
                        length = pin.length,
                        totalDots = knownPinLength ?: pin.length.coerceAtLeast(4),
                        isError = uiState.errorMessage != null && !lockedOut,
                    )
                }
                Spacer(Modifier.height(12.dp))
                val helper = when {
                    lockedOut -> "Too many attempts · try again in ${uiState.lockoutRemainingSec}s"
                    uiState.isBusy -> "Unlocking..."
                    uiState.errorMessage != null -> uiState.errorMessage
                    else -> " "
                }
                Text(
                    text = helper,
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = if (lockedOut || uiState.errorMessage != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.height(24.dp),
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                )
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        row.forEach { digit ->
                            KeypadButton(
                                label = digit,
                                enabled = keypadEnabled && pin.length < maxDigits,
                                onClick = { appendDigit(digit) },
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (uiState.biometricEnabled && strongBioAvailable && activity != null) {
                        Surface(
                            onClick = {
                                SystemAuthHelper.promptStrongBiometric(
                                    activity = activity,
                                    onSuccess = onBiometricSuccess,
                                    onFallbackOrCancel = {},
                                )
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.size(68.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Fingerprint,
                                    contentDescription = "Unlock with biometric",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.size(68.dp))
                    }
                    KeypadButton(
                        label = "0",
                        enabled = keypadEnabled && pin.length < maxDigits,
                        onClick = { appendDigit("0") },
                    )
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            pin = pin.dropLast(1)
                        },
                        enabled = keypadEnabled && pin.isNotEmpty(),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(68.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = "Delete last digit",
                                tint = if (keypadEnabled && pin.isNotEmpty()) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                },
                            )
                        }
                    }
                }

                // Only shown for legacy PINs created before pinLength was recorded.
                if (knownPinLength == null) {
                    Spacer(Modifier.height(4.dp))
                    Button(
                        enabled = keypadEnabled && AppLockEngine.isValidPinFormat(pin),
                        onClick = {
                            val submitted = pin
                            pin = ""
                            onUnlockWithPin(submitted)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Text("Unlock")
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                }

                TextButton(
                    onClick = {
                        if (!SystemAuthHelper.isDeviceScreenLockSet(context)) {
                            onReportError("Android screen lock is disabled. Re-enable a device PIN, pattern, or password in Android Settings to recover.")
                            return@TextButton
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            if (activity != null) {
                                SystemAuthHelper.promptDeviceCredentialApi30(
                                    activity = activity,
                                    onSuccess = onForgotPinSuccess,
                                    onCancelOrFail = {
                                        onReportError("Device credential check cancelled. App remains locked.")
                                    },
                                )
                            }
                        } else {
                            val intent = SystemAuthHelper.createLegacyCredentialIntent(context)
                            if (intent != null) {
                                legacyRecoveryLauncher.launch(intent)
                            } else {
                                onReportError("Unable to open device credential check.")
                            }
                        }
                    },
                ) {
                    Text("Forgot PIN?")
                }
            }
        }
    }
}

@Composable
private fun AppLockResetContent(
    biometricAvailable: Boolean,
    defaultBiometric: Boolean,
    isBusy: Boolean,
    onCancel: () -> Unit,
    onSave: (String, Boolean) -> Unit,
) {
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var useBio by remember { mutableStateOf(defaultBiometric && biometricAvailable) }
    var error by remember { mutableStateOf<String?>(null) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Text("Create a new PIN", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
            Text(
                text = "Your device lock was verified. Set a new 4–6 digit Outflow PIN.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = pin1,
                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin1 = it; error = null } },
                label = { Text("New PIN (4–6 digits)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = pin2,
                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin2 = it; error = null } },
                label = { Text("Confirm new PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (biometricAvailable) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Allow strong biometric unlock", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = useBio, onCheckedChange = { useBio = it })
                }
            }
            if (error != null) {
                Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Button(
                enabled = !isBusy,
                onClick = {
                    when {
                        !AppLockEngine.isValidPinFormat(pin1) -> error = "Enter 4 to 6 digits."
                        pin1 != pin2 -> error = "PINs do not match."
                        else -> onSave(pin1, useBio)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(if (isBusy) "Saving..." else "Save new PIN")
            }
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun PinDotsRow(
    length: Int,
    totalDots: Int,
    isError: Boolean,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics { contentDescription = "$length of $totalDots digits entered" },
    ) {
        repeat(totalDots) { index ->
            val filled = index < length
            val dotSize by animateDpAsState(
                targetValue = if (filled) 16.dp else 13.dp,
                animationSpec = tween(120),
                label = "pin_dot_size",
            )
            val fillColor by animateColorAsState(
                targetValue = when {
                    isError -> MaterialTheme.colorScheme.error
                    filled -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.background
                },
                animationSpec = tween(120),
                label = "pin_dot_color",
            )
            val borderColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
            Box(
                modifier = Modifier
                    .size(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(fillColor)
                        .then(
                            if (!filled) Modifier.border(1.5.dp, borderColor, CircleShape) else Modifier,
                        ),
                )
            }
        }
    }
}

@Composable
private fun KeypadButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(68.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.headlineSmall.tabularNums().copy(fontWeight = FontWeight.Medium),
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppLockSetupSheet(
    title: String = "Set up App Lock",
    defaultBiometric: Boolean = false,
    onDismiss: () -> Unit,
    onSave: suspend (pin: String, biometricEnabled: Boolean) -> Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasDeviceLock = remember(context) { SystemAuthHelper.isDeviceScreenLockSet(context) }
    val bioAvailable = remember(context) { SystemAuthHelper.isStrongBiometricAvailable(context) }

    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var useBio by remember { mutableStateOf(defaultBiometric && bioAvailable) }
    var isSaving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    SecureModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
            if (!hasDeviceLock) {
                Text(
                    text = "Outflow App Lock requires an Android screen lock (PIN, pattern, or password) so you can recover if you forget your Outflow PIN.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Text("Open Android security settings")
                }
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Close") }
            } else {
                Text(
                    text = "Choose a 4–6 digit PIN. Unlocking automatically verifies once you enter all digits. If you forget your Outflow PIN, confirm your Android screen lock to reset it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = pin1,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin1 = it; error = null } },
                    label = { Text("PIN (4–6 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pin2,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin2 = it; error = null } },
                    label = { Text("Confirm PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (bioAvailable) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Strong biometric unlock", style = MaterialTheme.typography.titleSmall)
                            Text("With PIN fallback", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = useBio, onCheckedChange = { useBio = it })
                    }
                }
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Button(
                    enabled = !isSaving,
                    onClick = {
                        when {
                            !AppLockEngine.isValidPinFormat(pin1) -> error = "Enter 4 to 6 digits."
                            pin1 != pin2 -> error = "PINs do not match."
                            else -> {
                                isSaving = true
                                scope.launch {
                                    val saved = onSave(pin1, useBio)
                                    isSaving = false
                                    if (saved) onDismiss() else error = "Could not save PIN."
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(if (isSaving) "Saving..." else "Save PIN")
                }
            }
        }
    }
}

@Composable
fun AppLockVerifyDialog(
    title: String,
    pinLength: Int = 0,
    lockoutRemainingSec: Int,
    onDismiss: () -> Unit,
    onVerifyPin: suspend (String) -> Boolean,
    onVerified: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val knownLen = pinLength.takeIf { it in 4..6 }
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit(candidate: String) {
        if (busy || lockoutRemainingSec > 0) return
        busy = true
        scope.launch {
            val ok = onVerifyPin(candidate)
            busy = false
            if (ok) onVerified() else {
                pin = ""
                error = "Incorrect PIN."
            }
        }
    }

    SecureDialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { raw ->
                        val maxLen = knownLen ?: 6
                        if (raw.length <= maxLen && raw.all(Char::isDigit)) {
                            pin = raw
                            error = null
                            if (knownLen != null && raw.length == knownLen) {
                                submit(raw)
                            }
                        }
                    },
                    label = { Text(if (knownLen != null) "Current PIN ($knownLen digits)" else "Current Outflow PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    enabled = !busy && lockoutRemainingSec == 0,
                    isError = error != null || lockoutRemainingSec > 0,
                    supportingText = {
                        val msg = when {
                            lockoutRemainingSec > 0 -> "Locked out · wait ${lockoutRemainingSec}s"
                            busy -> "Checking..."
                            else -> error
                        }
                        if (msg != null) Text(msg)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
                    if (knownLen == null) {
                        Spacer(Modifier.size(8.dp))
                        Button(
                            enabled = !busy && lockoutRemainingSec == 0 && AppLockEngine.isValidPinFormat(pin),
                            onClick = { submit(pin) },
                        ) { Text(if (busy) "Checking..." else "Confirm") }
                    }
                }
            }
        }
    }
}
