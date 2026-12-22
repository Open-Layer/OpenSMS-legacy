package app.opensms.feature.messaging

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.model.Conversation
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.SimCard

@Composable
fun ConversationsScreen(
    onOpen: (conversationId: Long) -> Unit,
    onWrite: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<ConversationsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notified by viewModel.notified.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.checkAccess() }
    ConversationsLayout(
        state = state,
        onOpen = onOpen,
        onWrite = onWrite,
        onSearch = onSearch,
        onSettings = onSettings,
        onDelete = viewModel::delete,
        onRetry = viewModel::retry,
        onNotify = rememberNotificationsRequest().takeUnless { notified },
        modifier = modifier,
    )
}

/** @param onNotify `null` if the notifications are already on. */
@Composable
private fun ConversationsLayout(
    state: LoadState<List<ConversationItem>>,
    onOpen: (Long) -> Unit,
    onWrite: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onDelete: (Long) -> Unit,
    onRetry: () -> Unit,
    onNotify: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var silent by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    Scaffold(
        modifier = modifier,
        topBar = {
            Column {
                ConversationsBar(onSearch, onSettings)
                if (onNotify != null && !silent) NotificationsOff(onNotify, onDismiss = { silent = true })
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onWrite) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.new_message))
            }
        },
    ) { padding ->
        when (state) {
            LoadState.Loading -> {
                Box(Modifier.fillMaxSize())
            }

            LoadState.Failed -> {
                FailedNotice(onRetry, Modifier.padding(padding))
            }

            is LoadState.Ready -> {
                if (state.value.isEmpty()) {
                    Notice(
                        title = R.string.conversations_empty_title,
                        body = R.string.conversations_empty_body,
                        modifier = Modifier.padding(padding),
                    )
                } else {
                    ConversationList(state.value, padding, onOpen, onDelete = { deleting = it })
                }
            }
        }
    }
    deleting?.let { id ->
        ConfirmDialog(
            title = R.string.delete_conversation_title,
            body = R.string.delete_conversation_body,
            confirm = R.string.delete,
            onConfirm = { onDelete(id) },
            onDismiss = { deleting = null },
        )
    }
}

/** It looks like a text field, but the search has its own screen. */
@Composable
private fun ConversationsBar(
    onSearch: () -> Unit,
    onSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // The conversations scroll below it.
    Surface {
        Surface(
            onClick = onSearch,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                    ).padding(horizontal = 16.dp, vertical = 8.dp),
            shape = CircleShape,
            color = colors.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = colors.onSurfaceVariant)
                Text(
                    text = stringResource(R.string.search),
                    modifier = Modifier.weight(1f),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
                IconButton(onClick = onSettings) {
                    Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
                }
            }
        }
    }
}

/** Without notifications, the user could miss messages. */
@Composable
private fun NotificationsOff(
    onNotify: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().safeDrawingSides().padding(start = 16.dp, top = 12.dp, end = 8.dp)) {
            Text(stringResource(R.string.notifications_off), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.align(Alignment.End)) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.notifications_not_now)) }
                TextButton(onClick = onNotify) { Text(stringResource(R.string.notifications_turn_on)) }
            }
        }
    }
}

/** In landscape, the camera and the navigation buttons can be on the sides. */
@Composable
private fun Modifier.safeDrawingSides() =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))

@Composable
private fun ConversationList(
    items: List<ConversationItem>,
    padding: PaddingValues,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val direction = LocalLayoutDirection.current
    val list = rememberLazyListState()
    // By default, the list keeps its first conversation in place, so a new message above it would not be seen.
    Snapshot.withoutReadObservation {
        if (list.firstVisibleItemIndex == 0 && !list.isScrollInProgress) {
            list.requestScrollToItem(0, list.firstVisibleItemScrollOffset)
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = list,
        contentPadding =
            PaddingValues(
                start = padding.calculateStartPadding(direction),
                top = padding.calculateTopPadding(),
                end = padding.calculateEndPadding(direction),
                // The button must not cover the last conversation.
                bottom = padding.calculateBottomPadding() + 88.dp,
            ),
    ) {
        items(items, key = { it.conversation.id }) { item ->
            ConversationRow(
                item = item,
                onOpen = { onOpen(item.conversation.id) },
                onDelete = { onDelete(item.conversation.id) },
            )
        }
    }
}

@Composable
private fun ConversationRow(
    item: ConversationItem,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val unread = item.conversation.unread
    val state = if (unread) stringResource(R.string.conversation_unread) else ""
    Box {
        Row(
            modifier =
                Modifier
                    .combinedClickable(
                        onClick = onOpen,
                        onLongClick = { menu = true },
                        onLongClickLabel = stringResource(R.string.more_options),
                    ).semantics { stateDescription = state }
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(item.contactName, item.conversation.id.toString())
            ConversationText(item, Modifier.weight(1f))
            if (unread) Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete_conversation)) },
                onClick = {
                    menu = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun ConversationText(
    item: ConversationItem,
    modifier: Modifier = Modifier,
) {
    val conversation = item.conversation
    val weight = if (conversation.unread) FontWeight.Bold else null
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.title ?: stringResource(R.string.unknown_sender),
                modifier = Modifier.weight(1f),
                fontWeight = weight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = LocalContext.current.shortDate(conversation.date),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (item.sim != null) SimBadge(item.sim, Modifier.padding(top = 2.dp))
            Text(
                text = conversation.snippet ?: stringResource(R.string.message_mms),
                color = if (conversation.unread) colors.onSurface else colors.onSurfaceVariant,
                fontWeight = weight,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Preview
@Composable
private fun ConversationsScreenPreview() {
    val conversation = Conversation(1, listOf(MessageAddress("+15555550100")), "See you at five", 0, unread = true)
    MaterialTheme {
        ConversationsLayout(
            state =
                LoadState.Ready(
                    listOf(ConversationItem(conversation, "Ana", "+15555550100", SimCard(1, 2, "Work"))),
                ),
            onOpen = {},
            onWrite = {},
            onSearch = {},
            onSettings = {},
            onDelete = {},
            onRetry = {},
            onNotify = {},
        )
    }
}
