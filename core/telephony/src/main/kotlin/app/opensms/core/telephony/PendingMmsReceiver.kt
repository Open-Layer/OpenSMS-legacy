package app.opensms.core.telephony

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Android only offers the messaging role to apps that declare this component, so it exists before its function.
 *
 * Android does not deliver MMS to it, because the app does not request the permission to receive them yet.
 */
class PendingMmsReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) = Unit
}
