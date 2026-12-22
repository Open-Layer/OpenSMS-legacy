package app.opensms.core.messaging

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Continues with the queue after an alarm, a reboot or an update of the app. The last two remove the alarms. */
@AndroidEntryPoint
class QueueReceiver : BroadcastReceiver() {
    @Inject
    lateinit var queue: SendQueue

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                queue.process()
            } finally {
                pending.finish()
            }
        }
    }
}
