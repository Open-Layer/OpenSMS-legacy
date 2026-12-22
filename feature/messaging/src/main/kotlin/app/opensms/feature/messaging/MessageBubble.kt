package app.opensms.feature.messaging

import android.content.ClipData
import android.content.ClipDescription
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.opensms.core.model.Message
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.launch

/** @param previousDate date of the message above, or `null` if this is the first one. */
@Composable
internal fun MessageBubble(
    message: Message,
    previousDate: Long?,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    // Formatting a date is slow enough to be noticed while scrolling.
    val time = remember(message.date) { context.time(message.date) }
    val day = remember(message.date) { context.day(message.date) }
    val previousDay = remember(previousDate) { previousDate?.let(context::day) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        if (day != previousDay) {
            Text(
                text = day,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
        }
        val side = if (message.incoming) Alignment.Start else Alignment.End
        Column(Modifier.align(side).fillMaxWidth(WIDTH), horizontalAlignment = side) {
            Bubble(message, onDelete)
            Text(
                text = listOfNotNull(time, message.status?.label()).joinToString(" · "),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                color =
                    if (message.status == MessageStatus.FAILED || message.status == MessageStatus.UNKNOWN) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun Bubble(
    message: Message,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val colors = MaterialTheme.colorScheme
    Box {
        Surface(
            modifier =
                Modifier.clip(shape).combinedClickable(
                    onClick = { menu = true },
                    onClickLabel = stringResource(R.string.more_options),
                    onLongClick = { menu = true },
                ),
            shape = shape,
            color = if (message.incoming) colors.surfaceContainerHighest else colors.primaryContainer,
        ) {
            Text(
                text = message.text ?: stringResource(R.string.message_mms_pending),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                fontStyle = if (message.text == null) FontStyle.Italic else null,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            val copy = rememberCopy()
            message.text?.let { text ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.message_copy)) },
                    onClick = {
                        menu = false
                        copy(text)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                onClick = {
                    menu = false
                    deleting = true
                },
            )
        }
    }
    if (deleting) {
        ConfirmDialog(
            title = R.string.delete_message_title,
            body = R.string.delete_message_body,
            confirm = R.string.delete,
            onConfirm = onDelete,
            onDismiss = { deleting = false },
        )
    }
}

@Composable
private fun rememberCopy(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val copied = stringResource(R.string.message_copied)
    return { text ->
        val clip = ClipData.newPlainText(copied, text)
        // Android 13 and later show what was copied, and a message can contain a code.
        clip.description.extras =
            PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        scope.launch {
            clipboard.setClipEntry(ClipEntry(clip))
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
private fun MessageStatus.label(): String {
    @StringRes val text =
        when (this) {
            MessageStatus.QUEUED -> R.string.status_queued
            MessageStatus.SENDING -> R.string.status_sending
            MessageStatus.SENT -> R.string.status_sent
            MessageStatus.DELIVERED -> R.string.status_delivered
            MessageStatus.FAILED -> R.string.status_failed
            MessageStatus.UNKNOWN -> R.string.status_unknown
        }
    return stringResource(text)
}

/** Part of the width that a message can use, so that the side it is on is clear. */
private const val WIDTH = 0.82f
