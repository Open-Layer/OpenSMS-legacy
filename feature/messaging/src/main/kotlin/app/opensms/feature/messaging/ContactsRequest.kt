package app.opensms.feature.messaging

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** Asks for the contacts, or opens the settings if Android does not show its dialog anymore. */
@Composable
internal fun rememberContactsRequest(): () -> Unit {
    val activity = LocalActivity.current
    var settings by rememberSaveable { mutableStateOf(false) }
    // Android does not say that it did not ask. It only changes this value when the user answers.
    var asked by remember { mutableStateOf(false) }

    fun rationale() = activity?.shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS) == true
    val launcher =
        rememberLauncherForActivityResult(RequestPermission()) { granted ->
            settings = !granted && !asked && !rationale()
        }
    if (settings) {
        ConfirmDialog(
            title = R.string.contacts_settings_title,
            body = R.string.contacts_settings_body,
            confirm = R.string.role_settings,
            onConfirm = {
                val app = Uri.fromParts("package", activity?.packageName, null)
                activity?.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
            },
            onDismiss = { settings = false },
        )
    }
    return {
        asked = rationale()
        launcher.launch(Manifest.permission.READ_CONTACTS)
    }
}
