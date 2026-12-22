package app.opensms.feature.messaging

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * @param version the one of the app.
 * @param gateway the settings of the API, which are in another module.
 */
@Composable
fun SettingsScreen(
    version: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    gateway: @Composable () -> Unit,
) {
    val viewModel = hiltViewModel<SettingsViewModel>()
    val access by viewModel.access.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.checkAccess() }
    val context = LocalContext.current
    val askForContacts = rememberContactsRequest()
    SettingsLayout(
        version = version,
        access = access,
        onBack = onBack,
        onNotifications = rememberNotificationsRequest(),
        // Only Android can take the permission away.
        onContacts = { if (access.contacts) context.openAppSettings() else askForContacts() },
        modifier = modifier,
        gateway = gateway,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsLayout(
    version: String,
    access: Access,
    onBack: () -> Unit,
    onNotifications: () -> Unit,
    onContacts: () -> Unit,
    modifier: Modifier = Modifier,
    gateway: @Composable () -> Unit,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            Section(stringResource(R.string.settings_messages))
            Setting(stringResource(R.string.settings_notifications), access.notifications.label(), onNotifications)
            Setting(stringResource(R.string.settings_contacts), access.contacts.label(), onContacts)
            gateway()
            Section(stringResource(R.string.settings_about))
            Setting(stringResource(R.string.settings_version), version)
        }
    }
}

@Composable
private fun Boolean.label() = stringResource(if (this) R.string.settings_on else R.string.settings_off)

@Composable
private fun Setting(
    title: String,
    value: String,
    onClick: (() -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        modifier =
            Modifier.fillMaxWidth().then(
                if (onClick ==
                    null
                ) {
                    Modifier
                } else {
                    Modifier.clickable(onClick = onClick)
                },
            ),
        supportingContent = { Text(value) },
    )
}

@Preview
@Composable
private fun SettingsScreenPreview() {
    MaterialTheme {
        SettingsLayout(
            version = "0.1.0",
            access = Access(notifications = true, contacts = false),
            onBack = {},
            onNotifications = {},
            onContacts = {},
        ) {}
    }
}
