package app.opensms.feature.gateway

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.DeliveryRecord
import app.opensms.core.model.DeliveryProblem

/** Each event that the phone sent, or has to send, to the systems of the user. */
@Composable
fun DeliveriesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<DeliveriesViewModel>()
    val deliveries by viewModel.list.collectAsStateWithLifecycle()
    val hosts by viewModel.hosts.collectAsStateWithLifecycle()
    Page(stringResource(R.string.gateway_deliveries), onBack, modifier) { padding ->
        GrowingList(
            items = deliveries,
            key = { it.id },
            onMore = viewModel.size::grow,
            padding = padding,
            header = {
                Column {
                    Message(stringResource(R.string.gateway_deliveries_detail))
                    if (deliveries?.isEmpty() == true) Message(stringResource(R.string.gateway_events_empty))
                }
            },
        ) { Delivery(it, hosts?.get(it.webhookId)) }
    }
}

@Composable
private fun Delivery(
    delivery: DeliveryRecord,
    host: String?,
) {
    val problem = delivery.problem?.let { stringResource(it.explanation(), delivery.answer ?: 0) }
    val attempts =
        delivery.attempts.takeIf { it > 1 }?.let { pluralStringResource(R.plurals.gateway_delivery_attempts, it, it) }
    ListItem(
        headlineContent = { Text(stringResource(delivery.event.title())) },
        supportingContent = {
            Text(listOfNotNull(dateOf(delivery.createdAt), host, attempts, problem).joinToString(" · "))
        },
        trailingContent = { StatusLabel(delivery.status(), delivery.problem != null) },
    )
}

@StringRes
private fun DeliveryRecord.status(): Int =
    when {
        nextAttemptAt != null -> R.string.gateway_delivery_waiting
        problem != null -> R.string.gateway_delivery_failed
        else -> R.string.gateway_delivery_received
    }

@StringRes
private fun DeliveryProblem.explanation(): Int =
    when (this) {
        DeliveryProblem.NO_CONNECTION -> R.string.gateway_problem_connection
        DeliveryProblem.TIMEOUT -> R.string.gateway_problem_timeout
        DeliveryProblem.BAD_CERTIFICATE -> R.string.gateway_problem_certificate
        DeliveryProblem.NOT_LOCAL -> R.string.gateway_problem_not_local
        DeliveryProblem.REJECTED -> R.string.gateway_problem_rejected
        DeliveryProblem.NO_SECRET -> R.string.gateway_problem_secret
    }
