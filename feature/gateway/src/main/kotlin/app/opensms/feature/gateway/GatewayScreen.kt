package app.opensms.feature.gateway

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.data.Retention
import app.opensms.core.messaging.SendingOptions
import kotlinx.coroutines.launch

/** Continues with the API when the user opens the app, because Android or the user can have stopped it. */
@Composable
fun ResumeGateway() {
    val viewModel = hiltViewModel<GatewayViewModel>()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.resume() }
}

/** The state and the settings of the API. */
@Composable
fun GatewayScreen(
    onKeys: () -> Unit,
    onLog: () -> Unit,
    onWebhooks: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<GatewayViewModel>()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val sendingModel = hiltViewModel<SendingViewModel>()
    val sending by sendingModel.options.collectAsStateWithLifecycle()
    val specialNumbers by sendingModel.specialNumbers.collectAsStateWithLifecycle()
    val keys by viewModel.keyCount.collectAsStateWithLifecycle()
    val retention by viewModel.retentionDays.collectAsStateWithLifecycle()
    val newKey by viewModel.newKey.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<GatewayDialog?>(null) }
    GatewayLayout(
        status = status,
        options = options,
        sending = sending,
        specialNumbers = specialNumbers,
        keys = keys,
        retention = retention,
        actions = viewModel,
        onOpen = { dialog = it },
        onSpecialNumbers = sendingModel::allowSpecialNumbers,
        onKeys = onKeys,
        onLog = onLog,
        onWebhooks = onWebhooks,
        onBack = onBack,
        modifier = modifier,
    )
    dialog?.let { Dialog(it, viewModel, onDismiss = { dialog = null }) }
    newKey?.let { NewKeyDialog(it, onDone = viewModel::forgetNewKey) }
}

internal enum class GatewayDialog { TURN_ON, HISTORY, PORT, RETENTION, INTERVAL, ATTEMPTS }

@Composable
private fun Dialog(
    dialog: GatewayDialog,
    viewModel: GatewayViewModel,
    onDismiss: () -> Unit,
) {
    val options by viewModel.options.collectAsStateWithLifecycle()
    val retention by viewModel.retentionDays.collectAsStateWithLifecycle()
    when (dialog) {
        GatewayDialog.TURN_ON -> {
            ConfirmDialog(
                title = stringResource(R.string.gateway_warning),
                text = stringResource(R.string.gateway_warning_detail),
                action = stringResource(R.string.gateway_turn_on),
                onConfirm = viewModel::turnOn,
                onDismiss = onDismiss,
            )
        }

        GatewayDialog.HISTORY -> {
            ConfirmDialog(
                title = stringResource(R.string.gateway_history_warning),
                text = stringResource(R.string.gateway_history_warning_detail),
                action = stringResource(R.string.gateway_history_allow),
                onConfirm = { viewModel.setHistory(true) },
                onDismiss = onDismiss,
            )
        }

        GatewayDialog.PORT -> {
            NumberDialog(
                title = stringResource(R.string.gateway_port),
                value = options?.port ?: GatewayOptions.DEFAULT_PORT,
                range = GatewayOptions.PORTS,
                onChange = viewModel::setPort,
                onDismiss = onDismiss,
            )
        }

        GatewayDialog.RETENTION -> {
            NumberDialog(
                title = stringResource(R.string.gateway_retention_days),
                value = retention ?: Retention.DEFAULT,
                range = Retention.RANGE,
                onChange = viewModel::setRetention,
                onDismiss = onDismiss,
            )
        }

        GatewayDialog.INTERVAL, GatewayDialog.ATTEMPTS -> {
            SendingDialog(dialog, onDismiss)
        }
    }
}

@Composable
private fun SendingDialog(
    dialog: GatewayDialog,
    onDismiss: () -> Unit,
) {
    val viewModel = hiltViewModel<SendingViewModel>()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val interval = dialog == GatewayDialog.INTERVAL
    NumberDialog(
        title = stringResource(if (interval) R.string.gateway_interval else R.string.gateway_max_attempts),
        value = if (interval) options.interval else options.attempts,
        range = if (interval) SendingOptions.INTERVALS else SendingOptions.ATTEMPTS,
        onChange = if (interval) viewModel::setInterval else viewModel::setAttempts,
        onDismiss = onDismiss,
    )
}

