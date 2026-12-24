package app.opensms.feature.gateway

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Something that stands out from the groups. */
@Composable
internal fun Highlight(
    title: String,
    color: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 8.dp),
        shape = RoundedCornerShape(GROUP_CORNER),
        color = color,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}

/**
 * Where the API is, or why it does not work.
 *
 * @param status the one of the API, which is on.
 * @param actions more buttons, after the one that copies the address.
 */
@Composable
internal fun AddressCard(
    title: String,
    status: GatewayStatus,
    actions: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val urls = (status as? GatewayStatus.Running)?.urls.orEmpty()
    Highlight(title, if (status.isProblem) colors.errorContainer else colors.primaryContainer) {
        if (urls.isEmpty()) Text(status.text(), style = MaterialTheme.typography.bodyMedium)
        urls.dropLast(1).forEach {
            Text(it, style = MaterialTheme.typography.titleLarge)
            CopyAddress(it)
        }
        urls.lastOrNull()?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            urls.lastOrNull()?.let { CopyAddress(it) }
            actions()
        }
    }
}

@Composable
internal fun CopyAddress(url: String) {
    val copy = rememberCopy(stringResource(R.string.gateway_address))
    Button(onClick = { copy(url) }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
        Icon(painterResource(R.drawable.ic_gateway_copy), null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(stringResource(R.string.gateway_copy))
    }
}

/** Whether the user has to do something. Without a network, the API starts by itself later. */
internal val GatewayStatus.isProblem: Boolean
    get() = this is GatewayStatus.PortInUse || this == GatewayStatus.Failed

/** What the user has to know of the API while it is on. */
@Composable
internal fun GatewayStatus.text(): String =
    when (this) {
        GatewayStatus.Off, GatewayStatus.Starting -> {
            stringResource(R.string.gateway_starting)
        }

        GatewayStatus.NoNetwork -> {
            stringResource(R.string.gateway_no_network)
        }

        is GatewayStatus.PortInUse -> {
            stringResource(R.string.gateway_port_in_use, port)
        }

        GatewayStatus.Failed -> {
            stringResource(R.string.gateway_failed)
        }

        is GatewayStatus.Running -> {
            stringResource(R.string.gateway_on_detail, urls.joinToString { it.substringAfter("://") })
        }
    }
