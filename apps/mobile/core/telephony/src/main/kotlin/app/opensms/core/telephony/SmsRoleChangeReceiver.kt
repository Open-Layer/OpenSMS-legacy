package app.opensms.core.telephony

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Android announces the change only to apps that declare this receiver in the manifest.
 *
 * It ignores the content of the broadcast, because the role itself is the source of truth. An intent sent by another
 * app has no effect other than reading the status again.
 */
class SmsRoleChangeReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        mutableChanges.tryEmit(Unit)
    }

    internal companion object {
        private val mutableChanges =
            MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

        val changes: SharedFlow<Unit> = mutableChanges
    }
}
