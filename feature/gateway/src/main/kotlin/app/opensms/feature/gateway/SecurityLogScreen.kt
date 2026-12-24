package app.opensms.feature.gateway

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.AuditRecord
import app.opensms.core.model.AuditAction

/** What changed who can use the API, or what they can do. */
@Composable
fun SecurityLogScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<SecurityLogViewModel>()
    val events by viewModel.list.collectAsStateWithLifecycle()
    Page(stringResource(R.string.gateway_log), onBack, modifier) { padding ->
        GrowingList(
            items = events,
            key = { it.id },
            onMore = viewModel.size::grow,
            padding = padding,
            header = {
                Column {
                    if (events?.isEmpty() == true) Message(stringResource(R.string.gateway_events_empty))
                }
            },
        ) { Fact(stringResource(it.action.title()), it.summary()) }
    }
}

@Composable
private fun AuditRecord.summary(): String {
    val isKey = action in setOf(AuditAction.KEY_CREATED, AuditAction.KEY_REPLACED, AuditAction.KEY_REVOKED)
    val subject = detail ?: if (isKey) stringResource(R.string.gateway_key_first) else null
    return listOfNotNull(dateOf(createdAt), subject).joinToString(SEPARATOR)
}

@StringRes
@Suppress("CyclomaticComplexMethod") // It is only a list.
private fun AuditAction.title(): Int =
    when (this) {
        AuditAction.API_ON -> R.string.gateway_log_api_on
        AuditAction.API_OFF -> R.string.gateway_log_api_off
        AuditAction.KEY_CREATED -> R.string.gateway_log_key_created
        AuditAction.KEY_REPLACED -> R.string.gateway_log_key_replaced
        AuditAction.KEY_REVOKED -> R.string.gateway_log_key_revoked
        AuditAction.ADDRESS_BLOCKED -> R.string.gateway_log_blocked
        AuditAction.HISTORY_ON -> R.string.gateway_log_history_on
        AuditAction.HISTORY_OFF -> R.string.gateway_log_history_off
        AuditAction.SPECIAL_NUMBERS_ON -> R.string.gateway_log_special_on
        AuditAction.SPECIAL_NUMBERS_OFF -> R.string.gateway_log_special_off
        AuditAction.VPN_ON -> R.string.gateway_log_vpn_on
        AuditAction.VPN_OFF -> R.string.gateway_log_vpn_off
        AuditAction.WEBHOOK_CREATED -> R.string.gateway_log_webhook_created
        AuditAction.WEBHOOK_CHANGED -> R.string.gateway_log_webhook_changed
        AuditAction.WEBHOOK_DELETED -> R.string.gateway_log_webhook_deleted
        AuditAction.FIREBASE_ON -> R.string.gateway_log_firebase_on
        AuditAction.FIREBASE_OFF -> R.string.gateway_log_firebase_off
    }
