package app.opensms.feature.gateway

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.SimSummary
import app.opensms.core.model.MessageStats
import app.opensms.core.model.MessageStatus

/** The state of the API and how many messages it sent. */
@Composable
fun DashboardScreen(
    links: DashboardLinks,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<DashboardViewModel>()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val sims by viewModel.sims.collectAsStateWithLifecycle()
    DashboardLayout(status.takeUnless { options?.enabled == false }, stats, sims.orEmpty(), links, onBack, modifier)
}

/**
 * @param status `null` if the API is off.
 * @param stats `null` while they load.
 */
@Composable
private fun DashboardLayout(
    status: GatewayStatus?,
    stats: MessageStats?,
    sims: List<SimSummary>,
    links: DashboardLinks,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Page(stringResource(R.string.gateway_title), onBack, modifier) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            Option(
                title = stringResource(R.string.gateway_settings),
                detail = status?.summary() ?: stringResource(R.string.gateway_off_detail),
                onClick = links::openSettings,
            )
            if (status == null && (stats?.pending ?: 0) > 0) {
                Message(stringResource(R.string.gateway_pending_off), error = true)
            }
            Section(stringResource(R.string.gateway_stats))
            when {
                stats == null -> Unit
                stats.total == 0 -> Message(stringResource(R.string.gateway_activity_empty))
                else -> Stats(stats, onOpen = links::openMessages)
            }
            Section(stringResource(R.string.gateway_sims))
            sims.forEach { SimOption(it, onClick = links::openSims) }
            if (sims.isEmpty()) Message(stringResource(R.string.gateway_sims_empty))
            Section(stringResource(R.string.gateway_activity))
            Option(
                title = stringResource(R.string.gateway_operations),
                detail = stringResource(R.string.gateway_operations_detail),
                onClick = links::openOperations,
            )
            Option(
                title = stringResource(R.string.gateway_messages),
                detail = stringResource(R.string.gateway_messages_detail),
                onClick = { links.openMessages(null) },
            )
            Option(
                title = stringResource(R.string.gateway_events),
                detail = stringResource(R.string.gateway_events_detail),
                onClick = links::openEvents,
            )
            Section(stringResource(R.string.gateway_docs_help))
            Option(
                title = stringResource(R.string.gateway_docs),
                detail = stringResource(R.string.gateway_docs_detail),
                onClick = links::openDocs,
            )
        }
    }
}

@Composable
private fun Stats(
    stats: MessageStats,
    onOpen: (MessageStatus) -> Unit,
) {
    Message(pluralStringResource(R.plurals.gateway_total, stats.total, stats.total))
    MessageStatus.entries.filter { stats[it] > 0 }.forEach { status ->
        Count(stringResource(status.title()), stats[status], status.isProblem, onClick = { onOpen(status) })
    }
}

@Composable
private fun SimOption(
    summary: SimSummary,
    onClick: () -> Unit,
) {
    val sim = summary.sim
    val stats = summary.stats
    val status = stringResource(if (sim.enabled) sim.status.title() else R.string.gateway_sim_disabled)
    val counts =
        MessageStatus.entries
            .filter { stats[it] > 0 }
            .map { stringResource(R.string.gateway_count, stringResource(it.title()), stats[it]) }
    Option(
        title = stringResource(R.string.gateway_sim_named, sim.slot + 1, sim.title()),
        detail = (listOf(status) + counts).joinToString(" · "),
        onClick = onClick,
    )
}

@Composable
private fun GatewayStatus.summary(): String =
    when (this) {
        GatewayStatus.Off, GatewayStatus.Starting -> stringResource(R.string.gateway_starting)
        GatewayStatus.NoNetwork -> stringResource(R.string.gateway_no_network)
        is GatewayStatus.PortInUse -> stringResource(R.string.gateway_port_in_use, port)
        GatewayStatus.Failed -> stringResource(R.string.gateway_failed)
        is GatewayStatus.Running -> stringResource(R.string.gateway_on_detail, urls.joinToString())
    }

@Preview
@Composable
private fun DashboardPreview() {
    val links =
        object : DashboardLinks {
            override fun openSettings() = Unit

            override fun openOperations() = Unit

            override fun openMessages(status: MessageStatus?) = Unit

            override fun openEvents() = Unit

            override fun openSims() = Unit

            override fun openDocs() = Unit
        }
    MaterialTheme {
        DashboardLayout(
            status = GatewayStatus.Running(listOf("http://192.168.1.20:8080")),
            stats = MessageStats(mapOf(MessageStatus.DELIVERED to 140, MessageStatus.FAILED to 2)),
            sims = emptyList(),
            links = links,
            onBack = {},
        )
    }
}
