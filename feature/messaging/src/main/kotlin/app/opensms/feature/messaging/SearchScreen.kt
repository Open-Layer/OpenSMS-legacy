package app.opensms.feature.messaging

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.SearchText
import app.opensms.core.model.Conversation
import app.opensms.core.model.FoundMessage
import app.opensms.core.model.Message
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageId

/** @param onOpen opens a conversation, and a message in it if the user chose one. */
@Composable
fun SearchScreen(
    onOpen: (conversationId: Long, smsId: Long?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<SearchViewModel>()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val query = rememberTextFieldState()
    LaunchedEffect(query.text) { viewModel.search(query.text.toString()) }
    SearchLayout(query, results, onOpen, onBack, viewModel::retry, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchLayout(
    query: TextFieldState,
    results: LoadState<SearchResults?>,
    onOpen: (Long, Long?) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    Scaffold(
        modifier = modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { SearchField(query, focus) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                    }
                },
                actions = {
                    if (query.text.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                query.clearText()
                                focus.requestFocus()
                            },
                        ) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.search_clear))
                        }
                    }
                },
            )
        },
    ) { padding ->
        when (results) {
            LoadState.Loading -> {
                Box(Modifier.fillMaxSize())
            }

            LoadState.Failed -> {
                FailedNotice(onRetry, Modifier.padding(padding))
            }

            is LoadState.Ready -> {
                val found = results.value
                if (found?.empty == true) {
                    Notice(R.string.search_empty_title, R.string.search_empty_body, Modifier.padding(padding))
                } else if (found != null) {
                    ResultList(found, SearchText(query.text.toString()), padding, onOpen)
                }
            }
        }
    }
}

@Composable
private fun SearchField(
    query: TextFieldState,
    focus: FocusRequester,
) {
    // Going back from a conversation must not open the keyboard over the results.
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!focused) focus.requestFocus()
        focused = true
    }
    TextField(
        state = query,
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        placeholder = { Text(stringResource(R.string.search)) },
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
    )
}

@Composable
private fun ResultList(
    results: SearchResults,
    text: SearchText,
    padding: PaddingValues,
    onOpen: (Long, Long?) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = padding) {
        if (results.conversations.isNotEmpty()) {
            item { Section(stringResource(R.string.search_conversations)) }
            items(results.conversations, key = { "conversation ${it.conversation.id}" }) { item ->
                Result(
                    item = item,
                    detail = AnnotatedString(item.number ?: item.conversation.snippet.orEmpty()),
                    date = item.conversation.date,
                    onClick = { onOpen(item.conversation.id, null) },
                )
            }
        }
        if (results.messages.isNotEmpty()) {
            item { Section(stringResource(R.string.search_messages)) }
            items(results.messages, key = { (found) -> "message ${found.message.id.value}" }) { (found, item) ->
                Result(
                    item = item,
                    detail =
                        remember(found, text.length) {
                            found.message.text
                                .orEmpty()
                                .marked(text)
                        },
                    date = found.message.date,
                    onClick = { onOpen(found.conversationId, found.message.id.value) },
                )
            }
        }
    }
}

@Composable
private fun Result(
    item: ConversationItem,
    detail: AnnotatedString,
    date: Long,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(item.contactName, item.conversation.id.toString())
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.title ?: stringResource(R.string.unknown_sender),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = LocalContext.current.shortDate(date),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Text(
                text = detail,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Marks what the user looks for. In a long message, it starts near it, so that it is always visible. */
internal fun String.marked(text: SearchText): AnnotatedString {
    val match = text.positionIn(this) ?: return AnnotatedString(this)
    val start = if (match.first > CONTEXT) match.first - CONTEXT else 0
    return buildAnnotatedString {
        if (start > 0) append("…")
        val offset = length - start
        append(this@marked.substring(start))
        addStyle(SpanStyle(fontWeight = FontWeight.Bold), match.first + offset, match.last + 1 + offset)
    }
}

/** Characters before the match. */
private const val CONTEXT = 30

@Preview
@Composable
private fun SearchScreenPreview() {
    val conversation = Conversation(1, listOf(MessageAddress("+15555550100")), "See you at five", 0, unread = false)
    val item = ConversationItem(conversation, "Ana", "+15555550100")
    val message = Message(MessageId(MessageId.Type.SMS, 1), "See you at five", 0)
    MaterialTheme {
        SearchLayout(
            query = TextFieldState("five"),
            results = LoadState.Ready(SearchResults(listOf(item), listOf(FoundMessage(1, message) to item))),
            onOpen = { _, _ -> },
            onBack = {},
            onRetry = {},
        )
    }
}
