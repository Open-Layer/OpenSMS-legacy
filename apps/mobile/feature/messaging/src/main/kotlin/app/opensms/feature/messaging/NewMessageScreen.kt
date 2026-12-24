package app.opensms.feature.messaging

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.model.ContactNumber
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.SimCard
import kotlinx.coroutines.launch

/**
 * Writes a message to one or several people.
 *
 * @param recipients who another app wants to write to. If it is only one, the conversation opens directly.
 * @param text what another app wants to write. The user decides whether to send it.
 * @param onOpen opens the conversation instead of this screen, with a text to continue writing.
 * @param onSent the message was sent to several people, so there is no conversation to open.
 */
@Composable
fun NewMessageScreen(
    recipients: List<String>,
    text: String,
    onOpen: (conversationId: Long, text: String) -> Unit,
    onSent: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<NewMessageViewModel>()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val namesAllowed by viewModel.namesAllowed.collectAsStateWithLifecycle()
    val sim by viewModel.sim.collectAsStateWithLifecycle()
    val chosen = rememberSaveable(saver = Recipients.Saver) { Recipients() }
    val search = rememberTextFieldState(recipients.singleOrNull().orEmpty())
    val draft = rememberTextFieldState(text)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val notAccepted = stringResource(R.string.send_not_accepted)
    // Two quick taps must not send twice, nor open the conversation twice.
    var busy by remember { mutableStateOf(false) }

    fun add(recipient: ContactNumber) {
        search.clearText()
        chosen.add(recipient)
        scope.launch { viewModel.nameOf(recipient.number)?.let { chosen.rename(recipient.number, it) } }
    }

    fun send() {
        val written = search.text.toString().toRecipient()
        if (written != null) add(written)
        val numbers = chosen.all.map { it.number }
        if (busy || numbers.isEmpty()) return
        busy = true
        scope.launch {
            val failed = viewModel.send(numbers, draft.text.toString())
            when {
                failed.isNotEmpty() -> {
                    chosen.keep(failed)
                    busy = false
                    snackbar.showSnackbar(notAccepted)
                }

                numbers.size == 1 -> {
                    onOpen(viewModel.conversationWith(numbers.single()), "")
                }

                else -> {
                    onSent()
                }
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onVisible() }
    OnFirstOpening {
        val numbers = recipients.mapNotNull { it.toRecipient() }
        // With only one, the user sees what they have already talked about.
        if (recipients.size == 1) {
            numbers.forEach { onOpen(viewModel.conversationWith(it.number), text) }
        } else {
            numbers.forEach(::add)
        }
    }
    LaunchedEffect(search.text) { viewModel.search(search.text.toString()) }
    NewMessageLayout(
        recipients = chosen,
        search = search,
        suggestions = suggestions,
        sim = sim,
        onAdd = ::add,
        onSelectSim = viewModel::selectSim,
        onPick = rememberContactPicker { uri -> scope.launch { viewModel.picked(uri)?.let(chosen::add) } },
        onBack = onBack,
        onShowNames = rememberContactsRequest().takeUnless { namesAllowed },
        modifier = modifier,
        snackbar = snackbar,
    ) { RecipientsInput(viewModel, chosen, search, draft, busy, ::send) }
}

/** @param busy whether the previous message is being accepted. */
@Composable
private fun RecipientsInput(
    viewModel: NewMessageViewModel,
    chosen: Recipients,
    search: TextFieldState,
    draft: TextFieldState,
    busy: Boolean,
    onSend: () -> Unit,
) {
    val pending = search.text.toString()
    val recipient = pending.toRecipient()
    MessageInput(
        draft = draft,
        sim = null,
        simulated = viewModel.simulated,
        // A name that is not a contact would be lost without the user noticing it.
        enabled = !busy && if (pending.isBlank()) chosen.all.isNotEmpty() else recipient != null,
        countParts = viewModel::countParts,
        onSelectSim = viewModel::selectSim,
        onSend = onSend,
        recipients = chosen.all.size + if (recipient != null) 1 else 0,
    )
}

/** Opens the contacts app, which does not need any permission. */
@Composable
private fun rememberContactPicker(onPick: (Uri) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher =
        rememberLauncherForActivityResult(StartActivityForResult()) { result ->
            val chosen = result.data?.data
            if (result.resultCode == Activity.RESULT_OK && chosen != null) onPick(chosen)
        }
    return { context.guarded { launcher.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) } }
}

/**
 * @param onShowNames `null` if the names are already allowed.
 * @param input to write the message.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewMessageLayout(
    recipients: Recipients,
    search: TextFieldState,
    suggestions: List<ContactNumber>,
    sim: SimChoice,
    onAdd: (ContactNumber) -> Unit,
    onSelectSim: (SimCard) -> Unit,
    onPick: () -> Unit,
    onBack: () -> Unit,
    onShowNames: (() -> Unit)?,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    input: @Composable () -> Unit,
) {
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
        bottomBar = input,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            RecipientsField(recipients, search, onAdd, onPick)
            HorizontalDivider()
            if (sim.multiple && sim.selected != null) {
                SenderRow(sim, onSelectSim)
                HorizontalDivider()
            }
            Suggestions(search.text.toString(), suggestions, onAdd, onShowNames)
        }
    }
}

/** The SIM that sends the message. */
@Composable
private fun SenderRow(
    sim: SimChoice,
    onSelect: (SimCard) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FieldLabel(stringResource(R.string.new_message_from))
        SimSelector(sim, onSelect) { selected ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SimBadge(selected)
                Text(selected.name.ifBlank { selected.label() })
            }
        }
    }
}

@Composable
private fun Suggestions(
    text: String,
    suggestions: List<ContactNumber>,
    onAdd: (ContactNumber) -> Unit,
    onShowNames: (() -> Unit)?,
) {
    val written = text.toRecipient()
    LazyColumn(Modifier.fillMaxSize()) {
        if (written != null) {
            item { Suggestion(stringResource(R.string.new_message_number, written.name)) { onAdd(written) } }
        }
        items(suggestions) { Suggestion(it.name, it.number.value) { onAdd(it) } }
        if (written == null && text.isNotBlank() && suggestions.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.new_message_unknown),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (onShowNames != null) {
            item {
                TextButton(onClick = onShowNames, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(stringResource(R.string.contacts_search))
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
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(title.takeIf { number != null }, number ?: title)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
}

@Preview
@Composable
private fun NewMessageScreenPreview() {
    val sims = listOf(SimCard(0, 1, "Personal"), SimCard(1, 2, "Work"))
    MaterialTheme {
        NewMessageLayout(
            recipients = Recipients(listOf(ContactNumber("Luis", MessageAddress("+15555550101")))),
            search = TextFieldState("An"),
            suggestions = listOf(ContactNumber("Ana", MessageAddress("+15555550100"))),
            sim = SimChoice(sims, sims.first(), multiple = true),
            onAdd = {},
            onSelectSim = {},
            onPick = {},
            onBack = {},
            onShowNames = {},
        ) { MessageInputPreview() }
    }
}
