package app.opensms.feature.gateway

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** A screen with its title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Page(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_gateway_back), stringResource(R.string.gateway_back))
                    }
                },
            )
        },
        content = content,
    )
}

/** The title of a group of options. */
@Composable
internal fun Section(title: String) {
    Text(
        text = title,
        modifier = Modifier.semantics { heading() }.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
internal fun Option(
    title: String,
    detail: String,
    onClick: () -> Unit,
    onClickLabel: String? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        modifier = Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick),
        supportingContent = { Text(detail) },
    )
}

@Composable
internal fun SwitchOption(
    title: String,
    detail: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
        supportingContent = { Text(detail) },
        // The whole row is the switch.
        trailingContent = { Switch(checked, onCheckedChange = null) },
    )
}

@Composable
internal fun Message(
    text: String,
    error: Boolean = false,
) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}
