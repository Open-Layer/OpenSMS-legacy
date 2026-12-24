package app.opensms.core.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.Telephony.Sms
import android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID
import android.util.Log
import app.opensms.core.model.FailureReason
import app.opensms.core.model.IncomingSms
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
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
         * @return the identifier of the message in the store, or `null` if it was not stored.
         */
        suspend fun saveIncoming(sms: IncomingSms): Long? = withContext(Dispatchers.IO) { find(sms) ?: insert(sms) }

        /** @return the identifier of the message in the store, or `null` if it was not stored. */
        internal suspend fun addOutgoing(
            recipient: MessageAddress,
            text: String,
            subscriptionId: Int?,
            date: Long,
        ): Long? =
            withContext(Dispatchers.IO) {
                val values =
                    StoredStatus.of(MessageStatus.QUEUED, null).toContentValues().apply {
                        put(Sms.ADDRESS, recipient.value)
                        put(Sms.BODY, text)
                        put(Sms.DATE, date)
                        put(Sms.SUBSCRIPTION_ID, subscriptionId ?: INVALID_SUBSCRIPTION_ID)
                        put(Sms.READ, 1)
                        put(Sms.SEEN, 1)
                    }
                resolver.insert(Sms.CONTENT_URI, values)?.let(ContentUris::parseId)
            }

        internal suspend fun exists(smsId: Long): Boolean =
            withContext(Dispatchers.IO) {
                // A provider that fails returns no cursor, which does not mean that the message was deleted.
                checkNotNull(resolver.query(uri(smsId), arrayOf(Sms._ID), null, null, null)).use { it.count > 0 }
            }

        /** @return the recipient and the text, or `null` if the message was deleted. */
        internal suspend fun readOutgoing(smsId: Long): Pair<MessageAddress, String>? =
            withContext(Dispatchers.IO) {
                resolver.query(uri(smsId), arrayOf(Sms.ADDRESS, Sms.BODY), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) MessageAddress(cursor.getString(0)) to cursor.getString(1) else null
                }
            }

        /** @return `false` if the message is not in the store. */
        internal suspend fun updateStatus(
            smsId: Long,
            status: MessageStatus,
            failure: FailureReason?,
        ): Boolean =
            withContext(Dispatchers.IO) {
                resolver.update(uri(smsId), StoredStatus.of(status, failure).toContentValues(), null, null) > 0
            }

        /** @return the messages that wait to be sent and those that wait for a result, by their identifiers. */
        internal suspend fun unfinished(): Map<Long, MessageStatus> =
            withContext(Dispatchers.IO) {
                resolver
                    .query(
                        Sms.CONTENT_URI,
                        arrayOf(Sms._ID, Sms.TYPE),
                        "${Sms.TYPE} IN (${Sms.MESSAGE_TYPE_QUEUED}, ${Sms.MESSAGE_TYPE_OUTBOX})",
                        null,
                        null,
                    )?.use { cursor ->
                        buildMap {
                            while (cursor.moveToNext()) {
                                val queued = cursor.getInt(1) == Sms.MESSAGE_TYPE_QUEUED
                                put(cursor.getLong(0), if (queued) MessageStatus.QUEUED else MessageStatus.SUBMITTED)
                            }
                        }
                    }.orEmpty()
            }

        private fun uri(smsId: Long) = ContentUris.withAppendedId(Sms.CONTENT_URI, smsId)

        @Suppress("TooGenericExceptionCaught") // Any error here must not prevent storing the message.
        private fun find(sms: IncomingSms): Long? =
            try {
                resolver
                    .query(
                        Sms.Inbox.CONTENT_URI,
                        arrayOf(Sms._ID),
                        SAME_MESSAGE,
                        arrayOf(sms.address, sms.text, sms.sentAt.toString(), sms.subscription.toString()),
                        null,
                    )?.use { if (it.moveToFirst()) it.getLong(0) else null }
            } catch (e: RuntimeException) {
                Log.w("OpenSMS", "The search for duplicates failed: ${e.javaClass.simpleName}")
                null
            }

        private fun insert(sms: IncomingSms): Long? {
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
            return resolver.insert(Sms.Inbox.CONTENT_URI, values)?.let(ContentUris::parseId)
        }

        private val IncomingSms.address: String get() = sender?.value ?: UNKNOWN_SENDER

        private val IncomingSms.subscription: Int get() = subscriptionId ?: INVALID_SUBSCRIPTION_ID

        private companion object {
            const val UNKNOWN_SENDER = "Unknown"
            const val SAME_MESSAGE =
                "${Sms.ADDRESS} = ? AND ${Sms.BODY} = ? AND ${Sms.DATE_SENT} = ? AND ${Sms.SUBSCRIPTION_ID} = ?"
        }
    }
