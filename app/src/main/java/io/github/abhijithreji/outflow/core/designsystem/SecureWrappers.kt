package io.github.abhijithreji.outflow.core.designsystem

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.SecureFlagPolicy

/**
 * Current screenshot-blocking preference provided at the root activity.
 * Defaults to `true` so separate Compose windows stay protected unless opted out.
 */
val LocalScreenshotBlockingEnabled = compositionLocalOf { true }

fun currentSecureFlagPolicy(blockingEnabled: Boolean): SecureFlagPolicy =
    if (blockingEnabled) SecureFlagPolicy.SecureOn else SecureFlagPolicy.SecureOff

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecureModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    shouldDismissOnBackPress: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val blockingEnabled = LocalScreenshotBlockingEnabled.current
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(
            securePolicy = currentSecureFlagPolicy(blockingEnabled),
            shouldDismissOnBackPress = shouldDismissOnBackPress,
        ),
        content = content,
    )
}

@Composable
fun SecureDialog(
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    usePlatformDefaultWidth: Boolean = true,
    content: @Composable () -> Unit,
) {
    val blockingEnabled = LocalScreenshotBlockingEnabled.current
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
            securePolicy = currentSecureFlagPolicy(blockingEnabled),
            usePlatformDefaultWidth = usePlatformDefaultWidth,
        ),
        content = content,
    )
}

@Composable
fun SecurePopup(
    alignment: Alignment = Alignment.TopStart,
    offset: IntOffset = IntOffset.Zero,
    onDismissRequest: (() -> Unit)? = null,
    focusable: Boolean = false,
    content: @Composable () -> Unit,
) {
    val blockingEnabled = LocalScreenshotBlockingEnabled.current
    Popup(
        alignment = alignment,
        offset = offset,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(
            focusable = focusable,
            securePolicy = currentSecureFlagPolicy(blockingEnabled),
        ),
        content = content,
    )
}
