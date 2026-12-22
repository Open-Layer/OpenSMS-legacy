package app.opensms.feature.gateway

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** The title of a group of options. */
@Composable
internal fun Section(title: String) {
    Text(
        text = title,
        modifier = Modifier.semantics { heading() }.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
internal fun Option(
    title: String,
    detail: String,
    onClick: () -> Unit,
    onClickLabel: String? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        modifier = Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick),
        supportingContent = { Text(detail) },
    )
}

@Composable
internal fun SwitchOption(
    title: String,
    detail: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
        supportingContent = { Text(detail) },
        // The whole row is the switch.
        trailingContent = { Switch(checked, onCheckedChange = null) },
    )
}

@Composable
internal fun Message(
    text: String,
    error: Boolean = false,
) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}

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

private const val MAX_DIGITS = 5
