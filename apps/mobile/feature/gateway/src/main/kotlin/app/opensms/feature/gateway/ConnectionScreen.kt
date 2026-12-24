package app.opensms.feature.gateway

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Where the API is, and what keeps it there. */
@Composable
fun ConnectionScreen(
    onFirebase: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<GatewayViewModel>()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    var changingPort by rememberSaveable { mutableStateOf(false) }
    ConnectionLayout(
        status = status,
        options = options,
        actions = viewModel,
        onPort = { changingPort = true },
        onBack = onBack,
        modifier = modifier,
    ) { FirebaseOption(onFirebase) }
    if (changingPort) {
        NumberDialog(
            title = stringResource(R.string.gateway_port),
            value = options?.port ?: GatewayOptions.DEFAULT_PORT,
            range = GatewayOptions.PORTS,
            onChange = viewModel::setPort,
            onDismiss = { changingPort = false },
        )
    }
}

/**
 * @param options `null` while they load.
 * @param internet the rows about the requests that come from outside the network.
 */
@Composable
private fun ConnectionLayout(
    status: GatewayStatus,
    options: GatewayOptions?,
    actions: ConnectionActions,
    onPort: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    internet: @Composable () -> Unit = {},
) {
    Page(stringResource(R.string.gateway_connection), onBack, modifier) { padding ->
        PageColumn(padding) {
            if (options == null) return@PageColumn
            val title = stringResource(R.string.gateway_address_title)
            if (options.enabled) {
                AddressCard(title, status)
            } else {
                Highlight(title, MaterialTheme.colorScheme.surfaceBright) {
                    Text(stringResource(R.string.gateway_address_off), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Group(stringResource(R.string.gateway_network)) {
                Option(
                    title = stringResource(R.string.gateway_port),
                    onClick = onPort,
                    icon = R.drawable.ic_gateway_port,
                ) { Value(options.port.toString()) }
                SwitchOption(
                    title = stringResource(R.string.gateway_vpn),
                    detail = stringResource(R.string.gateway_vpn_detail),
                    checked = options.vpn,
                    onChange = actions::setVpn,
                    icon = R.drawable.ic_gateway_lock,
                )
            }
            Group(stringResource(R.string.gateway_internet)) { internet() }
            Group(stringResource(R.string.gateway_keep)) {
                SwitchOption(
                    title = stringResource(R.string.gateway_boot),
                    detail = stringResource(R.string.gateway_boot_detail),
                    checked = options.startOnBoot,
                    onChange = actions::setStartOnBoot,
                    icon = R.drawable.ic_gateway_power,
                )
                Battery()
            }
        }
    }
}

/** Many manufacturers stop the apps that work without being visible, each one in its own way. */
@Composable
private fun Battery() {
    val context = LocalContext.current
    Option(
        title = stringResource(R.string.gateway_battery),
        onClick = context::openBatterySettings,
        detail = stringResource(batteryAdvice(Build.MANUFACTURER)),
        icon = R.drawable.ic_gateway_battery,
        onClickLabel = stringResource(R.string.gateway_battery_open),
    ) { OpensOutside() }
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
private fun ConnectionPreview() {
    val actions =
        object : ConnectionActions {
            override fun setVpn(allowed: Boolean) = Unit

            override fun setStartOnBoot(start: Boolean) = Unit
        }
    MaterialTheme {
        ConnectionLayout(
            status = GatewayStatus.Running(listOf("http://192.168.1.20:8080")),
            options = GatewayOptions(enabled = true),
            actions = actions,
            onPort = {},
            onBack = {},
        )
    }
}
