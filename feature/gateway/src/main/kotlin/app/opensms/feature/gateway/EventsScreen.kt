package app.opensms.feature.gateway

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.MessageEvent

/** Each change of the messages, from the newest to the oldest. */
@Composable
fun EventsScreen(
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<EventsViewModel>()
    val events by viewModel.list.collectAsStateWithLifecycle()
    val onlyErrors by viewModel.onlyErrors.collectAsStateWithLifecycle()
    Page(stringResource(R.string.gateway_events), onBack, modifier) { padding ->
        GrowingList(
            items = events,
            key = { it.event.id },
            onMore = viewModel.size::grow,
            padding = padding,
            header = {
                Column {
                    FilterChip(
                        selected = onlyErrors,
                        onClick = { viewModel.showOnlyErrors(!onlyErrors) },
                        label = { Text(stringResource(R.string.gateway_only_errors)) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    if (events?.isEmpty() == true) Message(stringResource(R.string.gateway_events_empty))
                }
            },
        ) { EventItem(it, onClick = { onOpen(it.event.messageId) }) }
    }
}

@Composable
private fun EventItem(
    item: MessageEvent,
    onClick: () -> Unit,
) {
    val event = item.event
    val sim = event.simSlot?.let { stringResource(R.string.gateway_sim, it + 1) }
    val failure = event.failure?.let { stringResource(it.explanation()) }
    ListItem(
        headlineContent = { Text(item.number ?: stringResource(R.string.gateway_deleted)) },
        modifier = Modifier.clickable(onClick = onClick),
        supportingContent = { Text(listOfNotNull(dateOf(event.createdAt), sim, failure).joinToString(" · ")) },
        trailingContent = { StatusLabel(event.status.title(), event.failure != null) },
    )
}
