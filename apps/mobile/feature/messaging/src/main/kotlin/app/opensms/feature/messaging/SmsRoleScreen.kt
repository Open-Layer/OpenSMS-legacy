package app.opensms.feature.messaging

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Explains what changes when OpenSMS becomes the default messaging app, before asking for it.
 *
 * @param missing the user rejected or removed the role, so the screen starts with how to restore it.
 */
@Composable
fun SmsRoleScreen(
    missing: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Two separate layouts, so that the screen goes back to the top when it changes.
    if (missing) {
        RoleLayout(modifier) {
            Title(R.string.role_missing_title)
            Body(R.string.role_missing_body)
            RequestButton(onRequest)
            Body(R.string.role_settings_body)
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.role_settings), textAlign = TextAlign.Center)
            }
            Changes()
        }
    } else {
        RoleLayout(modifier) {
            Title(R.string.role_title)
            Body(R.string.role_body)
            Changes()
            RequestButton(onRequest)
        }
    }
}

@Composable
private fun Changes() {
    Point(R.string.role_rcs_title, R.string.role_rcs_body)
    Point(R.string.role_messages_title, R.string.role_messages_body)
    Point(R.string.role_pending_title, R.string.role_pending_body)
}

@Composable
private fun RequestButton(onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.role_request), textAlign = TextAlign.Center)
    }
}

/** For phones or profiles where Android does not allow changing the messaging app. */
@Composable
fun SmsRoleUnavailableScreen(modifier: Modifier = Modifier) {
    RoleLayout(modifier) {
        Title(R.string.role_unavailable_title)
        Body(R.string.role_unavailable_body)
    }
}

@Composable
private fun RoleLayout(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Scaffold(modifier = modifier) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) { content() }
    }
}

@Composable
private fun Title(
    @StringRes text: Int,
) {
    Text(
        text = stringResource(text),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineMedium,
    )
}

@Composable
private fun Body(
    @StringRes text: Int,
) {
    Text(
        text = stringResource(text),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun Point(
    @StringRes title: Int,
    @StringRes body: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Body(body)
    }
}

@Preview
@Composable
private fun SmsRoleScreenPreview() {
    MaterialTheme { SmsRoleScreen(missing = true, onRequest = {}, onOpenSettings = {}) }
}
