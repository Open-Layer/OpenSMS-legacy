package app.opensms.core.data

import android.content.ContentValues
import android.content.Context
import android.provider.Telephony.Sms
import android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID
import android.util.Log
import app.opensms.core.model.IncomingSms
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The message store of Android, which is the source of truth for messages.
 *
 * Only the default messaging app can write to it. See docs/adr/0010-persistence-and-data-protection.md.
 */
class SmsStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val resolver = context.contentResolver

        /**
         * Stores the message once. Android delivers it again if the phone restarts before the app finishes.
         *
         * @return whether the message is in the store.
         */
        suspend fun saveIncoming(sms: IncomingSms): Boolean =
            withContext(Dispatchers.IO) { contains(sms) || insert(sms) }

        @Suppress("TooGenericExceptionCaught") // Any error here must not prevent storing the message.
        private fun contains(sms: IncomingSms): Boolean =
            try {
                resolver
                    .query(
                        Sms.Inbox.CONTENT_URI,
                        arrayOf(Sms._ID),
                        SAME_MESSAGE,
                        arrayOf(sms.address, sms.text, sms.sentAt.toString(), sms.subscription.toString()),
                        null,
                    )?.use { it.count > 0 } ?: false
            } catch (e: RuntimeException) {
                Log.w("OpenSMS", "The search for duplicates failed: ${e.javaClass.simpleName}")
                false
            }

        private fun insert(sms: IncomingSms): Boolean {
            val values =
                ContentValues().apply {
                    put(Sms.ADDRESS, sms.address)
                    put(Sms.BODY, sms.text)
                    put(Sms.DATE, sms.receivedAt)
                    put(Sms.DATE_SENT, sms.sentAt)
                    put(Sms.SUBSCRIPTION_ID, sms.subscription)
                    put(Sms.READ, 0)
                    put(Sms.SEEN, 0)
                }
            return resolver.insert(Sms.Inbox.CONTENT_URI, values) != null
        }

        private val IncomingSms.address: String get() = sender?.value ?: UNKNOWN_SENDER

        private val IncomingSms.subscription: Int get() = subscriptionId ?: INVALID_SUBSCRIPTION_ID

        private companion object {
            const val UNKNOWN_SENDER = "Unknown"
            const val SAME_MESSAGE =
                "${Sms.ADDRESS} = ? AND ${Sms.BODY} = ? AND ${Sms.DATE_SENT} = ? AND ${Sms.SUBSCRIPTION_ID} = ?"
        }
    }
