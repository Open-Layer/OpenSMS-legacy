package app.opensms.core.telephony

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony.Sms.Intents
import android.telephony.SubscriptionManager
import android.util.Log
import app.opensms.core.model.IncomingSms
import app.opensms.core.model.MessageAddress
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Android starts it for each incoming SMS, even if the app is closed. */
@AndroidEntryPoint
class SmsDeliverReceiver : BroadcastReceiver() {
    @Inject
    lateinit var handler: IncomingSmsHandler

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intents.SMS_DELIVER_ACTION) return
        val sms = intent.toIncomingSms(System.currentTimeMillis())
        if (sms == null) {
            Log.w("OpenSMS", "Incoming SMS without readable content")
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                handler.onSms(sms)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Android delivers all the parts of a long message in one intent, already in order. */
internal fun Intent.toIncomingSms(receivedAt: Long): IncomingSms? {
    val parts = Intents.getMessagesFromIntent(this)?.filterNotNull().orEmpty()
    val first = parts.firstOrNull() ?: return null
    val subscriptionId =
        getIntExtra(
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            getIntExtra("subscription", SubscriptionManager.INVALID_SUBSCRIPTION_ID),
        )
    return IncomingSms(
        sender = first.displayOriginatingAddress?.takeIf { it.isNotBlank() }?.let(::MessageAddress),
        text = parts.joinToString("") { it.displayMessageBody.orEmpty() },
        sentAt = first.timestampMillis,
        receivedAt = receivedAt,
        subscriptionId = subscriptionId.takeIf(SubscriptionManager::isValidSubscriptionId),
    )
}
