package app.opensms.feature.messaging

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.ui.platform.LocalContext

/** Asks for the contacts, or opens the settings if Android does not show its dialog anymore. */
@Composable
internal fun rememberContactsRequest(): () -> Unit {
    val context = LocalContext.current
    var settings by rememberSaveable { mutableStateOf(false) }
    if (settings) {
        ConfirmDialog(
            title = R.string.contacts_settings_title,
            body = R.string.contacts_settings_body,
            confirm = R.string.role_settings,
            onConfirm = context::openAppSettings,
            onDismiss = { settings = false },
        )
    }
    return rememberPermissionRequest(Manifest.permission.READ_CONTACTS, onBlocked = { settings = true })
}

/** Asks for the notifications, or opens their settings if there is nothing to ask for. */
@Composable
internal fun rememberNotificationsRequest(): () -> Unit {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return context::openNotificationSettings
    val permission = Manifest.permission.POST_NOTIFICATIONS
    val request = rememberPermissionRequest(permission, onBlocked = context::openNotificationSettings)
    return {
        // With the permission, only the settings can show the notifications that the user turned off.
        val granted = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        if (granted) context.openNotificationSettings() else request()
    }
}

internal fun Context.openAppSettings() {
    val app = Uri.fromParts("package", packageName, null)
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
}

private fun Context.openNotificationSettings() {
    val settings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    startActivity(settings.putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
}

/** @param onBlocked Android did not show its dialog, because the user has already rejected it. */
@Composable
private fun rememberPermissionRequest(
    permission: String,
    onBlocked: () -> Unit,
): () -> Unit {
    val activity = LocalActivity.current
    // Android does not say that it did not ask. It only changes this value when the user answers.
    var asked by remember { mutableStateOf(false) }

    fun rationale() = activity?.shouldShowRequestPermissionRationale(permission) == true
    val launcher =
        rememberLauncherForActivityResult(RequestPermission()) { granted ->
            if (!granted && !asked && !rationale()) onBlocked()
        }
    return {
        asked = rationale()
        launcher.launch(permission)
    }
}
