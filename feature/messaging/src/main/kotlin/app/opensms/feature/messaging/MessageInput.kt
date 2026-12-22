package app.opensms.feature.messaging

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.opensms.core.model.SimCard

/**
 * @param sim `null` if it is chosen in another place of the screen.
 * @param enabled `false` while the previous message is being accepted, or if there is nobody to send it to.
 * @param recipients how many people receive a separate message.
 */
@Composable
internal fun MessageInput(
    draft: TextFieldState,
    sim: SimChoice?,
    simulated: Boolean,
    enabled: Boolean,
    countParts: (String) -> Int,
    onSelectSim: (SimCard) -> Unit,
    onSend: () -> Unit,
    recipients: Int = 1,
) {
    val parts by remember { derivedStateOf { countParts(draft.text.toString()) } }
    val empty by remember { derivedStateOf { draft.text.isBlank() } }
    InputBar {
        if (simulated) Hint(stringResource(R.string.send_simulated))
        val choose = sim != null && sim.sims.size > 1
        if (choose || parts > 1 || recipients > 1) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { if (choose) SimSelector(sim, onSelectSim) }
                Cost(parts, recipients)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                state = draft,
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.send_placeholder)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = MAX_LINES),
                shape = RoundedCornerShape(24.dp),
            )
            FilledIconButton(onClick = onSend, enabled = enabled && !empty) {
                Icon(painterResource(R.drawable.ic_send), stringResource(R.string.send))
            }
        }
    }
}

/** The carrier charges each SMS, so the user must know how many they are. */
@Composable
private fun Cost(
    parts: Int,
    recipients: Int,
) {
    if (recipients > 1) {
        val total = parts.coerceAtLeast(1) * recipients
        Hint(stringResource(R.string.send_separately, total), Modifier.fillMaxWidth())
    } else if (parts > 1) {
        Hint(pluralStringResource(R.plurals.send_parts, parts, parts))
    }
}

@Composable
internal fun SimSelector(
    choice: SimChoice,
    onSelect: (SimCard) -> Unit,
    label: @Composable (SimCard) -> Unit = { Text(stringResource(R.string.send_with, it.label())) },
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
            choice.selected?.let { label(it) }
            Icon(painterResource(R.drawable.ic_expand), contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choice.sims.forEach { sim ->
                DropdownMenuItem(
                    text = { Text(sim.label()) },
                    onClick = {
                        open = false
                        onSelect(sim)
                    },
                )
            }
        }
    }
}

/** Explains why the user cannot write in a conversation. */
@Composable
internal fun NoInput(
    @StringRes reason: Int,
) {
    InputBar { Hint(stringResource(reason), Modifier.fillMaxWidth().padding(8.dp)) }
}

@Composable
private fun Hint(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun InputBar(content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) { content() }
    }
}

private const val MAX_LINES = 5

@Preview
@Composable
internal fun MessageInputPreview() {
    val sims = listOf(SimCard(0, 1, "Personal"), SimCard(1, 2, "Work"))
    MaterialTheme {
        MessageInput(
            draft = TextFieldState("See you at five"),
            sim = SimChoice(sims, sims.first()),
            simulated = true,
            enabled = true,
            countParts = { 2 },
            onSelectSim = {},
            onSend = {},
        )
    }
}
