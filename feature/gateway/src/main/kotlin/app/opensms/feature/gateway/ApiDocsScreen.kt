package app.opensms.feature.gateway

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.model.MessageStatus

/** How to use the API, with the address of this phone. The complete contract is a file that the user can save. */
@Composable
fun ApiDocsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<ApiDocsViewModel>()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CONTRACT_TYPE)) { target ->
            target?.let(viewModel::save)
        }
    ApiDocsLayout(
        address = (status as? GatewayStatus.Running)?.urls?.firstOrNull(),
        saved = saved,
        onSave = { launcher.launch(CONTRACT_NAME) },
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * @param address `null` if the API is not running.
 * @param saved whether the last copy of the contract could be saved, or `null` if there is none.
 */
@Composable
private fun ApiDocsLayout(
    address: String?,
    saved: Boolean?,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = address ?: EXAMPLE_ADDRESS
    Page(stringResource(R.string.gateway_docs), onBack, modifier) { padding ->
        PageColumn(padding) {
            Message(stringResource(R.string.gateway_docs_intro))
            Message(stringResource(R.string.gateway_docs_firebase))
            if (address == null) Message(stringResource(R.string.gateway_docs_off, EXAMPLE_ADDRESS))
            Section(stringResource(R.string.gateway_docs_send))
            Command(Endpoint.SEND.command(shown))
            Message(stringResource(R.string.gateway_docs_key))
            Message(stringResource(R.string.gateway_docs_idempotency))
            Group(stringResource(R.string.gateway_docs_fields)) {
                SendField.entries.forEach { Fact(it.title, stringResource(it.detail)) }
            }
            Group(
                title = stringResource(R.string.gateway_docs_endpoints),
                note = stringResource(R.string.gateway_docs_endpoints_detail),
            ) { Endpoint.entries.forEach { Endpoint(it, shown) } }
            Group(stringResource(R.string.gateway_docs_statuses)) {
                MessageStatus.entries.forEach { Fact(it.name, stringResource(it.explanation())) }
            }
            Section(stringResource(R.string.gateway_docs_errors))
            Message(stringResource(R.string.gateway_docs_errors_detail))
            Complete(saved, onSave)
        }
    }
}

@Composable
private fun Complete(
    saved: Boolean?,
    onSave: () -> Unit,
) {
    val browser = LocalUriHandler.current
    Group(stringResource(R.string.gateway_docs_complete)) {
        Option(
            title = stringResource(R.string.gateway_docs_contract),
            onClick = {
                try {
                    onSave()
                } catch (_: ActivityNotFoundException) {
                    // This phone cannot save files, but the guide has a link to the contract.
                    browser.open(GUIDE)
                }
            },
            detail = stringResource(R.string.gateway_docs_contract_detail),
        )
        Option(
            title = stringResource(R.string.gateway_docs_guide),
            onClick = { browser.open(GUIDE) },
            detail = stringResource(R.string.gateway_docs_guide_detail),
        ) { OpensOutside() }
    }
    saved?.let {
        Message(stringResource(if (it) R.string.gateway_docs_saved else R.string.gateway_docs_not_saved), error = !it)
    }
}

@Composable
private fun Endpoint(
    endpoint: Endpoint,
    address: String,
) {
    val copy = rememberCopy(stringResource(R.string.gateway_docs))
    Option(
        title = "${endpoint.method} ${endpoint.path}",
        detail = stringResource(endpoint.summary),
        onClick = { copy(endpoint.command(address)) },
        onClickLabel = stringResource(R.string.gateway_docs_copy),
    )
}

@Composable
private fun Command(text: String) {
    val copy = rememberCopy(stringResource(R.string.gateway_docs))
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(GROUP_CORNER),
        color = MaterialTheme.colorScheme.surfaceBright,
    ) {
        SelectionContainer(Modifier.horizontalScroll(rememberScrollState())) {
            Text(
                text = text,
                modifier = Modifier.padding(16.dp),
                fontFamily = FontFamily.Monospace,
                softWrap = false,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    TextButton(onClick = { copy(text) }, modifier = Modifier.padding(horizontal = 20.dp)) {
        Text(stringResource(R.string.gateway_docs_copy))
    }
}

/** A phone can have no browser. */
internal fun UriHandler.open(address: String) {
    try {
        openUri(address)
    } catch (_: IllegalArgumentException) {
        // There is nothing to open it with, and the contract has the same information.
    }
}

private const val EXAMPLE_ADDRESS = "http://192.168.1.20:8080"
private const val CONTRACT_NAME = "opensms-openapi.yaml"
private const val CONTRACT_TYPE = "application/yaml"
private const val GUIDE = "https://github.com/Open-Layer/OpenSMS/blob/main/docs/api-guide.md"

@Preview
@Composable
private fun ApiDocsPreview() {
    MaterialTheme { ApiDocsLayout(address = EXAMPLE_ADDRESS, saved = null, onSave = {}, onBack = {}) }
}
