package app.opensms.feature.messaging

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.model.Message
import app.opensms.core.model.MessageId
import app.opensms.core.model.MessageStatus

@Composable
fun ConversationScreen(
    conversationId: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel =
        hiltViewModel<ConversationViewModel, ConversationViewModel.Factory> { it.create(conversationId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val newest =
        (state as? LoadState.Ready)
            ?.value
            ?.messages
            ?.firstOrNull()
            ?.id
    // Only the messages that the user can see are marked as read.
    LifecycleResumeEffect(newest) {
        if (newest != null) viewModel.markRead()
        onPauseOrDispose {}
    }
    ConversationLayout(
        state = state,
        onBack = onBack,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::retry,
        onDelete = viewModel::delete,
        onDeleteConversation = {
            viewModel.deleteConversation()
            onBack()
        },
        modifier = modifier,
    )
}

@Composable
private fun ConversationLayout(
    state: LoadState<ConversationState>,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onDelete: (MessageId) -> Unit,
    onDeleteConversation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var deleting by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        topBar = {
            ConversationBar((state as? LoadState.Ready)?.value, onBack, onDeleteConversation = { deleting = true })
        },
    ) { padding ->
        when (state) {
            LoadState.Loading -> Box(Modifier.fillMaxSize())
            LoadState.Failed -> FailedNotice(onRetry, Modifier.padding(padding))
            is LoadState.Ready -> MessageList(state.value.messages, padding, onLoadMore, onDelete)
        }
    }
    if (deleting) {
        ConfirmDialog(
            title = R.string.delete_conversation_title,
            body = R.string.delete_conversation_body,
            confirm = R.string.delete,
            onConfirm = onDeleteConversation,
            onDismiss = { deleting = false },
        )
    }
}

/** @param conversation `null` while it is not loaded. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConversationBar(
    conversation: ConversationState?,
    onBack: () -> Unit,
    onDeleteConversation: () -> Unit,
) {
    TopAppBar(
        title = {
            if (conversation != null) {
                Column {
                    Text(
                        text = conversation.title ?: stringResource(R.string.unknown_sender),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    conversation.number?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
            }
        },
        actions = {
            OverflowMenu { close ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.delete_conversation)) },
                    onClick = {
                        close()
                        onDeleteConversation()
                    },
                )
            }
        },
    )
}

@Composable
private fun MessageList(
    messages: List<Message>,
    padding: PaddingValues,
    onLoadMore: () -> Unit,
    onDelete: (MessageId) -> Unit,
) {
    val list = rememberLazyListState()
    val nearTheEnd by remember {
        derivedStateOf {
            val last =
                list.layoutInfo.visibleItemsInfo
                    .lastOrNull()
                    ?.index ?: 0
            last >= list.layoutInfo.totalItemsCount - LOAD_AHEAD
        }
    }
    LaunchedEffect(nearTheEnd, messages.size) { if (nearTheEnd) onLoadMore() }
    // The list keeps its position when a message arrives. If the user is reading the last one, it has to move.
    val newest = messages.firstOrNull()?.id
    LaunchedEffect(newest) { if (list.firstVisibleItemIndex <= 1) list.scrollToItem(0) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        state = list,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        reverseLayout = true,
    ) {
        itemsIndexed(messages, key = { _, message -> message.id.toString() }) { index, message ->
            MessageBubble(
                message = message,
                // The list starts at the bottom, so the next message is the previous one in time.
                previousDate = messages.getOrNull(index + 1)?.date,
                onDelete = { onDelete(message.id) },
            )
        }
    }
}

/** Messages left when the app starts to read older ones. */
private const val LOAD_AHEAD = 30

@Preview
@Composable
private fun ConversationScreenPreview() {
    val messages =
        listOf(
            Message(MessageId(MessageId.Type.SMS, 2), "Yes, see you there", 60_000, MessageStatus.DELIVERED),
            Message(MessageId(MessageId.Type.SMS, 1), "Are you coming today?", 0),
        )
    MaterialTheme {
        ConversationLayout(
            state = LoadState.Ready(ConversationState("Ana", "+15555550100", messages)),
            onBack = {},
            onLoadMore = {},
            onRetry = {},
            onDelete = {},
            onDeleteConversation = {},
        )
    }
}
