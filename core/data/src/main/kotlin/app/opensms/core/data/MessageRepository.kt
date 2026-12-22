package app.opensms.core.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony.Mms
import android.provider.Telephony.MmsSms
import android.provider.Telephony.Sms
import android.provider.Telephony.Threads
import app.opensms.core.model.Conversation
import app.opensms.core.model.Message
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageId
import app.opensms.core.model.MessageStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The messages that the user sees, read from the message store of Android.
 *
 * The flows emit again after each change in the store. They fail if the store cannot be read, for example because
 * OpenSMS is not the default app anymore.
 */
@Suppress("TooManyFunctions") // All of them are about the same messages.
class MessageRepository
    @Inject
    internal constructor(
        @param:ApplicationContext private val context: Context,
        private val outgoing: OutgoingDao,
    ) {
        private val resolver = context.contentResolver

        /** All the conversations with messages, the most recent first. */
        fun conversations(): Flow<List<Conversation>> =
            observe { readConversations(selection = null).filter { it.messageCount > 0 }.map { it.conversation } }

        /** The conversation, or `null` if it does not exist. */
        fun conversation(id: Long): Flow<Conversation?> =
            observe { readConversations(selection = "${Threads._ID} = $id").firstOrNull()?.conversation }

        /**
         * The last messages of a conversation, the most recent first.
         *
         * @param limit how many to read. If the result has fewer, there are no more.
         */
        fun messages(
            conversationId: Long,
            limit: Int,
        ): Flow<List<Message>> =
            observe {
                // Both are already sorted, so the last messages of the conversation are among the last of each kind.
                (readSms("${Sms.THREAD_ID} = $conversationId AND $NOT_DRAFT", limit) + readMms(conversationId, limit))
                    .sortedByDescending { it.date }
                    .take(limit)
            }

        /** @return how many messages of the conversation are after that one, or `null` if it was deleted. */
        suspend fun countAfter(
            conversationId: Long,
            smsId: Long,
        ): Int? =
            withContext(Dispatchers.IO) {
                val date =
                    resolver
                        .read(Sms.CONTENT_URI, arrayOf(Sms.DATE), "${Sms._ID} = $smsId", null)
                        .use { cursor -> cursor.rows { long(Sms.DATE) }.firstOrNull() } ?: return@withContext null
                val later = "${Sms.DATE} > $date OR (${Sms.DATE} = $date AND ${Sms._ID} > $smsId)"
                val sms = "${Sms.THREAD_ID} = $conversationId AND ($later)"
                val mms = "${Mms.THREAD_ID} = $conversationId AND ${Mms.DATE} >= ${date / MILLIS}"
                resolver.read(Sms.CONTENT_URI, arrayOf(Sms._ID), sms, null).use { it.count } +
                    resolver.read(Mms.CONTENT_URI, arrayOf(Mms._ID), mms, null).use { it.count }
            }

        /** @return the conversation with that number, which is created if it does not exist. */
        suspend fun conversationWith(recipient: MessageAddress): Long =
            withContext(Dispatchers.IO) { Threads.getOrCreateThreadId(context, recipient.value) }

        /** @return the conversation of an SMS, or `null` if the message was deleted. */
        suspend fun conversationOf(smsId: Long): Long? =
            withContext(Dispatchers.IO) {
                resolver.read(Sms.CONTENT_URI, arrayOf(Sms.THREAD_ID), "${Sms._ID} = $smsId", null).use { cursor ->
                    cursor.rows { long(Sms.THREAD_ID) }.firstOrNull()
                }
            }

        /**
         * The incoming SMS that the user has not read, except those that they have already seen in a notification.
         *
         * @return the last ones, the most recent first.
         */
        suspend fun unseen(
            conversationId: Long,
            limit: Int,
        ): List<Message> =
            withContext(Dispatchers.IO) {
                val pending = "${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX} AND ${Sms.READ} = 0 AND ${Sms.SEEN} = 0"
                readSms("${Sms.THREAD_ID} = $conversationId AND $pending", limit)
            }

        suspend fun markRead(conversationId: Long) = mark(conversationId, Sms.READ, Sms.SEEN)

        /** The messages are still unread, but they are not notified again. */
        suspend fun markSeen(conversationId: Long) = mark(conversationId, Sms.SEEN)

        /** Deletes the message and its gateway record. If it was waiting to be sent, it is not sent. */
        suspend fun delete(id: MessageId) =
            finishing {
                when (id.type) {
                    MessageId.Type.SMS -> {
                        resolver.delete(ContentUris.withAppendedId(Sms.CONTENT_URI, id.value), null, null)
                        outgoing.delete(listOf(id.value))
                    }

                    MessageId.Type.MMS -> {
                        resolver.delete(ContentUris.withAppendedId(Mms.CONTENT_URI, id.value), null, null)
                    }
                }
            }

        /** Deletes all the messages of the conversation and their gateway records. */
        suspend fun deleteConversation(id: Long) =
            finishing {
                val smsIds =
                    resolver.read(Sms.CONTENT_URI, arrayOf(Sms._ID), "${Sms.THREAD_ID} = $id", null).use { cursor ->
                        cursor.rows { long(Sms._ID) }.toList()
                    }
                resolver.delete(ContentUris.withAppendedId(Threads.CONTENT_URI, id), null, null)
                smsIds.chunked(MAX_SQL_VARIABLES).forEach { outgoing.delete(it) }
            }

        private suspend fun mark(
            conversationId: Long,
            vararg columns: String,
        ) = withContext(Dispatchers.IO) {
            val values = ContentValues().apply { columns.forEach { put(it, 1) } }
            val selection = "${Sms.THREAD_ID} = $conversationId AND (${columns.joinToString(" OR ") { "$it = 0" }})"
            // SMS and MMS use the same names for these columns.
            resolver.update(Sms.CONTENT_URI, values, selection, null)
            resolver.update(Mms.CONTENT_URI, values, selection, null)
        }

        private fun <T> observe(read: () -> T): Flow<T> =
            resolver.changes(MmsSms.CONTENT_URI).map { read() }.flowOn(Dispatchers.IO)

        /** Closing the screen must not leave a deletion halfway. */
        private suspend fun finishing(block: suspend () -> Unit) =
            withContext(NonCancellable + Dispatchers.IO) { block() }

        private fun readConversations(selection: String?): List<StoredConversation> {
            val addresses = readAddresses()
            val columns =
                arrayOf(
                    Threads._ID,
                    Threads.RECIPIENT_IDS,
                    Threads.SNIPPET,
                    Threads.SNIPPET_CHARSET,
                    Threads.DATE,
                    Threads.READ,
                    Threads.MESSAGE_COUNT,
                )
            return resolver.read(CONVERSATIONS, columns, selection, "${Threads.DATE} DESC").use { cursor ->
                cursor
                    .rows {
                        val recipients = string(Threads.RECIPIENT_IDS).orEmpty().split(" ")
                        // SMS have no character set. For MMS, this is the subject.
                        val isText = int(Threads.SNIPPET_CHARSET) == 0
                        val conversation =
                            Conversation(
                                id = long(Threads._ID),
                                recipients = recipients.mapNotNull { addresses[it.toLongOrNull()] },
                                snippet = string(Threads.SNIPPET).takeIf { isText && !it.isNullOrBlank() },
                                date = long(Threads.DATE),
                                unread = int(Threads.READ) == 0,
                            )
                        StoredConversation(conversation, messageCount = int(Threads.MESSAGE_COUNT))
                    }.toList()
            }
        }

        private fun readAddresses(): Map<Long, MessageAddress> =
            resolver.read(ADDRESSES, null, null, null).use { cursor ->
                cursor
                    .rows { long(Threads._ID) to string("address") }
                    .filterNot { (_, value) -> value.isNullOrBlank() }
                    .associate { (id, value) -> id to MessageAddress(value.orEmpty()) }
            }

        private fun readSms(
            selection: String,
            limit: Int,
        ): List<Message> {
            val columns =
                arrayOf(Sms._ID, Sms.BODY, Sms.DATE, Sms.TYPE, Sms.STATUS, Sms.ERROR_CODE, Sms.SUBSCRIPTION_ID)
            val order = "${Sms.DATE} DESC, ${Sms._ID} DESC"
            return resolver.read(Sms.CONTENT_URI, columns, selection, order).use { cursor ->
                cursor
                    .rows {
                        val stored = StoredStatus(int(Sms.TYPE), int(Sms.STATUS), int(Sms.ERROR_CODE))
                        val status = if (stored.type == Sms.MESSAGE_TYPE_INBOX) null else stored.toStatus()
                        Message(
                            id = MessageId(MessageId.Type.SMS, long(Sms._ID)),
                            text = string(Sms.BODY).orEmpty(),
                            date = long(Sms.DATE),
                            status = status?.first,
                            failure = status?.second,
                            subscriptionId = int(Sms.SUBSCRIPTION_ID).takeIf { it >= 0 },
                        )
                    }.take(limit)
                    .toList()
            }
        }

        private fun readMms(
            conversationId: Long,
            limit: Int,
        ): List<Message> {
            val columns = arrayOf(Mms._ID, Mms.DATE, Mms.MESSAGE_BOX)
            // The store also has the delivery and read reports, which are not messages.
            val selection =
                "${Mms.THREAD_ID} = $conversationId AND ${Mms.MESSAGE_BOX} != ${Mms.MESSAGE_BOX_DRAFTS} " +
                    "AND ${Mms.MESSAGE_TYPE} IN ($MMS_SENT, $MMS_NOTIFICATION, $MMS_RECEIVED)"
            val order = "${Mms.DATE} DESC, ${Mms._ID} DESC"
            return resolver.read(Mms.CONTENT_URI, columns, selection, order).use { cursor ->
                cursor
                    .rows {
                        Message(
                            id = MessageId(MessageId.Type.MMS, long(Mms._ID)),
                            text = null,
                            // Unlike SMS, in seconds.
                            date = long(Mms.DATE) * MILLIS,
                            status =
                                when (int(Mms.MESSAGE_BOX)) {
                                    Mms.MESSAGE_BOX_INBOX -> null
                                    Mms.MESSAGE_BOX_OUTBOX -> MessageStatus.SENDING
                                    Mms.MESSAGE_BOX_FAILED -> MessageStatus.FAILED
                                    else -> MessageStatus.SENT
                                },
                        )
                    }.take(limit)
                    .toList()
            }
        }

        private class StoredConversation(
            val conversation: Conversation,
            val messageCount: Int,
        )

        private companion object {
            const val NOT_DRAFT = "${Sms.TYPE} != ${Sms.MESSAGE_TYPE_DRAFT}"

            /** The list of conversations, without joining it with all the messages. */
            val CONVERSATIONS: Uri =
                Threads.CONTENT_URI
                    .buildUpon()
                    .appendQueryParameter("simple", "true")
                    .build()

            /** The addresses that the conversations refer to. */
            val ADDRESSES: Uri = Uri.withAppendedPath(MmsSms.CONTENT_URI, "canonical-addresses")

            /** Values of the MMS standard for `X-Mms-Message-Type`. */
            const val MMS_SENT = 128
            const val MMS_NOTIFICATION = 130
            const val MMS_RECEIVED = 132

            const val MILLIS = 1_000L

            /** SQLite accepts 999 in Android 10. */
            const val MAX_SQL_VARIABLES = 500
        }
    }
