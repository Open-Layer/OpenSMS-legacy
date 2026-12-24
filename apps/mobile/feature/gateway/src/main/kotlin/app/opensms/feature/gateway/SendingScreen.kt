package app.opensms.feature.gateway

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.SimRecord
import app.opensms.core.data.SimSummary
import app.opensms.core.messaging.SendingOptions
import app.opensms.core.model.MessageStats
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.SimStatus

/** How the phone sends the messages of the API, and with which SIMs. */
@Composable
fun SendingScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val simsModel = hiltViewModel<SimsViewModel>()
    val sims by simsModel.sims.collectAsStateWithLifecycle()
    Page(stringResource(R.string.gateway_sims_sending), onBack, modifier) { padding ->
        PageColumn(padding) {
            sims?.let { Sims(it, simsModel) }
            Rules(simsModel)
        }
    }
}

@Composable
private fun Sims(
    sims: List<SimSummary>,
    actions: SimActions,
) {
    if (sims.isEmpty()) {
        Message(stringResource(R.string.gateway_sims_empty))
        return
    }
    val note = if (sims.size > 1) R.string.gateway_sims_turns else R.string.gateway_sim_use_detail
    Group(stringResource(R.string.gateway_sims), note = stringResource(note)) {
        sims.forEach { Sim(it, actions) }
    }
}

/** The switch works apart from the rest of the row, which opens the details. */
@Composable
private fun Sim(
    summary: SimSummary,
    actions: SimActions,
) {
    val sim = summary.sim
    val name = stringResource(R.string.gateway_sim_named, sim.slot + 1, sim.title())
    val use = stringResource(R.string.gateway_sim_use, name)
    var open by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ROW_CORNER))
            .background(MaterialTheme.colorScheme.surfaceBright),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Item(
                title = name,
                modifier = Modifier.clickable { open = true },
                detail = stringResource(if (sim.enabled) sim.status.title() else R.string.gateway_sim_disabled),
                icon = R.drawable.ic_gateway_sim,
                problem = sim.enabled && sim.status == SimStatus.PAUSED,
                width = Modifier.weight(1f),
            )
            VerticalDivider(Modifier.height(32.dp))
            Switch(
                checked = sim.enabled,
                onCheckedChange = { actions.enable(sim.slot, it) },
                modifier = Modifier.padding(horizontal = 16.dp).semantics { contentDescription = use },
            )
        }
        if (sim.enabled && sim.status == SimStatus.PAUSED) Paused(onResume = { actions.resume(sim.slot) })
    }
    if (open) SimSheet(summary, name, actions, onDismiss = { open = false })
}

@Composable
private fun Paused(onResume: () -> Unit) {
    Column(
        // In line with the name of the SIM.
        modifier = Modifier.padding(start = 56.dp, end = 16.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.gateway_sim_check),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        FilledTonalButton(onClick = onResume) { Text(stringResource(R.string.gateway_sim_resume)) }
    }
}

@Composable
private fun SimSheet(
    summary: SimSummary,
    name: String,
    actions: SimActions,
    onDismiss: () -> Unit,
) {
    val sim = summary.sim
    var renaming by rememberSaveable { mutableStateOf(false) }
    Sheet(name, onDismiss) {
        Group {
            Details {
                Detail(R.string.gateway_status, stringResource(sim.status.title()))
                sim.operator?.let { Detail(R.string.gateway_sim_operator, it) }
                Detail(R.string.gateway_sim_number, sim.number ?: stringResource(R.string.gateway_sim_number_unknown))
                summary.lastUsedAt?.let { Detail(R.string.gateway_sim_last_use, dateOf(it)) }
            }
            Option(
                title = stringResource(R.string.gateway_sim_rename),
                onClick = { renaming = true },
                icon = R.drawable.ic_gateway_edit,
            )
        }
        if (summary.stats.total > 0) Counts(summary.stats, stringResource(R.string.gateway_messages))
    }
    if (renaming) {
        TextDialog(
            title = stringResource(R.string.gateway_sim_rename),
            value = sim.alias.orEmpty(),
            hint = sim.name,
            onChange = { actions.rename(sim.slot, it) },
            onDismiss = { renaming = false },
        )
    }
}

