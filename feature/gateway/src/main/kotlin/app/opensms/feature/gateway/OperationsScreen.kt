package app.opensms.feature.gateway

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
    Option(
        title = operation.text(),
        onClick = onClick,
        detail = details.joinToString(SEPARATOR),
        titleLines = 1,
    ) { StatusLabel(status.title(), status.isProblem) }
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
        Group {
            OperationDetails(operation, key)
            if (waiting > 0) {
                Option(
                    title = stringResource(R.string.gateway_cancel_operation),
                    onClick = { canceling = true },
                    icon = R.drawable.ic_gateway_delete,
                )
            }
        }
        Counts(stats, stringResource(R.string.gateway_progress))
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
private fun OperationDetails(
    operation: Operation,
    key: ApiKeyRecord?,
) {
    val record = operation.record
    val stats = operation.stats
    Details {
        SelectionContainer {
            Text(
                text = operation.text(),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Detail(R.string.gateway_status, stringResource(stats.toStatus().title()))
        if (stats.pending > 0) {
            val progress = (stats.total - stats.pending) / stats.total.toFloat()
            LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
        }
        Detail(R.string.gateway_date, dateOf(record.createdAt))
        record.scheduledAt?.let { Detail(R.string.gateway_scheduled_for, dateOf(it)) }
        record.reference?.let { Detail(R.string.gateway_reference, it) }
        Detail(R.string.gateway_client, listOfNotNull(record.client, key?.title()).joinToString(SEPARATOR))
    }
}

@Composable
private fun Operation.text(): String = record.text ?: stringResource(R.string.gateway_deleted)