/** The entry for the settings of the app. It says whether the API is on. */
@Composable
fun GatewaySetting(onClick: () -> Unit) {
    val viewModel = hiltViewModel<GatewayViewModel>()
    val options by viewModel.options.collectAsStateWithLifecycle()
    Section(stringResource(R.string.gateway_section))
    Option(
        title = stringResource(R.string.gateway_title),
        detail = stringResource(if (options?.enabled == true) R.string.gateway_on else R.string.gateway_off),
        onClick = onClick,
    )
}

/**
 * @param options `null` while they load.
 * @param keys how many keys work.
 * @param retention for how many days OpenSMS keeps what the API did.
 */
@Composable
private fun GatewayLayout(
    status: GatewayStatus,
    options: GatewayOptions?,
    sending: SendingOptions,
    specialNumbers: Boolean,
    keys: Int?,
    retention: Int?,
    actions: GatewayActions,
    onOpen: (GatewayDialog) -> Unit,
    onSpecialNumbers: (Boolean) -> Unit,
    onKeys: () -> Unit,
    onLog: () -> Unit,
    onWebhooks: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Page(stringResource(R.string.gateway_settings), onBack, modifier) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            if (options == null) return@Column
            SwitchOption(
                title = stringResource(R.string.gateway_enable),
                detail = stringResource(R.string.gateway_enable_detail),
                checked = options.enabled,
                onChange = { on -> if (on) onOpen(GatewayDialog.TURN_ON) else actions.turnOff() },
            )
            if (options.enabled) Status(status)
            Security(options, keys ?: 0, actions, onOpen, onKeys, onLog)
            Sending(sending, specialNumbers, onOpen, onSpecialNumbers)
            Section(stringResource(R.string.gateway_notices))
            Option(
                title = stringResource(R.string.gateway_webhooks),
                detail = stringResource(R.string.gateway_webhooks_detail),
                onClick = onWebhooks,
            )
            Connection(options, actions, onPort = { onOpen(GatewayDialog.PORT) })
            Section(stringResource(R.string.gateway_data))
            val days = retention ?: Retention.DEFAULT
            Option(
                title = stringResource(R.string.gateway_retention),
                detail = pluralStringResource(R.plurals.gateway_retention_detail, days, days),
                onClick = { onOpen(GatewayDialog.RETENTION) },
            )
            Section(stringResource(R.string.gateway_keep))
            SwitchOption(
                title = stringResource(R.string.gateway_boot),
                detail = stringResource(R.string.gateway_boot_detail),
                checked = options.startOnBoot,
                onChange = actions::setStartOnBoot,
            )
            Battery()
        }
    }
}

@Composable
private fun Security(
    options: GatewayOptions,
    keys: Int,
    actions: GatewayActions,
    onOpen: (GatewayDialog) -> Unit,
    onKeys: () -> Unit,
    onLog: () -> Unit,
) {
    Section(stringResource(R.string.gateway_security))
    Option(
        title = stringResource(R.string.gateway_keys),
        detail = pluralStringResource(R.plurals.gateway_keys_count, keys, keys),
        onClick = onKeys,
    )
    SwitchOption(
        title = stringResource(R.string.gateway_history),
        detail = stringResource(R.string.gateway_history_detail),
        checked = options.history,
        // Turning it off does not need an explanation.
        onChange = { on -> if (on) onOpen(GatewayDialog.HISTORY) else actions.setHistory(false) },
    )
    Option(
        title = stringResource(R.string.gateway_log),
        detail = stringResource(R.string.gateway_log_detail),
        onClick = onLog,
    )
}

