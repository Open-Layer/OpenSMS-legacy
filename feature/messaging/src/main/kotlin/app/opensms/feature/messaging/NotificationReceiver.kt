package app.opensms.feature.messaging

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Receives what the user does in the notifications, without opening the app. */
@AndroidEntryPoint
internal class NotificationReceiver : BroadcastReceiver() {
    @Inject
    lateinit var notifications: MessageNotifications

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                notifications.perform(intent)
            } finally {
                pending.finish()
            }
        }
    }
}
