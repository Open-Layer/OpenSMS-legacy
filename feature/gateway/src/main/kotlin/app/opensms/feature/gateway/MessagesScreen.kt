package app.opensms.feature.gateway

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.ApiMessage
import app.opensms.core.data.AttemptRecord
import app.opensms.core.model.MessageStatus

/** @param group the only ones to show at first, or `null` for all of them. */
@Composable
fun MessagesScreen(
    group: MessageGroup?,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<MessagesViewModel, MessagesViewModel.Factory> { it.create(group) }
    val chosen by viewModel.group.collectAsStateWithLifecycle()
    val messages by viewModel.list.collectAsStateWithLifecycle()
    Page(stringResource(R.string.gateway_messages), onBack, modifier) { padding ->
        GrowingList(
            items = messages,
            key = { it.record.id },
            onMore = viewModel.size::grow,
            padding = padding,
            header = {
                Column {
                    Groups(chosen, viewModel::show)
                    if (messages?.isEmpty() == true) Message(stringResource(R.string.gateway_messages_empty))
                }
            },
        ) { MessageItem(it, onClick = { onOpen(it.record.id) }) }
    }
}

@Composable
private fun Groups(
    chosen: MessageGroup?,
    onChoose: (MessageGroup?) -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (listOf(null) + MessageGroup.entries).forEach { group ->
            FilterChip(
                selected = group == chosen,
                onClick = { onChoose(group) },
                label = { Text(stringResource(group?.title ?: R.string.gateway_all)) },
            )
        }
    }
}

@Composable
internal fun MessageItem(
    message: ApiMessage,
    onClick: () -> Unit,
) {
    val record = message.record
    val sim = record.simSlot?.let { stringResource(R.string.gateway_sim, it + 1) }
    val failure = record.failure?.let { stringResource(it.explanation()) }
    Option(
        title = record.number ?: stringResource(R.string.gateway_deleted),
        onClick = onClick,
        detail = listOfNotNull(dateOf(record.updatedAt), sim, failure).joinToString(SEPARATOR),
    ) { StatusLabel(record.status.title(), record.status.isProblem) }
}

/** What happened to one message. */
@Composable
fun MessageScreen(
    id: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<MessageViewModel, MessageViewModel.Factory> { it.create(id) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    Page(stringResource(R.string.gateway_message), onBack, modifier) { padding ->
        PageColumn(padding) {
            state?.let {
                Group { MessageDetails(it.message) }
                MessageActions(it.message, viewModel)
                if (it.attempts.isNotEmpty()) {
                    Group(stringResource(R.string.gateway_attempts)) {
                        it.attempts.forEach { attempt -> AttemptItem(attempt) }
                    }
                }
            }
        }
    }
}

private val ApiMessage.canBeRetried: Boolean get() = record.status.retryable && record.number != null

/** Only one of them is possible at the same time. */
@Composable
private fun MessageActions(
    message: ApiMessage,
    viewModel: MessageViewModel,
) {
    if (message.record.status.waiting) {
        Group {
            Option(
                title = stringResource(R.string.gateway_cancel_message),
                onClick = viewModel::cancel,
                icon = R.drawable.ic_gateway_delete,
            )
        }
    }
    if (message.canBeRetried) {
        Group {
            Option(
                title = stringResource(R.string.gateway_retry),
                onClick = viewModel::retry,
                icon = R.drawable.ic_gateway_retry,
            )
        }
    }
}

@Composable
private fun MessageDetails(message: ApiMessage) {
    val record = message.record
    val deleted = stringResource(R.string.gateway_deleted)
    SelectionContainer {
        Details {
            Text(
                message.text ?: deleted,
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            Detail(R.string.gateway_to, record.number ?: deleted)
            Detail(R.string.gateway_status, stringResource(record.status.title()))
            record.failure?.let { Detail(R.string.gateway_reason, stringResource(it.explanation())) }
            record.simSlot?.let { Detail(R.string.gateway_sim_title, stringResource(R.string.gateway_sim, it + 1)) }
            Detail(R.string.gateway_segments, record.segments.toString())
            Detail(R.string.gateway_date, dateOf(record.createdAt))
            record.sentAt?.let { Detail(R.string.gateway_sent_at, dateOf(it)) }
            record.deliveredAt?.let { Detail(R.string.gateway_delivered_at, dateOf(it)) }
            if (record.status == MessageStatus.QUEUED && record.failure != null) {
                Detail(R.string.gateway_next_attempt, dateOf(record.nextAttemptAt))
            }
        }
    }
}

@Composable
private fun AttemptItem(attempt: AttemptRecord) {
    val sim = attempt.simSlot?.let { stringResource(R.string.gateway_sim, it + 1) }
    val failure = attempt.failure?.let { stringResource(it.explanation()) }
    Item(
        title = stringResource(R.string.gateway_attempt, attempt.number),
        detail = listOfNotNull(dateOf(attempt.startedAt), sim, failure).joinToString(SEPARATOR),
    ) { StatusLabel(attempt.status.title(), attempt.status.isProblem) }
}
