package app.opensms.core.messaging

import android.app.Service
import android.content.Intent
import android.os.IBinder
import app.opensms.core.model.MessageAddress
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Android starts it when the user answers a call with a message. The messaging role requires it. */
@AndroidEntryPoint
class RespondService : Service() {
    @Inject
    lateinit var sender: MessageSender

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val recipient = intent?.recipient()
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        CoroutineScope(Dispatchers.Default).launch {
            try {
                if (recipient != null && !text.isNullOrBlank()) sender.send(recipient, text, sim = null)
            } finally {
                stopSelf(startId)
            }
        }
        // Android must not start it again with the same message.
        return START_NOT_STICKY
    }
}

internal fun Intent.recipient(): MessageAddress? =
    data
        ?.schemeSpecificPart
        ?.substringBefore('?')
        ?.takeIf { it.isNotBlank() }
        ?.let(::MessageAddress)
        ?.takeIf { it.isNumber }
