package app.opensms.feature.gateway

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.AcceptedMessage
import app.opensms.core.data.ApiActivity
import app.opensms.core.messaging.ApiMessages
import app.opensms.core.model.MessageStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** Who sent messages through the API, when, and their status. It never has their text. */
@Composable
fun ActivityScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<ActivityViewModel>()
    val messages by viewModel.messages.collectAsStateWithLifecycle(initialValue = null)
    ActivityLayout(messages, onBack, modifier)
}

@HiltViewModel
internal class ActivityViewModel
    @Inject
    constructor(
        messages: ApiMessages,
    ) : ViewModel() {
        val messages: Flow<List<ApiActivity>> = messages.activity
    }

/** @param messages `null` while they load. */
@Composable
private fun ActivityLayout(
    messages: List<ApiActivity>?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Page(stringResource(R.string.gateway_activity), onBack, modifier) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item {
                val empty = messages?.isEmpty() == true
                val text = if (empty) R.string.gateway_activity_empty else R.string.gateway_activity_explanation
                Message(stringResource(text))
            }
            items(messages.orEmpty(), key = { it.message.id }) { Activity(it.message, it.status) }
        }
    }
}

@Composable
private fun Activity(
    message: AcceptedMessage,
    status: MessageStatus?,
) {
    val date = DateUtils.formatDateTime(LocalContext.current, message.acceptedAt, DATE_AND_TIME)
    val sim = message.simSlot?.let { stringResource(R.string.gateway_sim, it + 1) }
    val parts = pluralStringResource(R.plurals.gateway_sms, message.parts, message.parts)
    ListItem(
        headlineContent = { Text(message.client.orEmpty()) },
        supportingContent = { Text(listOfNotNull(date, sim, parts).joinToString(" · ")) },
        trailingContent = {
            val failed = status == MessageStatus.FAILED || status == MessageStatus.UNKNOWN
            Text(
                text = stringResource(nameOf(status)),
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        },
    )
}

/** @param status `null` if the user deleted the message. */
@StringRes
private fun nameOf(status: MessageStatus?): Int =
    when (status) {
        MessageStatus.QUEUED -> R.string.gateway_status_queued
        MessageStatus.SENDING -> R.string.gateway_status_sending
        MessageStatus.SENT -> R.string.gateway_status_sent
        MessageStatus.DELIVERED -> R.string.gateway_status_delivered
        MessageStatus.FAILED -> R.string.gateway_status_failed
        MessageStatus.UNKNOWN -> R.string.gateway_status_unknown
        null -> R.string.gateway_status_deleted
    }

private const val DATE_AND_TIME =
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME

@Preview
@Composable
private fun ActivityPreview() {
    val message = AcceptedMessage("1", simSlot = 0, parts = 2, acceptedAt = 0, client = "192.168.1.20")
    MaterialTheme { ActivityLayout(listOf(ApiActivity(message, MessageStatus.DELIVERED)), onBack = {}) }
}
