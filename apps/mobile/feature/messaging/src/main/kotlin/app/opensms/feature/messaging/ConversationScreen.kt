package app.opensms.feature.messaging

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.model.Message
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageId
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.launch

/**
 * @param text what another app wants to write. The user decides whether to send it.
 * @param foundSmsId the message that the user was looking for, if any.
 */
@Composable
fun ConversationScreen(
    conversationId: Long,
    text: String,
    foundSmsId: Long?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel =
        hiltViewModel<ConversationViewModel, ConversationViewModel.Factory> { it.create(conversationId, foundSmsId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sim by viewModel.sim.collectAsStateWithLifecycle()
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
    LifecycleResumeEffect(viewModel) {
        viewModel.onVisible(true)
        onPauseOrDispose { viewModel.onVisible(false) }
    }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notAccepted = stringResource(R.string.send_not_accepted)
    val draft = rememberTextFieldState(text)
    // Two quick taps must not send two messages.
    var sending by remember { mutableStateOf(false) }

    fun send(block: suspend () -> Boolean) {
        if (sending) return
        sending = true
        scope.launch {
            val accepted =
                try {
                    block()
                } finally {
                    sending = false
                }
            if (!accepted) snackbar.showSnackbar(notAccepted)
        }
    }
    ConversationLayout(
        state = state,
        found = foundSmsId?.let { MessageId(MessageId.Type.SMS, it) },
        onBack = onBack,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::retry,
        onDelete = viewModel::delete,
        onSendAgain = { send { viewModel.sendAgain(it) } },
        onDeleteConversation = {
            viewModel.deleteConversation()
            onBack()
        },
        modifier = modifier,
        snackbar = snackbar,
    ) {
        MessageInput(
            draft = draft,
            sim = sim,
            simulated = viewModel.simulated,
            enabled = !sending,
            countParts = viewModel::countParts,
            onSelectSim = viewModel::selectSim,
            onSend = { send { viewModel.send(draft.text.toString()).also { if (it) draft.clearText() } } },
        )
    }
}

/** @param input to write a message. It is not shown if the conversation does not allow answering. */
@Composable
private fun ConversationLayout(
    state: LoadState<ConversationState>,
    found: MessageId?,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onDelete: (MessageId) -> Unit,
    onSendAgain: (MessageId) -> Unit,
    onDeleteConversation: () -> Unit,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    input: @Composable () -> Unit,
) {
    var deleting by rememberSaveable { mutableStateOf(false) }
    val conversation = (state as? LoadState.Ready)?.value
    Scaffold(
        modifier = modifier.imePadding(),
        topBar = { ConversationBar(conversation, onBack, onDeleteConversation = { deleting = true }) },
        bottomBar = {
            when {
                conversation == null -> Unit
                conversation.recipient != null -> input()
                conversation.group -> NoInput(R.string.send_group)
                else -> NoInput(R.string.send_no_answer)
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when (state) {
            LoadState.Loading -> Box(Modifier.fillMaxSize())
            LoadState.Failed -> FailedNotice(onRetry, Modifier.padding(padding))
            is LoadState.Ready -> MessageList(state.value, found, padding, onLoadMore, onDelete, onSendAgain)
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
            val context = LocalContext.current
            conversation?.recipient?.let { recipient ->
                IconButton(onClick = { context.call(recipient) }) {
                    Icon(painterResource(R.drawable.ic_call), stringResource(R.string.call))
                }
            }
            OverflowMenu { close ->
                conversation?.unknownNumber?.let { number ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.contacts_add)) },
                        onClick = {
                            close()
                            context.addContact(number)
                        },
                    )
                }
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
    conversation: ConversationState,
    found: MessageId?,
    padding: PaddingValues,
    onLoadMore: () -> Unit,
    onDelete: (MessageId) -> Unit,
    onSendAgain: (MessageId) -> Unit,
) {
    val messages = conversation.messages
    val target = remember { messages.indexOfFirst { it.id == found } }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = target.coerceAtLeast(0))
    ShowInTheMiddle(list, target)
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
    // The list keeps its position when there is a new message. It has to move if the user sent it, or was at the end.
    val newest = messages.firstOrNull()
    var seen by rememberSaveable { mutableStateOf(newest?.id.toString()) }
    LaunchedEffect(newest?.id) {
        val id = newest?.id.toString()
        if (id != seen && (list.firstVisibleItemIndex <= 1 || newest?.incoming == false)) list.scrollToItem(0)
        seen = id
    }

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
                sim = conversation.sims[message.subscriptionId],
                found = message.id == found,
                onDelete = { onDelete(message.id) },
                onSendAgain = { onSendAgain(message.id) },
            )
        }
    }
}

/** Shows some of the messages that came after the one that was found. Only once, because the user can scroll. */
@Composable
private fun ShowInTheMiddle(
    list: LazyListState,
    target: Int,
) {
    var done by rememberSaveable { mutableStateOf(target < 0) }
    LaunchedEffect(list) {
        if (!done) list.scrollToItem(target, scrollOffset = -list.layoutInfo.viewportSize.height / 2)
        done = true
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
    val number = MessageAddress("+15555550100")
    MaterialTheme {
        ConversationLayout(
            state = LoadState.Ready(ConversationState("Ana", number.value, messages, recipient = number)),
            found = null,
            onBack = {},
            onLoadMore = {},
            onRetry = {},
            onDelete = {},
            onSendAgain = {},
            onDeleteConversation = {},
        ) { MessageInputPreview() }
    }
}