/** How many messages have each status, without the ones that have none. */
@Composable
internal fun Counts(
    stats: MessageStats,
    title: String,
) {
    Group(title) {
        Details {
            MessageStatus.entries.filter { stats[it] > 0 }.forEach {
                Count(stringResource(it.title()), stats[it], it.isProblem)
            }
        }
    }
}

private enum class Rule { INTERVAL, ATTEMPTS, WAIT }

@Composable
private fun Rules(simsModel: SimsViewModel) {
    val viewModel = hiltViewModel<SendingViewModel>()
    val options by viewModel.options.collectAsStateWithLifecycle()
    var changing by rememberSaveable { mutableStateOf<Rule?>(null) }
    RulesLayout(options, onChange = { changing = it })
    val onDismiss = { changing = null }
    when (changing) {
        Rule.INTERVAL -> {
            NumberDialog(
                title = stringResource(R.string.gateway_interval_seconds),
                value = options.interval,
                range = SendingOptions.INTERVALS,
                onChange = viewModel::setInterval,
                onDismiss = onDismiss,
            )
        }

        Rule.ATTEMPTS -> {
            NumberDialog(
                title = stringResource(R.string.gateway_max_attempts),
                value = options.attempts,
                range = SendingOptions.ATTEMPTS,
                onChange = viewModel::setAttempts,
                onDismiss = onDismiss,
            )
        }

        Rule.WAIT -> {
            NumberDialog(
                title = stringResource(R.string.gateway_sim_wait_hours),
                value = options.simWait,
                range = SendingOptions.SIM_WAITS,
                onChange = simsModel::setWait,
                onDismiss = onDismiss,
            )
        }

        null -> {
            Unit
        }
    }
}

@Composable
private fun RulesLayout(
    options: SendingOptions,
    onChange: (Rule) -> Unit,
) {
    Group(stringResource(R.string.gateway_sending)) {
        Option(
            title = stringResource(R.string.gateway_interval),
            onClick = { onChange(Rule.INTERVAL) },
            detail = stringResource(R.string.gateway_interval_detail),
            icon = R.drawable.ic_gateway_clock,
        ) { Value(stringResource(R.string.gateway_seconds, options.interval)) }
        Option(
            title = stringResource(R.string.gateway_max_attempts),
            onClick = { onChange(Rule.ATTEMPTS) },
            detail = stringResource(R.string.gateway_max_attempts_detail),
            icon = R.drawable.ic_gateway_retry,
        ) { Value(options.attempts.toString()) }
        Option(
            title = stringResource(R.string.gateway_sim_wait),
            onClick = { onChange(Rule.WAIT) },
            detail = stringResource(R.string.gateway_sim_wait_detail),
            icon = R.drawable.ic_gateway_sim,
        ) { Value(stringResource(R.string.gateway_hours, options.simWait)) }
    }
}

/** The name that the user wrote, or the one of Android. */
@Composable
internal fun SimRecord.title(): String = (alias ?: name).ifBlank { stringResource(R.string.gateway_sim, slot + 1) }

@StringRes
internal fun SimStatus.title(): Int =
    when (this) {
        SimStatus.AVAILABLE -> R.string.gateway_sim_available
        SimStatus.NO_SERVICE -> R.string.gateway_sim_no_service
        SimStatus.PAUSED -> R.string.gateway_sim_paused
        SimStatus.ABSENT -> R.string.gateway_sim_absent
    }

@Preview
@Composable
private fun SendingPreview() {
    val actions =
        object : SimActions {
            override fun enable(
                slot: Int,
                enabled: Boolean,
            ) = Unit

            override fun rename(
                slot: Int,
                name: String,
            ) = Unit

            override fun resume(slot: Int) = Unit

            override fun setWait(hours: Int) = Unit
        }
    val sims =
        listOf(
            SimRecord(slot = 0, subscriptionId = 1, name = "Tigo", operator = "Tigo", updatedAt = 0),
            SimRecord(slot = 1, subscriptionId = 2, name = "Claro", pausedAt = 1, updatedAt = 0),
        )
    PreviewPage {
        Sims(sims.map { SimSummary(it, MessageStats(emptyMap()), lastUsedAt = null) }, actions)
        RulesLayout(SendingOptions(), onChange = {})
    }
}
