package app.opensms.core.telephony

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder

// Android only offers the messaging role to apps that declare these components.
// Android does not deliver messages to the receivers yet, because the app does not request the permission to receive
// them. Those messages are lost, so the components exist only in debug builds until the real ones replace them.

class PendingSmsReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) = Unit
}

class PendingMmsReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) = Unit
}

/** Android starts it when the user answers a call with a message. It does not send the message. */
class PendingRespondService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
