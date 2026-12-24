package app.opensms.feature.gateway

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.Retention
import app.opensms.core.data.SimSummary
import app.opensms.core.data.WebhookRecord
import app.opensms.core.messaging.SendingOptions
import app.opensms.core.model.SimStatus

/** Continues with the API when the user opens the app, because Android or the user can have stopped it. */
@Composable
fun ResumeGateway() {
    val viewModel = hiltViewModel<GatewayViewModel>()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.resume() }
}

/** What the user can open from the settings of the API. */
interface GatewayLinks {
    fun openConnection()

    fun openAccess()

    fun openSending()

    fun openWebhooks()
}

/** What the settings say of the API. The lists and the keys are `null` while they load. */
private class GatewaySummary(
    val status: GatewayStatus,
    val options: GatewayOptions,
    val sending: SendingOptions,
    val keys: Int?,
    val sims: List<SimSummary>?,
    val webhooks: List<WebhookRecord>?,
)

/** The settings of the API, for the ones of the app. */
@Composable
fun GatewayGroup(links: GatewayLinks) {
    val viewModel = hiltViewModel<GatewayViewModel>()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val keys by viewModel.keyCount.collectAsStateWithLifecycle()
    val retention by viewModel.retentionDays.collectAsStateWithLifecycle()
    val sending by hiltViewModel<SendingViewModel>().options.collectAsStateWithLifecycle()
    val sims by hiltViewModel<SimsViewModel>().sims.collectAsStateWithLifecycle()
    val webhooks by hiltViewModel<WebhooksViewModel>().list.collectAsStateWithLifecycle()
    val turnOn = rememberTurnOn(viewModel)
    var changingDays by rememberSaveable { mutableStateOf(false) }
    options?.let {
        GatewayGroupLayout(
            summary = GatewaySummary(status, it, sending, keys, sims, webhooks?.map { it.webhook }),
            days = retention ?: Retention.DEFAULT,
            links = links,
            onEnable = { on -> if (on) turnOn() else viewModel.turnOff() },
            onRetention = { changingDays = true },
        )
    }
    if (changingDays) {
        NumberDialog(
            title = stringResource(R.string.gateway_retention_days),
            detail = stringResource(R.string.gateway_retention_explanation),
            value = retention ?: Retention.DEFAULT,
            range = Retention.RANGE,
            onChange = viewModel::setRetention,
            onDismiss = { changingDays = false },
        )
    }
}

@Composable
private fun GatewayGroupLayout(
    summary: GatewaySummary,
    days: Int,
    links: GatewayLinks,
    onEnable: (Boolean) -> Unit,
    onRetention: () -> Unit,
) {
    Group(stringResource(R.string.gateway_title)) {
        SwitchOption(
            title = stringResource(R.string.gateway_use),
            detail =
                if (summary.options.enabled) summary.status.text() else stringResource(R.string.gateway_enable_detail),
            checked = summary.options.enabled,
            onChange = onEnable,
            icon = R.drawable.ic_gateway_api,
            problem = summary.options.enabled && summary.status.isProblem,
        )
        Option(
            title = stringResource(R.string.gateway_connection),
            onClick = links::openConnection,
            detail = summary.connection(),
            icon = R.drawable.ic_gateway_wifi,
        )
        Option(
            title = stringResource(R.string.gateway_access),
            onClick = links::openAccess,
            detail = summary.access(),
            icon = R.drawable.ic_gateway_key,
        )
        val paused = summary.pausedSims()
        Option(
            title = stringResource(R.string.gateway_sims_sending),
            onClick = links::openSending,
            detail = paused ?: summary.sending(),
            icon = R.drawable.ic_gateway_sim,
            problem = paused != null,
        )
        Option(
            title = stringResource(R.string.gateway_notices),
            onClick = links::openWebhooks,
            detail = summary.notices(),
            icon = R.drawable.ic_gateway_webhook,
        )
        Option(
            title = stringResource(R.string.gateway_retention),
            onClick = onRetention,
            detail = stringResource(R.string.gateway_retention_detail),
            icon = R.drawable.ic_gateway_clock,
        ) { Value(pluralStringResource(R.plurals.gateway_days, days, days)) }
    }
}

@Composable
private fun GatewaySummary.connection(): String {
    val boot = if (options.startOnBoot) stringResource(R.string.gateway_boot_summary) else null
    return listOfNotNull(stringResource(R.string.gateway_port_summary, options.port), boot).joinToString(SEPARATOR)
}

@Composable
private fun GatewaySummary.access(): String {
    val count = keys?.let { pluralStringResource(R.plurals.gateway_keys_count, it, it) }
    val reads = stringResource(if (options.history) R.string.gateway_reads_all else R.string.gateway_reads_api)
    return listOfNotNull(count, reads).joinToString(SEPARATOR)
}

/** @return `null` if there is none. */
@Composable
private fun GatewaySummary.pausedSims(): String? {
    val names =
        sims.orEmpty().filter { it.sim.enabled && it.sim.status == SimStatus.PAUSED }.map {
            stringResource(R.string.gateway_sim, it.sim.slot + 1)
        }
    return if (names.isEmpty()) null else stringResource(R.string.gateway_sims_paused, names.joinToString())
}

@Composable
private fun GatewaySummary.sending(): String {
    val count = sims.orEmpty().count { it.sim.present }
    val phone = if (count > 0) pluralStringResource(R.plurals.gateway_sims_count, count, count) else null
    val interval = pluralStringResource(R.plurals.gateway_interval_summary, sending.interval, sending.interval)
    return listOfNotNull(phone, interval).joinToString(SEPARATOR)
}

@Composable
private fun GatewaySummary.notices(): String {
    val active = webhooks.orEmpty().count { it.enabled }
    return if (active > 0) {
        pluralStringResource(R.plurals.gateway_webhooks_count, active, active)
    } else {
        stringResource(R.string.gateway_webhooks_none)
    }
}

/** Asks before turning on the API, and shows its first key. It is also here while the user copies that key. */
@Composable
internal fun rememberTurnOn(viewModel: GatewayViewModel): () -> Unit {
    var asking by rememberSaveable { mutableStateOf(false) }
    val newKey by viewModel.newKey.collectAsStateWithLifecycle()
    if (asking) {
        ConfirmDialog(
            title = stringResource(R.string.gateway_warning),
            text = stringResource(R.string.gateway_warning_detail),
            action = stringResource(R.string.gateway_turn_on),
            onConfirm = viewModel::turnOn,
            onDismiss = { asking = false },
        )
    }
    newKey?.let { NewKeyDialog(it, onDone = viewModel::forgetNewKey) }
    return { asking = true }
}

internal const val SEPARATOR = " · "

@Preview
@Composable
private fun GatewayGroupPreview() {
    val links =
        object : GatewayLinks {
            override fun openConnection() = Unit

            override fun openAccess() = Unit

            override fun openSending() = Unit

            override fun openWebhooks() = Unit
        }
    val summary =
        GatewaySummary(
            status = GatewayStatus.Running(listOf("http://192.168.1.20:8080")),
            options = GatewayOptions(enabled = true, startOnBoot = true),
            sending = SendingOptions(),
            keys = 2,
            sims = emptyList(),
            webhooks = emptyList(),
        )
    PreviewPage { GatewayGroupLayout(summary, Retention.DEFAULT, links, onEnable = {}, onRetention = {}) }
}
