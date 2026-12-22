package app.opensms.core.messaging

import android.util.Log
import app.opensms.core.data.SmsStore
import app.opensms.core.model.IncomingSms
import app.opensms.core.telephony.IncomingSmsHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import javax.inject.Inject

/** Stores the incoming messages. It tries again after an error, because Android does not deliver them a second time. */
internal class IncomingSmsRecorder(
    private val save: suspend (IncomingSms) -> Boolean,
) : IncomingSmsHandler {
    @Inject
    constructor(store: SmsStore) : this(store::saveIncoming)

    override suspend fun onSms(sms: IncomingSms) {
        repeat(ATTEMPTS) { attempt ->
            if (attempt > 0) delay(RETRY_MILLIS)
            if (trySave(sms)) return
        }
        Log.e(TAG, "An incoming SMS could not be stored")
    }

    @Suppress("TooGenericExceptionCaught") // The store runs in another process and can fail in many ways.
    private suspend fun trySave(sms: IncomingSms): Boolean =
        try {
            save(sms)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            // The message of the exception could contain data of the SMS.
            Log.w(TAG, "Storing an incoming SMS failed: ${e.javaClass.simpleName}")
            false
        }

    private companion object {
        const val TAG = "OpenSMS"
        const val ATTEMPTS = 3
        const val RETRY_MILLIS = 1_000L
    }
}
