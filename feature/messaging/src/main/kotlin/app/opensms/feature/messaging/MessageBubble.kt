package app.opensms.feature.messaging

import android.content.ClipData
import android.content.ClipDescription
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import app.opensms.core.model.FailureReason
import app.opensms.core.model.Message
import app.opensms.core.model.MessageId
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.SimCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * @param previousDate date of the message above, or `null` if this is the first one.
 * @param sim the one that received or sent the message, if the phone can have several.
 * @param found whether the user was looking for this message.
 */
@Composable
internal fun MessageBubble(
    message: Message,
    previousDate: Long?,
    sim: SimCard?,
    found: Boolean,
    onDelete: () -> Unit,
    onSendAgain: () -> Unit,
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
            Bubble(message, found, onDelete)
            val failed = message.status?.retryable == true || message.status == MessageStatus.UNKNOWN
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (sim != null) SimBadge(sim)
                Text(
                    text = listOfNotNull(time, message.statusText()).joinToString(" · "),
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = if (message.incoming) TextAlign.Start else TextAlign.End,
                )
            }
            if (failed && message.id.type == MessageId.Type.SMS) SendAgainButton(message, onSendAgain)
        }
    }
}

@Composable
private fun SendAgainButton(
    message: Message,
    onSendAgain: () -> Unit,
) {
    var confirming by remember { mutableStateOf(false) }
    TextButton(onClick = { if (message.couldHaveArrived) confirming = true else onSendAgain() }) {
        Text(stringResource(R.string.send_again))
    }
    if (confirming) {
        ConfirmDialog(
            title = R.string.send_again_title,
            body = R.string.send_again_body,
            confirm = R.string.send_again,
            onConfirm = onSendAgain,
            onDismiss = { confirming = false },
        )
    }
}

/** Whether another attempt could duplicate the message, or some part of it. */
private val Message.couldHaveArrived: Boolean
    get() =
        status == MessageStatus.UNKNOWN ||
            failure == FailureReason.UNSPECIFIED ||
            failure == FailureReason.PARTIALLY_SENT

@Composable
private fun Bubble(
    message: Message,
    found: Boolean,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val colors = MaterialTheme.colorScheme
    val marked = rememberMarked(found)
    val usual = if (message.incoming) colors.surfaceContainerHighest else colors.primaryContainer
    val color by animateColorAsState(if (marked) colors.tertiaryContainer else usual, label = "bubble")
    Box {
        Surface(
            modifier =
                Modifier.clip(shape).combinedClickable(
                    onClick = { menu = true },
                    onClickLabel = stringResource(R.string.more_options),
                    onLongClick = { menu = true },
                ),
            shape = shape,
            color = color,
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

/** The message that the user was looking for stands out for a moment. */
@Composable
private fun rememberMarked(found: Boolean): Boolean {
    var marked by rememberSaveable { mutableStateOf(found) }
    if (marked) {
        LaunchedEffect(Unit) {
            delay(MARKED)
            marked = false
        }
    }
    return marked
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
private fun Message.statusText(): String? {
    @StringRes val text =
        when (status) {
            null -> return null
            MessageStatus.SCHEDULED -> R.string.status_queued
            MessageStatus.QUEUED -> if (failure == null) R.string.status_queued else R.string.status_retry
            MessageStatus.PROCESSING, MessageStatus.SUBMITTED -> R.string.status_sending
            MessageStatus.SENT -> R.string.status_sent
            MessageStatus.DELIVERED -> R.string.status_delivered
            MessageStatus.UNDELIVERED -> R.string.status_undelivered
            MessageStatus.FAILED, MessageStatus.REJECTED -> failure.text()
            MessageStatus.CANCELED -> R.string.status_canceled
            MessageStatus.UNKNOWN -> R.string.status_unknown
        }
    return stringResource(text)
}

@StringRes
private fun FailureReason?.text(): Int =
    when (this) {
        null, FailureReason.UNSPECIFIED -> R.string.status_failed
        FailureReason.NO_SERVICE -> R.string.failure_no_service
        FailureReason.RADIO_OFF -> R.string.failure_radio_off
        FailureReason.SIM_UNAVAILABLE -> R.string.failure_sim
        FailureReason.BLOCKED_DESTINATION -> R.string.failure_destination
        FailureReason.LIMIT_EXCEEDED -> R.string.failure_limit
        FailureReason.INVALID_MESSAGE -> R.string.failure_invalid
        FailureReason.NOT_ALLOWED -> R.string.failure_not_allowed
        FailureReason.PARTIALLY_SENT -> R.string.failure_partial
        FailureReason.ROLE_LOST -> R.string.failure_role
        FailureReason.NOT_DELIVERED -> R.string.status_undelivered
        FailureReason.INVALID_NUMBER -> R.string.failure_invalid
        FailureReason.EMERGENCY_NUMBER, FailureReason.SPECIAL_NUMBER -> R.string.failure_destination
    }

/** Part of the width that a message can use, so that the side it is on is clear. */
private const val WIDTH = 0.82f

/** How long a message that was found stands out, in milliseconds. */
private const val MARKED = 2_500L
