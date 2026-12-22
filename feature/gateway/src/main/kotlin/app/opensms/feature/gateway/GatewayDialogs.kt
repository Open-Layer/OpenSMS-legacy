package app.opensms.feature.gateway

import android.content.ClipData
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
internal fun PortDialog(
    port: Int,
    onChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val ports = GatewayOptions.PORTS
    // Selected, so that what the user writes replaces it.
    val text = rememberTextFieldState(port.toString(), TextRange(0, port.toString().length))
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val chosen =
        text.text
            .toString()
            .toIntOrNull()
            ?.takeIf { it in ports }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gateway_port)) },
        text = {
            OutlinedTextField(
                state = text,
                modifier = Modifier.focusRequester(focus),
                supportingText = { Text(stringResource(R.string.gateway_port_range, ports.first, ports.last)) },
                isError = chosen == null,
                inputTransformation = InputTransformation.maxLength(MAX_DIGITS),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                lineLimits = TextFieldLineLimits.SingleLine,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (chosen != null) onChange(chosen)
                    onDismiss()
                },
                enabled = chosen != null,
            ) { Text(stringResource(R.string.gateway_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.gateway_cancel)) } },
    )
}

/** Asks before doing something that the user must understand. */
@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    action: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
            ) { Text(action) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.gateway_cancel)) } },
    )
}

/** The only time that the token is visible. A touch outside does not close it. */
@Composable
internal fun NewTokenDialog(
    token: String,
    onDone: () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.gateway_token)
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.gateway_token_new)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.gateway_token_new_detail))
                SelectionContainer {
                    Text(
                        text = token,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.gateway_done)) } },
        dismissButton = {
            TextButton(onClick = { scope.launch { clipboard.copy(label, token, secret = true) } }) {
                Text(stringResource(R.string.gateway_copy))
            }
        },
    )
}

/** @param secret whether Android has to hide it in the preview of what the user copied. */
internal suspend fun Clipboard.copy(
    label: String,
    text: String,
    secret: Boolean = false,
) {
    val clip = ClipData.newPlainText(label, text)
    if (secret) clip.description.extras = PersistableBundle().apply { putBoolean(IS_SENSITIVE, true) }
    setClipEntry(ClipEntry(clip))
}

private const val MAX_DIGITS = 5

/** `ClipDescription.EXTRA_IS_SENSITIVE`, which exists since Android 13. */
private const val IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
