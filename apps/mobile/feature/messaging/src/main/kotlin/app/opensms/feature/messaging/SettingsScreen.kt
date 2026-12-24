package app.opensms.feature.messaging

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** What the user can touch in the settings of the messages and below all of them. */
private class SettingsActions(
    val onNotifications: () -> Unit,
    val onContacts: () -> Unit,
    val onLink: (String) -> Unit,
)

/**
 * @param version the one of the app.
 * @param bar the main one of the app, because this screen is one of its options.
 * @param gateway the settings of the API, which are in another module.
 */
@Composable
fun SettingsScreen(
    version: String,
    modifier: Modifier = Modifier,
    bar: @Composable () -> Unit,
    gateway: @Composable () -> Unit,
) {
    val viewModel = hiltViewModel<SettingsViewModel>()
    val access by viewModel.access.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.checkAccess() }
    val context = LocalContext.current
    val askForContacts = rememberContactsRequest()
    val actions =
        SettingsActions(
            onNotifications = rememberNotificationsRequest(),
            // Only Android can take the permission away.
            onContacts = { if (access.contacts) context.openAppSettings() else askForContacts() },
            onLink = context::openPage,
        )
    SettingsLayout(version, access, actions, modifier, bar, gateway)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsLayout(
    version: String,
    access: Access,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
    bar: @Composable () -> Unit,
    gateway: @Composable () -> Unit,
) {
    val background = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings),
                        // In line with the titles of the groups.
                        modifier = Modifier.padding(start = 16.dp),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(background, background),
            )
        },
        bottomBar = bar,
        containerColor = background,
    ) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            MessageSettings(access, actions)
            gateway()
            About(version, actions.onLink)
        }
    }
}

@Composable
private fun MessageSettings(
    access: Access,
    actions: SettingsActions,
) {
    val notifications =
        if (access.notifications) R.string.settings_notifications_on else R.string.settings_notifications_off
    val contacts = if (access.contacts) R.string.settings_contacts_on else R.string.settings_contacts_off
    SettingsGroup(stringResource(R.string.settings_messages)) {
        Setting(
            title = stringResource(R.string.settings_notifications),
            detail = stringResource(notifications),
            icon = R.drawable.ic_bell,
            onClick = actions.onNotifications,
        ) { if (access.notifications) OpensOutside() else Pending(stringResource(R.string.settings_turn_on)) }
        Setting(
            title = stringResource(R.string.settings_contacts),
            detail = stringResource(contacts),
            icon = R.drawable.ic_contact,
            onClick = actions.onContacts,
        ) { if (access.contacts) OpensOutside() else Pending(stringResource(R.string.settings_allow)) }
    }
}

/** At the end of a row that opens the settings of Android. */
@Composable
private fun OpensOutside() {
    Icon(
        painter = painterResource(R.drawable.ic_open),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.outline,
    )
}

@Composable
private fun About(
    version: String,
    onLink: (String) -> Unit,
) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val terms = stringResource(R.string.settings_terms_page)
    val privacy = stringResource(R.string.settings_privacy_page)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.settings_version, version),
            color = color,
            style = MaterialTheme.typography.bodySmall,
        )
        FlowRow(horizontalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onLink(terms) }) { Text(stringResource(R.string.settings_terms)) }
            Text("•", color = color)
            TextButton(onClick = { onLink(privacy) }) { Text(stringResource(R.string.settings_privacy)) }
        }
    }
}

@Preview
@Composable
private fun SettingsScreenPreview() {
    MaterialTheme {
        SettingsLayout(
            version = "0.1.0",
            access = Access(notifications = true, contacts = false),
            actions = SettingsActions(onNotifications = {}, onContacts = {}, onLink = {}),
            bar = {},
            gateway = {},
        )
    }
}
