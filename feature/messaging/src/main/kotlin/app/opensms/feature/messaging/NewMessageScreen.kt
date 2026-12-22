package app.opensms.feature.messaging

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.model.ContactNumber
import app.opensms.core.model.MessageAddress
import kotlinx.coroutines.launch

/**
 * Asks who the message is for.
 *
 * @param recipients who another app wants to write to. If it is only one, the conversation opens directly.
 */
@Composable
fun NewMessageScreen(
    recipients: List<String>,
    onOpen: (conversationId: Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<NewMessageViewModel>()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val namesAllowed by viewModel.namesAllowed.collectAsStateWithLifecycle()
    val recipient = rememberTextFieldState(recipients.singleOrNull().orEmpty())
    val scope = rememberCoroutineScope()
    // Two quick taps must not open the conversation twice.
    var opening by remember { mutableStateOf(false) }

    fun open(number: MessageAddress) {
        if (opening) return
        opening = true
        scope.launch { onOpen(viewModel.conversationWith(number)) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.checkNames() }
    LaunchedEffect(Unit) { recipients.singleOrNull()?.toRecipient()?.let(::open) }
    LaunchedEffect(recipient.text) { viewModel.search(recipient.text.toString()) }
    NewMessageLayout(
        recipient = recipient,
        suggestions = suggestions,
        group = recipients.size > 1,
        onOpen = ::open,
        onBack = onBack,
        onShowNames = rememberContactsRequest().takeUnless { namesAllowed },
        modifier = modifier,
    )
}

/** @param onShowNames `null` if the names are already allowed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewMessageLayout(
    recipient: TextFieldState,
    suggestions: List<ContactNumber>,
    group: Boolean,
    onOpen: (MessageAddress) -> Unit,
    onBack: () -> Unit,
    onShowNames: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val number = recipient.text.toString().toRecipient()
    Scaffold(
        modifier = modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.new_message)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                state = recipient,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .focusRequester(focus),
                label = { Text(stringResource(R.string.new_message_recipient)) },
                supportingText = if (group) ({ Text(stringResource(R.string.send_group)) }) else null,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                onKeyboardAction = { hideKeyboard -> number?.let(onOpen) ?: hideKeyboard() },
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            LazyColumn(Modifier.fillMaxSize()) {
                if (number != null) {
                    item { Suggestion(stringResource(R.string.new_message_number, number.value)) { onOpen(number) } }
                }
                items(suggestions) { Suggestion(it.name, it.number.value) { onOpen(it.number) } }
                if (onShowNames != null) {
                    item {
                        TextButton(onClick = onShowNames, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(stringResource(R.string.contacts_search))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Suggestion(
    title: String,
    number: String? = null,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (number != null) {
            Text(
                text = number,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Preview
@Composable
private fun NewMessageScreenPreview() {
    MaterialTheme {
        NewMessageLayout(
            recipient = TextFieldState("An"),
            suggestions = listOf(ContactNumber("Ana", MessageAddress("+15555550100"))),
            group = false,
            onOpen = {},
            onBack = {},
            onShowNames = {},
        )
    }
}
