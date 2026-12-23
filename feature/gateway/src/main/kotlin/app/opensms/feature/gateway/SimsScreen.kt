package app.opensms.feature.gateway

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import app.opensms.core.data.SimRecord
import app.opensms.core.data.SimSummary
import app.opensms.core.messaging.SendingOptions
import app.opensms.core.model.MessageStats
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.SimStatus

/** The SIMs that send the messages of the API. */
@Composable
fun SimsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<SimsViewModel>()
    val sims by viewModel.sims.collectAsStateWithLifecycle()
    val wait by viewModel.wait.collectAsStateWithLifecycle()
    SimsLayout(sims, wait, viewModel, onBack, modifier)
}

/**
 * @param sims `null` while they load.
 * @param wait hours that a message waits for a SIM.
 */
@Composable
private fun SimsLayout(
    sims: List<SimSummary>?,
    wait: Int,
    actions: SimActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var changingWait by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(R.string.gateway_sims), onBack, modifier) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            when {
                sims == null -> {
                    Unit
                }

                sims.isEmpty() -> {
                    Message(stringResource(R.string.gateway_sims_empty))
                }

                else -> {
                    if (sims.size > 1) Message(stringResource(R.string.gateway_sims_turns))
                    sims.forEachIndexed { index, sim ->
                        if (index > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Sim(sim, actions)
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Option(
                        title = stringResource(R.string.gateway_sim_wait),
                        detail = pluralStringResource(R.plurals.gateway_sim_wait_detail, wait, wait),
                        onClick = { changingWait = true },
                    )
                }
            }
        }
    }
    if (changingWait) {
        NumberDialog(
            title = stringResource(R.string.gateway_sim_wait_hours),
            value = wait,
            range = SendingOptions.SIM_WAITS,
            onChange = actions::setWait,
            onDismiss = { changingWait = false },
        )
    }
}

@Composable
private fun Sim(
    summary: SimSummary,
    actions: SimActions,
) {
    val sim = summary.sim
    var renaming by rememberSaveable { mutableStateOf(false) }
    Section(stringResource(R.string.gateway_sim, sim.slot + 1))
    if (sim.status == SimStatus.PAUSED) {
        Message(stringResource(R.string.gateway_sim_paused_detail), error = true)
        TextButton(onClick = { actions.resume(sim.slot) }, Modifier.padding(horizontal = 4.dp)) {
            Text(stringResource(R.string.gateway_sim_resume))
        }
    }
    SwitchOption(
        title = stringResource(R.string.gateway_sim_use),
        detail = stringResource(R.string.gateway_sim_use_detail),
        checked = sim.enabled,
        onChange = { actions.enable(sim.slot, it) },
    )
    Option(
        title = stringResource(R.string.gateway_sim_name),
        detail = sim.title(),
        onClick = { renaming = true },
        onClickLabel = stringResource(R.string.gateway_sim_rename),
    )
    Detail(R.string.gateway_status, stringResource(sim.status.title()))
    sim.operator?.let { Detail(R.string.gateway_sim_operator, it) }
    Detail(R.string.gateway_sim_number, sim.number ?: stringResource(R.string.gateway_sim_number_unknown))
    summary.lastUsedAt?.let { Detail(R.string.gateway_sim_last_use, dateOf(it)) }
    MessageStatus.entries.filter { summary.stats[it] > 0 }.forEach {
        Count(stringResource(it.title()), summary.stats[it], it.isProblem)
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
private fun SimsPreview() {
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
    MaterialTheme {
        SimsLayout(
            sims = sims.map { SimSummary(it, MessageStats(mapOf(MessageStatus.DELIVERED to 25)), lastUsedAt = null) },
            wait = 24,
            actions = actions,
            onBack = {},
        )
    }
}
