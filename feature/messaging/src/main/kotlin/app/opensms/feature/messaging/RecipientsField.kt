package app.opensms.feature.messaging

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.opensms.core.model.ContactNumber

/**
 * The people that the message is for, with a field to add more by name or by number.
 *
 * @param onAdd the user wrote a number.
 * @param onPick the user wants to choose in the contacts app.
 */
@Composable
internal fun RecipientsField(
    recipients: Recipients,
    search: TextFieldState,
    onAdd: (ContactNumber) -> Unit,
    onPick: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    OnFirstOpening { focus.requestFocus() }
    val scroll = rememberScrollState()
    // The field is after the last person.
    LaunchedEffect(recipients.all.size, scroll.maxValue) { scroll.animateScrollTo(scroll.maxValue) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        FieldLabel(stringResource(R.string.new_message_to), Modifier.heightIn(min = LINE).wrapContentHeight())
        FlowRow(
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = LINE, max = LINE * MAX_LINES)
                    .verticalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            recipients.all.forEach { recipient ->
                RecipientChip(recipient.name, onRemove = { recipients.remove(recipient) })
            }
            if (recipients.full) {
                FieldLabel(stringResource(R.string.new_message_limit, Recipients.MAX))
            } else {
                NumberField(
                    search = search,
                    hint = if (recipients.all.isEmpty()) stringResource(R.string.new_message_recipient) else "",
                    onAdd = onAdd,
                    onRemoveLast = { recipients.all.lastOrNull()?.let(recipients::remove) },
                    modifier = Modifier.weight(1f).widthIn(min = 120.dp).focusRequester(focus),
                )
            }
        }
        if (!recipients.full) {
            FilledTonalIconButton(onClick = onPick, modifier = Modifier.padding(vertical = 4.dp)) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.new_message_pick))
            }
        }
    }
}

@Composable
internal fun FieldLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun RecipientChip(
    name: String,
    onRemove: () -> Unit,
) {
    val remove = stringResource(R.string.new_message_remove)
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.widthIn(max = 220.dp),
        trailingIcon = { Icon(painterResource(R.drawable.ic_close), remove, Modifier.size(18.dp)) },
    )
}

/** @param onRemoveLast the user deletes, but there is no text to delete. */
@Composable
private fun NumberField(
    search: TextFieldState,
    hint: String,
    onAdd: (ContactNumber) -> Unit,
    onRemoveLast: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.new_message_recipient)
    val colors = MaterialTheme.colorScheme

    fun addNumber(): Unit? {
        val number = search.text.toString().toRecipient()
        return number?.let(onAdd)
    }
    BasicTextField(
        state = search,
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .semantics { contentDescription = label }
                // A number is ready when the user goes on to write the message.
                .onFocusChanged { if (!it.isFocused) addNumber() }
                .onPreviewKeyEvent { event ->
                    val delete = event.type == KeyEventType.KeyDown && event.key == Key.Backspace
                    (delete && search.text.isEmpty()).also { if (it) onRemoveLast() }
                },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        onKeyboardAction = { hideKeyboard -> addNumber() ?: hideKeyboard() },
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(colors.primary),
        decorator = { field ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (search.text.isEmpty()) FieldLabel(hint)
                field()
            }
        },
    )
}

/** Height of a line of people, and how many are visible at once. */
private val LINE = 56.dp
private const val MAX_LINES = 3
