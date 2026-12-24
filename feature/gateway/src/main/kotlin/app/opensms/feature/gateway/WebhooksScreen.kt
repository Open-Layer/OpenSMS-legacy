package app.opensms.feature.gateway

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.WebAddress
import app.opensms.core.data.WebhookRecord
import app.opensms.core.data.WebhookSummary
import app.opensms.core.data.chosen
import app.opensms.core.model.WebhookEvent

/**
 * The systems that know what happens to the messages.
 *
 * @param onEdit receives the webhook to change, or `null` for a new one.
 */
@Composable
fun WebhooksScreen(
    onEdit: (String?) -> Unit,
    onLog: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<WebhooksViewModel>()
    val webhooks by viewModel.list.collectAsStateWithLifecycle()
    val newSecret by viewModel.newSecret.collectAsStateWithLifecycle()
    WebhooksLayout(webhooks, viewModel, onEdit, onLog, onBack, modifier)
    newSecret?.let { NewSecretDialog(it, onDone = viewModel::forgetNewSecret) }
}

/** @param webhooks `null` while they load. */
@Composable
private fun WebhooksLayout(
    webhooks: List<WebhookState>?,
    actions: WebhookActions,
    onEdit: (String?) -> Unit,
    onLog: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Page(stringResource(R.string.gateway_notices), onBack, modifier) { padding ->
        PageColumn(padding) {
            if (webhooks == null) return@PageColumn
            Message(stringResource(R.string.gateway_webhooks_explanation))
            webhooks.forEach { key(it.webhook.id) { Webhook(it, actions, onEdit) } }
            Group {
                Option(
                    title = stringResource(R.string.gateway_webhook_create),
                    onClick = { onEdit(null) },
                    icon = R.drawable.ic_gateway_add,
                    accent = true,
                )
                if (webhooks.isNotEmpty()) {
                    Option(
                        title = stringResource(R.string.gateway_deliveries),
                        onClick = onLog,
                        detail = stringResource(R.string.gateway_deliveries_detail),
                        icon = R.drawable.ic_gateway_list,
                    )
                }
            }
        }
    }
}

private enum class WebhookDialog { SECRET, DELETE }

@Composable
private fun Webhook(
    state: WebhookState,
    actions: WebhookActions,
    onEdit: (String?) -> Unit,
) {
    val webhook = state.webhook
    var dialog by rememberSaveable { mutableStateOf<WebhookDialog?>(null) }
    val receives = if (webhook.always) R.string.gateway_webhook_always else R.string.gateway_webhook_requested
    val events = stringResource(R.string.gateway_webhook_events_count, webhook.chosen.size, WebhookEvent.entries.size)
    Group(webhook.host()) {
        SwitchOption(
            title = stringResource(R.string.gateway_webhook_enabled),
            detail = stringResource(R.string.gateway_webhook_enabled_detail),
            checked = webhook.enabled,
            onChange = { actions.enable(webhook.id, it) },
            icon = R.drawable.ic_gateway_webhook,
        )
        Details {
            Detail(R.string.gateway_address, webhook.url)
            Detail(R.string.gateway_webhook_receives, stringResource(receives))
            Detail(R.string.gateway_webhook_events, events)
            state.summary?.let { Summary(it) }
            FlowRow(Modifier.padding(horizontal = 4.dp)) {
                TextButton(onClick = { onEdit(webhook.id) }) { Text(stringResource(R.string.gateway_webhook_edit)) }
                TextButton(onClick = { dialog = WebhookDialog.SECRET }) {
                    Text(stringResource(R.string.gateway_secret_new))
                }
                TextButton(onClick = { dialog = WebhookDialog.DELETE }) {
                    Text(stringResource(R.string.gateway_webhook_delete))
                }
            }
        }
    }
    dialog?.let { Confirmation(it, webhook, actions, onDismiss = { dialog = null }) }
}

@Composable
private fun Summary(summary: WebhookSummary) {
    summary.lastDelivery?.let { Detail(R.string.gateway_webhook_last, dateOf(it)) }
    if (summary.waiting > 0) {
        Message(
            text = pluralStringResource(R.plurals.gateway_webhook_waiting, summary.waiting, summary.waiting),
            indent = 16.dp,
        )
    }
    if (summary.failed > 0) {
        Message(
            text = pluralStringResource(R.plurals.gateway_webhook_failed, summary.failed, summary.failed),
            error = true,
            indent = 16.dp,
        )
    }
}

@Composable
private fun Confirmation(
    dialog: WebhookDialog,
    webhook: WebhookRecord,
    actions: WebhookActions,
    onDismiss: () -> Unit,
) {
    val delete = dialog == WebhookDialog.DELETE
    ConfirmDialog(
        title =
            stringResource(
                if (delete) R.string.gateway_webhook_delete_title else R.string.gateway_secret_new_title,
                webhook.host(),
            ),
        text =
            stringResource(
                if (delete) R.string.gateway_webhook_delete_detail else R.string.gateway_secret_new_detail,
            ),
        action = stringResource(if (delete) R.string.gateway_webhook_delete else R.string.gateway_secret_new),
        onConfirm = { if (delete) actions.delete(webhook.id) else actions.replaceSecret(webhook.id) },
        onDismiss = onDismiss,
    )
}

internal fun WebhookRecord.host(): String = WebAddress.parse(url)?.host ?: url

@Preview
@Composable
private fun WebhooksPreview() {
    val actions =
        object : WebhookActions {
            override fun enable(
                id: String,
                enabled: Boolean,
            ) = Unit

            override fun replaceSecret(id: String) = Unit

            override fun delete(id: String) = Unit
        }
    val webhook =
        WebhookRecord("whk_1", "https://shop.example.com/sms", "", "SENT,DELIVERED", always = true, createdAt = 0)
    val summary = WebhookSummary("whk_1", waiting = 2, failed = 1, lastDelivery = 0)
    MaterialTheme {
        WebhooksLayout(
            listOf(WebhookState(webhook, summary)),
            actions,
            onEdit = {},
            onLog = {},
            onBack = {},
        )
    }
}
