package app.opensms

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.opensms.core.telephony.SmsRole
import app.opensms.core.telephony.SmsRoleStatus
import app.opensms.feature.messaging.SmsRoleScreen
import app.opensms.feature.messaging.SmsRoleUnavailableScreen
import app.opensms.navigation.OpenSmsNavigation

/** Shows the messages only while OpenSMS is the default messaging app. */
@Composable
internal fun OpenSmsApp(smsRole: SmsRole) {
    if (SMS_ROLE_SUPPORTED) SmsRoleGate(smsRole) { OpenSmsNavigation() } else OpenSmsNavigation()
}

@Composable
private fun SmsRoleGate(
    smsRole: SmsRole,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(smsRole.status) }
    // The user has already rejected the role, or had it. Android may not show its dialog again after a rejection.
    var missing by rememberSaveable { mutableStateOf(false) }

    fun refresh() {
        status = smsRole.status
        if (status == SmsRoleStatus.HELD) missing = true
    }

    val request =
        rememberLauncherForActivityResult(StartActivityForResult()) {
            missing = true
            refresh()
        }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }
    // The role can also change while the app is visible, for example in split screen.
    LaunchedEffect(smsRole) { smsRole.changes.collect { refresh() } }

    when (status) {
        SmsRoleStatus.HELD -> {
            content()
        }

        SmsRoleStatus.NOT_HELD -> {
            SmsRoleScreen(
                missing = missing,
                onRequest = { request.launch(smsRole.requestIntent()) },
                onOpenSettings = context::openDefaultApps,
            )
        }

        SmsRoleStatus.UNAVAILABLE -> {
            SmsRoleUnavailableScreen()
        }
    }
}

private fun Context.openDefaultApps() {
    try {
        startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
