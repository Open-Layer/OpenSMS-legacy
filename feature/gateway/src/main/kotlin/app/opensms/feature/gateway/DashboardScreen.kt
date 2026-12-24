package app.opensms.feature.gateway

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.Retention
import app.opensms.core.data.SimRecord
import app.opensms.core.model.MessageStats
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.SimStatus
import java.text.NumberFormat

/** What the user can change from the dashboard. */
private interface DashboardActions {
    fun turnOn()

    fun resume(slot: Int)
}

/**
 * @property status `null` if the API is off.
 * @property stats `null` while they load.
 * @property paused the SIMs that need the user.
 * @property days for how long OpenSMS keeps the messages of the API.
 */
private class Dashboard(
    val status: GatewayStatus?,
    val stats: MessageStats?,
    val paused: List<SimRecord>,
    val days: Int,
)

/** The state of the API and how many messages it sent. */
@Composable
fun DashboardScreen(
    links: DashboardLinks,
    modifier: Modifier = Modifier,
    bar: @Composable () -> Unit,
) {
    val viewModel = hiltViewModel<GatewayViewModel>()
    val simsModel = hiltViewModel<SimsViewModel>()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val days by viewModel.retentionDays.collectAsStateWithLifecycle()
    val stats by hiltViewModel<DashboardViewModel>().stats.collectAsStateWithLifecycle()
    val sims by simsModel.sims.collectAsStateWithLifecycle()
    val turnOn = rememberTurnOn(viewModel)
    val actions =
        object : DashboardActions {
            override fun turnOn() = turnOn()

            override fun resume(slot: Int) = simsModel.resume(slot)
        }
    MainPage(stringResource(R.string.gateway_api), bar, modifier) { padding ->
        PageColumn(padding) {
            options?.let {
                Dashboard(
                    Dashboard(
                        status = status.takeIf { _ -> it.enabled },
                        stats = stats,
                        paused = sims.orEmpty().map { it.sim }.filter { it.enabled && it.status == SimStatus.PAUSED },
                        days = days ?: Retention.DEFAULT,
                    ),
                    links,
                    actions,
                )
            }
        }
    }
}

@Composable
private fun Dashboard(
    state: Dashboard,
    links: DashboardLinks,
    actions: DashboardActions,
) {
    if (state.status == null) {
        Off(pending = (state.stats?.pending ?: 0) > 0, links, actions)
    } else {
        AddressCard(
            stringResource(R.string.gateway_on_title),
            state.status,
        ) { HowToUse(links, LocalContentColor.current) }
    }
    state.paused.forEach { key(it.slot) { PausedCard(it, onResume = { actions.resume(it.slot) }) } }
    Section(pluralStringResource(R.plurals.gateway_stats, state.days, state.days))
    when {
        state.stats == null -> Unit
        state.stats.total == 0 -> Message(stringResource(R.string.gateway_activity_empty))
        else -> Tiles(state.stats, onOpen = links::openMessages)
    }
    Group(stringResource(R.string.gateway_activity)) {
        Option(
            title = stringResource(R.string.gateway_operations),
            onClick = links::openOperations,
            detail = stringResource(R.string.gateway_operations_detail),
            icon = R.drawable.ic_gateway_list,
        )
        Option(
            title = stringResource(R.string.gateway_messages),
            onClick = { links.openMessages(null) },
            detail = stringResource(R.string.gateway_messages_detail),
            icon = R.drawable.ic_gateway_chat,
        )
        Option(
            title = stringResource(R.string.gateway_events),
            onClick = links::openEvents,
            detail = stringResource(R.string.gateway_events_detail),
            icon = R.drawable.ic_gateway_clock,
        )
    }
}

/** @param pending whether there are messages that wait for the API. */
@Composable
private fun Off(
    pending: Boolean,
    links: DashboardLinks,
    actions: DashboardActions,
) {
    Highlight(stringResource(R.string.gateway_off_title), MaterialTheme.colorScheme.surfaceBright) {
        Text(
            text = stringResource(if (pending) R.string.gateway_pending_off else R.string.gateway_enable_detail),
            color = if (pending) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = actions::turnOn) { Text(stringResource(R.string.gateway_turn_on)) }
            HowToUse(links)
        }
    }
}

/** @param color the one that can be read on its background. */
@Composable
private fun HowToUse(
    links: DashboardLinks,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    TextButton(onClick = links::openDocs, colors = ButtonDefaults.textButtonColors(contentColor = color)) {
        Text(stringResource(R.string.gateway_docs_open))
    }
}

@Composable
private fun PausedCard(
    sim: SimRecord,
    onResume: () -> Unit,
) {
    val name = stringResource(R.string.gateway_sim_named, sim.slot + 1, sim.title())
    Highlight(stringResource(R.string.gateway_paused_title, name), MaterialTheme.colorScheme.errorContainer) {
        Text(stringResource(R.string.gateway_sim_check), style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onResume) { Text(stringResource(R.string.gateway_sim_resume)) }
    }
}

/** The canceled messages are not here, because nobody has to do anything with them. */
@Composable
private fun Tiles(
    stats: MessageStats,
    onOpen: (MessageGroup) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(MessageGroup.WAITING, MessageGroup.SENT, MessageGroup.PROBLEM).forEach { group ->
            Tile(group, stats.count(group), onClick = { onOpen(group) }, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun Tile(
    group: MessageGroup,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val problem = group == MessageGroup.PROBLEM && count > 0
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GROUP_CORNER),
        color = if (problem) colors.errorContainer else colors.surfaceBright,
    ) {
        Column(
            modifier =
                Modifier
                    .clickable(
                        onClick = onClick,
                    ).semantics(mergeDescendants = true) {}
                    .padding(12.dp, 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(NumberFormat.getIntegerInstance().format(count), style = MaterialTheme.typography.headlineSmall)
            Text(
                text = stringResource(group.title),
                // With a very large text, a word can be longer than the tile.
                style = MaterialTheme.typography.bodyMedium.copy(hyphens = Hyphens.Auto),
            )
        }
    }
}

@Preview
@Composable
private fun DashboardPreview() {
    val links =
        object : DashboardLinks {
            override fun openOperations() = Unit

            override fun openMessages(group: MessageGroup?) = Unit

            override fun openEvents() = Unit

            override fun openDocs() = Unit
        }
    val actions =
        object : DashboardActions {
            override fun turnOn() = Unit

            override fun resume(slot: Int) = Unit
        }
    val state =
        Dashboard(
            status = GatewayStatus.Running(listOf("http://192.168.1.20:8080")),
            stats = MessageStats(mapOf(MessageStatus.DELIVERED to 140, MessageStatus.FAILED to 2)),
            paused = listOf(SimRecord(slot = 1, subscriptionId = 2, name = "Claro", pausedAt = 1, updatedAt = 0)),
            days = Retention.DEFAULT,
        )
    PreviewPage { Dashboard(state, links, actions) }
}
