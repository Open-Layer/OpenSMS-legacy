package app.opensms.feature.gateway

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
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
import app.opensms.core.messaging.SendingOptions
import kotlinx.coroutines.launch
import java.time.Instant

/** Continues with the API when the user opens the app, because Android or the user can have stopped it. */
@Composable
fun ResumeGateway() {
    val viewModel = hiltViewModel<GatewayViewModel>()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.resume() }
}

/** The state and the settings of the API. */
@Composable
fun GatewayScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<GatewayViewModel>()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val sendingModel = hiltViewModel<SendingViewModel>()
    val sending by sendingModel.options.collectAsStateWithLifecycle()
    val specialNumbers by sendingModel.specialNumbers.collectAsStateWithLifecycle()
    val tokenCreatedAt by viewModel.tokenCreatedAt.collectAsStateWithLifecycle()
    val newToken by viewModel.newToken.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<GatewayDialog?>(null) }
    GatewayLayout(
        status = status,
        options = options,
        sending = sending,
        specialNumbers = specialNumbers,
        tokenCreatedAt = tokenCreatedAt,
        onTurn = { on -> if (on) dialog = GatewayDialog.TURN_ON else viewModel.turnOff() },
        onOpen = { dialog = it },
        onSpecialNumbers = sendingModel::allowSpecialNumbers,
        // Turning it off does not need an explanation.
        onHistory = { on -> if (on) dialog = GatewayDialog.HISTORY else viewModel.setHistory(false) },
        onVpn = viewModel::setVpn,
        onStartOnBoot = viewModel::setStartOnBoot,
        onBack = onBack,
        modifier = modifier,
    )
    dialog?.let { Dialog(it, viewModel, options.port, onDismiss = { dialog = null }) }
    newToken?.let { NewTokenDialog(it, onDone = viewModel::forgetNewToken) }
}

internal enum class GatewayDialog { TURN_ON, REPLACE_TOKEN, HISTORY, PORT, INTERVAL, ATTEMPTS }

@Composable
private fun Dialog(
    dialog: GatewayDialog,
    viewModel: GatewayViewModel,
    port: Int,
    onDismiss: () -> Unit,
) {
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

        GatewayDialog.REPLACE_TOKEN -> {
            ConfirmDialog(
                title = stringResource(R.string.gateway_token_replace),
                text = stringResource(R.string.gateway_token_replace_detail),
                action = stringResource(R.string.gateway_token_create),
                onConfirm = viewModel::createToken,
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
                value = port,
                range = GatewayOptions.PORTS,
                onChange = viewModel::setPort,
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
        detail = stringResource(if (options.enabled) R.string.gateway_on else R.string.gateway_off),
        onClick = onClick,
    )
}

@Composable
private fun GatewayLayout(
    status: GatewayStatus,
    options: GatewayOptions,
    sending: SendingOptions,
    specialNumbers: Boolean,
    tokenCreatedAt: Instant?,
    onTurn: (Boolean) -> Unit,
    onOpen: (GatewayDialog) -> Unit,
    onSpecialNumbers: (Boolean) -> Unit,
    onHistory: (Boolean) -> Unit,
    onVpn: (Boolean) -> Unit,
    onStartOnBoot: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Page(stringResource(R.string.gateway_settings), onBack, modifier) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            SwitchOption(
                title = stringResource(R.string.gateway_enable),
                detail = stringResource(R.string.gateway_enable_detail),
                checked = options.enabled,
                onChange = onTurn,
            )
            if (options.enabled) Status(status)
            tokenCreatedAt?.let { Token(it, onClick = { onOpen(GatewayDialog.REPLACE_TOKEN) }) }
            Section(stringResource(R.string.gateway_sending))
            Option(
                title = stringResource(R.string.gateway_interval),
                detail = pluralStringResource(R.plurals.gateway_interval_detail, sending.interval, sending.interval),
                onClick = { onOpen(GatewayDialog.INTERVAL) },
            )
            Option(
                title = stringResource(R.string.gateway_max_attempts),
                detail =
                    pluralStringResource(R.plurals.gateway_max_attempts_detail, sending.attempts, sending.attempts),
                onClick = { onOpen(GatewayDialog.ATTEMPTS) },
            )
            SwitchOption(
                title = stringResource(R.string.gateway_special),
                detail = stringResource(R.string.gateway_special_detail),
                checked = specialNumbers,
                onChange = onSpecialNumbers,
            )
            Section(stringResource(R.string.gateway_reading))
            SwitchOption(
                title = stringResource(R.string.gateway_history),
                detail = stringResource(R.string.gateway_history_detail),
                checked = options.history,
                onChange = onHistory,
            )
            Section(stringResource(R.string.gateway_connection))
            Option(
                title = stringResource(R.string.gateway_port),
                detail = options.port.toString(),
                onClick = { onOpen(GatewayDialog.PORT) },
            )
            SwitchOption(
                title = stringResource(R.string.gateway_vpn),
                detail = stringResource(R.string.gateway_vpn_detail),
                checked = options.vpn,
                onChange = onVpn,
            )
            Section(stringResource(R.string.gateway_keep))
            SwitchOption(
                title = stringResource(R.string.gateway_boot),
                detail = stringResource(R.string.gateway_boot_detail),
                checked = options.startOnBoot,
                onChange = onStartOnBoot,
            )
            Battery()
        }
    }
}

@Composable
private fun Token(
    createdAt: Instant,
    onClick: () -> Unit,
) {
    val date = DateUtils.formatDateTime(LocalContext.current, createdAt.toEpochMilli(), DATE_AND_TIME)
    Option(
        title = stringResource(R.string.gateway_token),
        detail = stringResource(R.string.gateway_token_detail, date),
        onClick = onClick,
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
    MaterialTheme {
        GatewayLayout(
            status = GatewayStatus.Running(listOf("http://192.168.1.20:8080")),
            options = GatewayOptions(enabled = true),
            sending = SendingOptions(),
            specialNumbers = false,
            tokenCreatedAt = Instant.EPOCH,
            onTurn = {},
            onOpen = {},
            onSpecialNumbers = {},
            onHistory = {},
            onVpn = {},
            onStartOnBoot = {},
            onBack = {},
        )
    }
}

private const val DATE_AND_TIME = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME
