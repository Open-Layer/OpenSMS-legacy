package app.opensms.feature.gateway

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.ApiKeyRecord

/** Who can use the API, and what they can do. */
@Composable
fun AccessScreen(
    onLog: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<KeysViewModel>()
    val keys by viewModel.list.collectAsStateWithLifecycle()
    val newKey by viewModel.newKey.collectAsStateWithLifecycle()
    Page(stringResource(R.string.gateway_access), onBack, modifier) { padding ->
        PageColumn(padding) {
            keys?.let { Keys(it, viewModel) }
            Permissions()
            Group {
                Option(
                    title = stringResource(R.string.gateway_log),
                    onClick = onLog,
                    detail = stringResource(R.string.gateway_log_detail),
                    icon = R.drawable.ic_gateway_shield,
                )
            }
        }
    }
    newKey?.let { NewKeyDialog(it, onDone = viewModel::forgetNewKey) }
}

@Composable
private fun Keys(
    keys: List<ApiKeyRecord>,
    actions: KeyActions,
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    val (revoked, valid) = keys.partition { it.revokedAt != null }
    if (valid.isEmpty()) Message(stringResource(R.string.gateway_keys_empty), error = true)
    Group(stringResource(R.string.gateway_keys), note = stringResource(R.string.gateway_keys_detail)) {
        valid.forEach { key(it.id) { Key(it, actions) } }
        Option(
            title = stringResource(R.string.gateway_key_create),
            onClick = { creating = true },
            icon = R.drawable.ic_gateway_add,
            accent = true,
        )
        if (revoked.isNotEmpty()) RevokedKeys(revoked)
    }
    if (creating) {
        TextDialog(
            title = stringResource(R.string.gateway_key_create),
            value = "",
            hint = stringResource(R.string.gateway_key_hint),
            onChange = actions::create,
            onDismiss = { creating = false },
            required = true,
        )
    }
}

/** They do not work, so they are only visible if the user wants to see them. */
@Composable
private fun RevokedKeys(keys: List<ApiKeyRecord>) {
    var open by rememberSaveable { mutableStateOf(false) }
    Option(
        title = stringResource(R.string.gateway_keys_revoked),
        onClick = { open = !open },
        icon = R.drawable.ic_gateway_archive,
        onClickLabel = stringResource(if (open) R.string.gateway_keys_hide else R.string.gateway_keys_show),
    ) { Value(keys.size.toString()) }
    if (open) keys.forEach { Fact(it.title(), dateOf(it.revokedAt ?: 0)) }
}

private enum class KeyDialog { REPLACE, REVOKE }

@Composable
private fun Key(
    key: ApiKeyRecord,
    actions: KeyActions,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<KeyDialog?>(null) }
    val end = key.hint?.let { stringResource(R.string.gateway_key_ends, it) }
    val use =
        key.lastUsedAt?.let { stringResource(R.string.gateway_key_used, dateOf(it)) }
            ?: stringResource(R.string.gateway_key_unused)
    Option(
        title = key.title(),
        onClick = { open = true },
        detail = listOfNotNull(end, use).joinToString(SEPARATOR),
        icon = R.drawable.ic_gateway_key,
    ) {
        // The whole row opens the options.
        Icon(
            painter = painterResource(R.drawable.ic_gateway_more),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (open) KeySheet(key, onChoose = { dialog = it }, onDismiss = { open = false })
    dialog?.let {
        Confirmation(
            dialog = it,
            key = key,
            onConfirm = {
                open = false
                if (it == KeyDialog.REPLACE) actions.replace(key.id) else actions.revoke(key.id)
            },
            onDismiss = { dialog = null },
        )
    }
}

@Composable
private fun KeySheet(
    key: ApiKeyRecord,
    onChoose: (KeyDialog) -> Unit,
    onDismiss: () -> Unit,
) {
    Sheet(key.title(), onDismiss) {
        Group {
            Details {
                key.hint?.let { Detail(R.string.gateway_key_end, it) }
                Detail(R.string.gateway_key_created, dateOf(key.createdAt))
                val use = key.lastUsedAt?.let { dateOf(it) } ?: stringResource(R.string.gateway_key_unused)
                Detail(R.string.gateway_key_last_use, use)
            }
        }
        Group {
            Option(
                title = stringResource(R.string.gateway_key_replace),
                onClick = { onChoose(KeyDialog.REPLACE) },
                icon = R.drawable.ic_gateway_retry,
            )
            Option(
                title = stringResource(R.string.gateway_key_revoke),
                onClick = { onChoose(KeyDialog.REVOKE) },
                icon = R.drawable.ic_gateway_delete,
            )
        }
    }
}

@Composable
private fun Confirmation(
    dialog: KeyDialog,
    key: ApiKeyRecord,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val replace = dialog == KeyDialog.REPLACE
    ConfirmDialog(
        title =
            stringResource(
                if (replace) R.string.gateway_key_replace_title else R.string.gateway_key_revoke_title,
                key.title(),
            ),
        text =
            stringResource(if (replace) R.string.gateway_key_replace_detail else R.string.gateway_key_revoke_detail),
        action = stringResource(if (replace) R.string.gateway_key_replace else R.string.gateway_key_revoke),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

/** What all the keys can do. */
@Composable
private fun Permissions() {
    val viewModel = hiltViewModel<GatewayViewModel>()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val sending = hiltViewModel<SendingViewModel>()
    val specialNumbers by sending.specialNumbers.collectAsStateWithLifecycle()
    var asking by rememberSaveable { mutableStateOf(false) }
    Group(stringResource(R.string.gateway_permissions)) {
        SwitchOption(
            title = stringResource(R.string.gateway_history),
            detail = stringResource(R.string.gateway_history_detail),
            checked = options?.history == true,
            // Turning it off does not need an explanation.
            onChange = { on -> if (on) asking = true else viewModel.setHistory(false) },
            icon = R.drawable.ic_gateway_mail,
        )
        SwitchOption(
            title = stringResource(R.string.gateway_special),
            detail = stringResource(R.string.gateway_special_detail),
            checked = specialNumbers,
            onChange = sending::allowSpecialNumbers,
            icon = R.drawable.ic_gateway_number,
        )
    }
    if (asking) {
        ConfirmDialog(
            title = stringResource(R.string.gateway_history_warning),
            text = stringResource(R.string.gateway_history_warning_detail),
            action = stringResource(R.string.gateway_history_allow),
            onConfirm = { viewModel.setHistory(true) },
            onDismiss = { asking = false },
        )
    }
}

/** The name that the user wrote. The first key does not have one. */
@Composable
internal fun ApiKeyRecord.title(): String = name ?: stringResource(R.string.gateway_key_first)

@Preview
@Composable
private fun KeysPreview() {
    val actions =
        object : KeyActions {
            override fun create(name: String) = Unit

            override fun replace(id: String) = Unit

            override fun revoke(id: String) = Unit
        }
    val keys =
        listOf(
            ApiKeyRecord(id = "key_1", name = null, hash = "1", createdAt = 0, lastUsedAt = 1),
            ApiKeyRecord(id = "key_2", name = "Shop", hash = "2", hint = "x7Qa", createdAt = 0),
            ApiKeyRecord(id = "key_3", name = "Old system", hash = "3", createdAt = 0, revokedAt = 1),
        )
    PreviewPage { Keys(keys, actions) }
}
