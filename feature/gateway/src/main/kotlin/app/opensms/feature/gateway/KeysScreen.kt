package app.opensms.feature.gateway

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.ApiKeyRecord

/** The keys that the clients of the API use. */
@Composable
fun KeysScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<KeysViewModel>()
    val keys by viewModel.list.collectAsStateWithLifecycle()
    val newKey by viewModel.newKey.collectAsStateWithLifecycle()
    KeysLayout(keys, viewModel, onBack, modifier)
    newKey?.let { NewKeyDialog(it, onDone = viewModel::forgetNewKey) }
}

/** @param keys `null` while they load. */
@Composable
private fun KeysLayout(
    keys: List<ApiKeyRecord>?,
    actions: KeyActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(R.string.gateway_keys), onBack, modifier) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            if (keys == null) return@Column
            val (revoked, valid) = keys.partition { it.revokedAt != null }
            Message(stringResource(R.string.gateway_keys_detail))
            if (valid.isEmpty()) Message(stringResource(R.string.gateway_keys_empty), error = true)
            TextButton(onClick = { creating = true }, Modifier.padding(horizontal = 4.dp)) {
                Text(stringResource(R.string.gateway_key_create))
            }
            valid.forEach { key(it.id) { Key(it, actions) } }
            if (revoked.isNotEmpty()) Section(stringResource(R.string.gateway_keys_revoked))
            revoked.forEach { Fact(it.title(), dateOf(it.revokedAt ?: 0)) }
        }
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

private enum class KeyDialog { REPLACE, REVOKE }

@Composable
private fun Key(
    key: ApiKeyRecord,
    actions: KeyActions,
) {
    var dialog by rememberSaveable { mutableStateOf<KeyDialog?>(null) }
    Section(key.title())
    key.hint?.let { Detail(R.string.gateway_key_end, it) }
    Detail(R.string.gateway_key_created, dateOf(key.createdAt))
    val lastUse = key.lastUsedAt?.let { dateOf(it) } ?: stringResource(R.string.gateway_key_unused)
    Detail(R.string.gateway_key_last_use, lastUse)
    Row(Modifier.padding(horizontal = 4.dp)) {
        TextButton(onClick = { dialog = KeyDialog.REPLACE }) { Text(stringResource(R.string.gateway_key_replace)) }
        TextButton(onClick = { dialog = KeyDialog.REVOKE }) { Text(stringResource(R.string.gateway_key_revoke)) }
    }
    when (dialog) {
        KeyDialog.REPLACE -> {
            ConfirmDialog(
                title = stringResource(R.string.gateway_key_replace_title, key.title()),
                text = stringResource(R.string.gateway_key_replace_detail),
                action = stringResource(R.string.gateway_key_replace),
                onConfirm = { actions.replace(key.id) },
                onDismiss = { dialog = null },
            )
        }

        KeyDialog.REVOKE -> {
            ConfirmDialog(
                title = stringResource(R.string.gateway_key_revoke_title, key.title()),
                text = stringResource(R.string.gateway_key_revoke_detail),
                action = stringResource(R.string.gateway_key_revoke),
                onConfirm = { actions.revoke(key.id) },
                onDismiss = { dialog = null },
            )
        }

        null -> {
            Unit
        }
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
    MaterialTheme { KeysLayout(keys, actions, onBack = {}) }
}
