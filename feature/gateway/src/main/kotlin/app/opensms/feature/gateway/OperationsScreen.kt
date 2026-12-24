package app.opensms.feature.gateway

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.ApiKeyRecord
import app.opensms.core.data.Operation
import app.opensms.core.model.MessageStatus

/** The requests that the API accepted. */
@Composable
fun OperationsScreen(
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<OperationsViewModel>()
    val operations by viewModel.list.collectAsStateWithLifecycle()
    Page(stringResource(R.string.gateway_operations), onBack, modifier) { padding ->
        GrowingList(
            items = operations,
            key = { it.record.id },
            onMore = viewModel.size::grow,
            padding = padding,
            header = { if (operations?.isEmpty() == true) Message(stringResource(R.string.gateway_activity_empty)) },
        ) { OperationItem(it, onClick = { onOpen(it.record.id) }) }
    }
}

@Composable
private fun OperationItem(
    operation: Operation,
    onClick: () -> Unit,
) {
    val status = operation.stats.toStatus()
    val total = operation.stats.total
    val details =
        listOfNotNull(
            pluralStringResource(R.plurals.gateway_total, total, total),
            dateOf(operation.record.createdAt),
            operation.record.reference,
        )
    ListItem(
        headlineContent = { Text(operation.text(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.clickable(onClick = onClick),
        supportingContent = { Text(details.joinToString(" · ")) },
        trailingContent = { StatusLabel(status.title(), status.isProblem) },
    )
}

/** One request, with its messages. */
@Composable
fun OperationScreen(
    id: String,
    onMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<OperationViewModel, OperationViewModel.Factory> { it.create(id) }
    val operation by viewModel.operation.collectAsStateWithLifecycle()
    val messages by viewModel.list.collectAsStateWithLifecycle()
    val key by viewModel.key.collectAsStateWithLifecycle()
    Page(stringResource(R.string.gateway_operation), onBack, modifier) { padding ->
        GrowingList(
            items = messages,
            key = { it.record.id },
            onMore = viewModel.size::grow,
            padding = padding,
            header = { operation?.let { Summary(it, key, onCancel = viewModel::cancel) } },
        ) { MessageItem(it, onClick = { onMessage(it.record.id) }) }
    }
}

@Composable
private fun Summary(
    operation: Operation,
    key: ApiKeyRecord?,
    onCancel: () -> Unit,
) {
    var canceling by rememberSaveable { mutableStateOf(false) }
    val stats = operation.stats
    val waiting = stats[MessageStatus.QUEUED] + stats[MessageStatus.SCHEDULED]
    Column {
        SelectionContainer {
            Text(operation.text(), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
        }
        Detail(R.string.gateway_status, stringResource(stats.toStatus().title()))
        if (stats.pending > 0) {
            val progress = (stats.total - stats.pending) / stats.total.toFloat()
            LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
        }
        Detail(R.string.gateway_date, dateOf(operation.record.createdAt))
        operation.record.scheduledAt?.let { Detail(R.string.gateway_scheduled_for, dateOf(it)) }
        operation.record.reference?.let { Detail(R.string.gateway_reference, it) }
        Detail(R.string.gateway_client, listOfNotNull(operation.record.client, key?.title()).joinToString(" · "))
        if (waiting > 0) {
            TextButton(onClick = { canceling = true }, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(stringResource(R.string.gateway_cancel_operation))
            }
        }
        Section(stringResource(R.string.gateway_stats))
        MessageStatus.entries.filter { stats[it] > 0 }.forEach { status ->
            Count(stringResource(status.title()), stats[status], status.isProblem)
        }
        Section(stringResource(R.string.gateway_messages))
    }
    if (canceling) {
        ConfirmDialog(
            title = stringResource(R.string.gateway_cancel_operation_title),
            text = pluralStringResource(R.plurals.gateway_cancel_operation_detail, waiting, waiting),
            action = stringResource(R.string.gateway_cancel_operation),
            onConfirm = onCancel,
            onDismiss = { canceling = false },
        )
    }
}

@Composable
private fun Operation.text(): String = record.text ?: stringResource(R.string.gateway_deleted)
