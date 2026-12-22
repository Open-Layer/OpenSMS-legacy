package app.opensms.feature.gateway

import android.content.ActivityNotFoundException
import android.content.ClipData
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<GatewayViewModel>()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    GatewayLayout(
        status = status,
        options = options,
        onTurn = viewModel::turn,
        onPort = viewModel::setPort,
        onVpn = viewModel::setVpn,
        onStartOnBoot = viewModel::setStartOnBoot,
        onBack = onBack,
        modifier = modifier,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GatewayLayout(
    status: GatewayStatus,
    options: GatewayOptions,
    onTurn: (Boolean) -> Unit,
    onPort: (Int) -> Unit,
    onVpn: (Boolean) -> Unit,
    onStartOnBoot: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingPort by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.gateway_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_gateway_back), stringResource(R.string.gateway_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            SwitchOption(
                title = stringResource(R.string.gateway_enable),
                detail = stringResource(R.string.gateway_enable_detail),
                checked = options.enabled,
                onChange = onTurn,
            )
            if (options.enabled) Status(status)
            Section(stringResource(R.string.gateway_connection))
            Option(
                title = stringResource(R.string.gateway_port),
                detail = options.port.toString(),
                onClick = { editingPort = true },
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
    if (editingPort) PortDialog(options.port, onPort, onDismiss = { editingPort = false })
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
        onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(label, url))) } },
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
            onTurn = {},
            onPort = {},
            onVpn = {},
            onStartOnBoot = {},
            onBack = {},
        )
    }
}