@Composable
private fun Sending(
    options: SendingOptions,
    specialNumbers: Boolean,
    onOpen: (GatewayDialog) -> Unit,
    onSpecialNumbers: (Boolean) -> Unit,
) {
    Section(stringResource(R.string.gateway_sending))
    Option(
        title = stringResource(R.string.gateway_interval),
        detail = pluralStringResource(R.plurals.gateway_interval_detail, options.interval, options.interval),
        onClick = { onOpen(GatewayDialog.INTERVAL) },
    )
    Option(
        title = stringResource(R.string.gateway_max_attempts),
        detail = pluralStringResource(R.plurals.gateway_max_attempts_detail, options.attempts, options.attempts),
        onClick = { onOpen(GatewayDialog.ATTEMPTS) },
    )
    SwitchOption(
        title = stringResource(R.string.gateway_special),
        detail = stringResource(R.string.gateway_special_detail),
        checked = specialNumbers,
        onChange = onSpecialNumbers,
    )
}

@Composable
private fun Connection(
    options: GatewayOptions,
    actions: GatewayActions,
    onPort: () -> Unit,
) {
    Section(stringResource(R.string.gateway_connection))
    Option(title = stringResource(R.string.gateway_port), detail = options.port.toString(), onClick = onPort)
    SwitchOption(
        title = stringResource(R.string.gateway_vpn),
        detail = stringResource(R.string.gateway_vpn_detail),
        checked = options.vpn,
        onChange = actions::setVpn,
    )
}

@Composable
private fun Status(status: GatewayStatus) {
    when (status) {
        GatewayStatus.Off, GatewayStatus.Starting -> Message(stringResource(R.string.gateway_starting))
        GatewayStatus.NoNetwork -> Message(stringResource(R.string.gateway_no_network))
        is GatewayStatus.PortInUse -> Message(stringResource(R.string.gateway_port_in_use, status.port), error = true)
        GatewayStatus.Failed -> Message(stringResource(R.string.gateway_failed), error = true)
        is GatewayStatus.Running -> status.urls.forEach { Address(it) }
    }
}

@Composable
private fun Address(url: String) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.gateway_address)
    Option(
        title = label,
        detail = url,
        onClick = { scope.launch { clipboard.copy(label, url) } },
        onClickLabel = stringResource(R.string.gateway_copy),
    )
}

/** Many manufacturers stop the apps that work without being visible, each one in its own way. */
@Composable
private fun Battery() {
    val context = LocalContext.current
    Column(Modifier.padding(16.dp)) {
        Text(stringResource(R.string.gateway_battery), style = MaterialTheme.typography.bodyLarge)
        Text(
            text = stringResource(batteryAdvice(Build.MANUFACTURER)),
            modifier = Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    TextButton(onClick = context::openBatterySettings, modifier = Modifier.padding(horizontal = 4.dp)) {
        Text(stringResource(R.string.gateway_battery_open))
    }
}

@StringRes
internal fun batteryAdvice(manufacturer: String): Int =
    when (manufacturer.lowercase()) {
        "xiaomi", "redmi", "poco" -> R.string.gateway_battery_xiaomi
        "samsung" -> R.string.gateway_battery_samsung
        "huawei", "honor" -> R.string.gateway_battery_huawei
        "oppo", "realme", "oneplus", "vivo" -> R.string.gateway_battery_oppo
        else -> R.string.gateway_battery_other
    }

private fun Context.openBatterySettings() {
    try {
        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

@Preview
@Composable
private fun GatewayScreenPreview() {
    val actions =
        object : GatewayActions {
            override fun turnOff() = Unit

            override fun setVpn(allowed: Boolean) = Unit

            override fun setStartOnBoot(start: Boolean) = Unit

            override fun setHistory(allowed: Boolean) = Unit
        }
    MaterialTheme {
        GatewayLayout(
            status = GatewayStatus.Running(listOf("http://192.168.1.20:8080")),
            options = GatewayOptions(enabled = true),
            sending = SendingOptions(),
            specialNumbers = false,
            keys = 1,
            retention = Retention.DEFAULT,
            actions = actions,
            onOpen = {},
            onSpecialNumbers = {},
            onKeys = {},
            onLog = {},
            onWebhooks = {},
            onBack = {},
        )
    }
}
