package app.opensms.feature.gateway

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

/** @param status the only one to show at first, or `null` for all of them. */
@Composable
fun MessagesScreen(
    status: MessageStatus?,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<MessagesViewModel, MessagesViewModel.Factory> { it.create(status) }
    val chosen by viewModel.status.collectAsStateWithLifecycle()
    val messages by viewModel.list.collectAsStateWithLifecycle()
    Page(stringResource(R.string.gateway_messages), onBack, modifier) { padding ->
        GrowingList(
            items = messages,
            key = { it.record.id },
            onMore = viewModel.size::grow,
            padding = padding,
            header = {
                Column {
                    Statuses(chosen, viewModel::show)
                    if (messages?.isEmpty() == true) Message(stringResource(R.string.gateway_messages_empty))
                }
            },
        ) { MessageItem(it, onClick = { onOpen(it.record.id) }) }
    }
}

@Composable
private fun Statuses(
    chosen: MessageStatus?,
    onChoose: (MessageStatus?) -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (listOf(null) + MessageStatus.entries).forEach { status ->
            FilterChip(
                selected = status == chosen,
                onClick = { onChoose(status) },
                label = { Text(stringResource(status?.title() ?: R.string.gateway_all)) },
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
    ListItem(
        headlineContent = { Text(record.number ?: stringResource(R.string.gateway_deleted)) },
        modifier = Modifier.clickable(onClick = onClick),
        supportingContent = { Text(listOfNotNull(dateOf(record.updatedAt), sim, failure).joinToString(" · ")) },
        trailingContent = { StatusLabel(record.status.title(), record.status.isProblem) },
    )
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
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            state?.let {
                MessageDetails(it.message)
                if (it.message.record.status.waiting) Action(R.string.gateway_cancel_message, viewModel::cancel)
                if (it.message.canBeRetried) Action(R.string.gateway_retry, viewModel::retry)
                if (it.attempts.isNotEmpty()) Section(stringResource(R.string.gateway_attempts))
                it.attempts.forEach { attempt -> AttemptItem(attempt) }
            }
        }
    }
}

private val ApiMessage.canBeRetried: Boolean get() = record.status.retryable && record.number != null

@Composable
private fun Action(
    text: Int,
    onClick: () -> Unit,
) {
    TextButton(onClick, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(text)) }
}

@Composable
private fun MessageDetails(message: ApiMessage) {
    val record = message.record
    val deleted = stringResource(R.string.gateway_deleted)
    SelectionContainer {
        Column {
            Text(message.text ?: deleted, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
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
    ListItem(
        headlineContent = { Text(stringResource(R.string.gateway_attempt, attempt.number)) },
        supportingContent = { Text(listOfNotNull(dateOf(attempt.startedAt), sim, failure).joinToString(" · ")) },
        trailingContent = { StatusLabel(attempt.status.title(), attempt.status.isProblem) },
    )
}
