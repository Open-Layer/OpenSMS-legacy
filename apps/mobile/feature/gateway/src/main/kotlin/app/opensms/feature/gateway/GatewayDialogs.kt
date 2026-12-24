package app.opensms.feature.gateway

import android.content.ClipData
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** @param detail what the number changes, if its title does not say it. */
@Composable
internal fun NumberDialog(
    title: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    detail: String? = null,
) {
    // Selected, so that what the user writes replaces it.
    val text = rememberTextFieldState(value.toString(), TextRange(0, value.toString().length))
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val chosen =
        text.text
            .toString()
            .toIntOrNull()
            ?.takeIf { it in range }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (detail != null) Text(detail)
                OutlinedTextField(
                    state = text,
                    modifier = Modifier.focusRequester(focus),
                    supportingText = { Text(stringResource(R.string.gateway_range, range.first, range.last)) },
                    isError = chosen == null,
                    inputTransformation = InputTransformation.maxLength(range.last.toString().length),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
            }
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

/**
 * @param hint an example, or what is used if the user does not write anything.
 * @param required whether the user has to write something.
 */
@Composable
internal fun TextDialog(
    title: String,
    value: String,
    hint: String,
    onChange: (String) -> Unit,
    onDismiss: () -> Unit,
    required: Boolean = false,
) {
    val text = rememberTextFieldState(value, TextRange(0, value.length))
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                state = text,
                modifier = Modifier.focusRequester(focus),
                placeholder = { Text(hint) },
                inputTransformation = InputTransformation.maxLength(MAX_TEXT),
                lineLimits = TextFieldLineLimits.SingleLine,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onChange(text.text.toString().trim())
                    onDismiss()
                },
                enabled = !required || text.text.isNotBlank(),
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

@Composable
internal fun NewKeyDialog(
    key: String,
    onDone: () -> Unit,
) = SecretDialog(
    title = stringResource(R.string.gateway_key_new),
    detail = stringResource(R.string.gateway_key_new_detail),
    label = stringResource(R.string.gateway_key),
    value = key,
    onDone = onDone,
)

/** What a system needs to know that OpenSMS sent an event. */
@Composable
internal fun NewSecretDialog(
    secret: String,
    onDone: () -> Unit,
) = SecretDialog(
    title = stringResource(R.string.gateway_secret_copy),
    detail = stringResource(R.string.gateway_secret_copy_detail),
    label = stringResource(R.string.gateway_secret),
    value = secret,
    onDone = onDone,
)

/** The only time that the value is visible. A touch outside does not close it. */
@Composable
private fun SecretDialog(
    title: String,
    detail: String,
    label: String,
    value: String,
    onDone: () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = {},
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(detail)
                SelectionContainer {
                    Text(
                        text = value,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.gateway_done)) } },
        dismissButton = {
            TextButton(onClick = { scope.launch { clipboard.copy(label, value, secret = true) } }) {
                Text(stringResource(R.string.gateway_copy))
            }
        },
    )
}

/** @param label what it is, for Android. */
@Composable
internal fun rememberCopy(label: String): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return { text ->
        scope.launch {
            clipboard.copy(label, text)
            // Android 13 and later already show what was copied.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, R.string.gateway_copied, Toast.LENGTH_SHORT).show()
            }
        }
    }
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

/** `ClipDescription.EXTRA_IS_SENSITIVE`, which exists since Android 13. */
private const val IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"

private const val MAX_TEXT = 40
