package app.opensms.core.data

import android.content.Context
import android.provider.Telephony.Sms
import android.provider.Telephony.Threads
import app.opensms.core.model.Conversation
import app.opensms.core.model.Message
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * An SMS of the history.
 *
 * @property address the other end, or `null` if the store does not know it.
 * @property record `null` if OpenSMS did not send it.
 */
data class HistorySms(
    val message: Message,
    val conversationId: Long,
    val address: MessageAddress?,
    val record: OutgoingRecord?,
)

/** A place in a list that goes from the newest to the oldest. Two elements can have the same date. */
data class HistoryPosition(
    val date: Long,
    val id: Long,
)

/**
 * Which SMS to read. Without conditions, all of them.
 *
 * @property incoming `null` for both.
 * @property status only the outgoing ones have it.
 * @property since the first date to include.
 * @property before the first date to exclude.
 */
data class HistoryFilter(
    val conversationId: Long? = null,
    val incoming: Boolean? = null,
    val status: MessageStatus? = null,
    val number: MessageAddress? = null,
    val since: Long? = null,
    val before: Long? = null,
)

/** Reads the message store in pages, for the API. The MMS are not included yet. */
class MessageHistory
    @Inject
    internal constructor(
        @ApplicationContext context: Context,
        private val outgoing: OutgoingDao,
    ) {
        private val resolver = context.contentResolver

        /** @return the SMS, or `null` if it does not exist or is a draft. */
        suspend fun find(smsId: Long): HistorySms? =
            withContext(Dispatchers.IO) { readSms("${Sms._ID} = $smsId AND $NOT_DRAFT", limit = 1).firstOrNull() }

        /** @return the SMS that are older than [after], the most recent first. */
        suspend fun messages(
            filter: HistoryFilter,
            after: HistoryPosition?,
            limit: Int,
        ): List<HistorySms> =
            withContext(Dispatchers.IO) {
                val conditions =
                    listOfNotNull(
                        NOT_DRAFT,
                        filter.conversationId?.let { "${Sms.THREAD_ID} = $it" },
                        filter.incoming?.let { "${Sms.TYPE} ${if (it) "=" else "!="} ${Sms.MESSAGE_TYPE_INBOX}" },
                        filter.status?.let(StoredStatus::selection),
                        filter.number?.let { "${Sms.THREAD_ID} IN (${conversationsWith(it).joinToString()})" },
                        filter.since?.let { "${Sms.DATE} >= $it" },
                        filter.before?.let { "${Sms.DATE} < $it" },
                        after?.condition(Sms.DATE, Sms._ID),
                    )
                readSms(conditions.joinToString(" AND ") { "($it)" }, limit)
            }

        /** @return the conversations with one person that are older than [after], the most recent first. */
        suspend fun conversations(
            after: HistoryPosition?,
            limit: Int,
        ): List<Conversation> =
            withContext(Dispatchers.IO) {
                resolver.readConversations(after?.condition(Threads.DATE, Threads._ID)) { all ->
                    all
                        .filter { it.messageCount > 0 && !it.conversation.isGroup }
                        .map { it.conversation }
                        .take(limit)
                        .toList()
                }
            }

        /** @return whether it exists and is with one person. */
        suspend fun hasConversation(id: Long): Boolean =
            withContext(Dispatchers.IO) {
                resolver.readConversations("${Threads._ID} = $id") { all -> all.any { !it.conversation.isGroup } }
            }

        /** The same number can be written in several ways, and each one can have its conversation. */
        private fun conversationsWith(number: MessageAddress): List<Long> =
            resolver.readConversations(selection = null) { all ->
                all
                    .map { it.conversation }
                    .filter { conversation ->
                        val recipient = conversation.recipients.singleOrNull()
                        // Some senders are a name.
                        recipient?.value.equals(number.value, ignoreCase = true) ||
                            recipient?.isSameNumber(number) == true
                    }.map { it.id }
                    .toList()
            }

        private suspend fun readSms(
            selection: String,
            limit: Int,
        ): List<HistorySms> {
            val found =
                resolver
                    .read(Sms.CONTENT_URI, SMS_COLUMNS, selection, "${Sms.DATE} DESC, ${Sms._ID} DESC")
                    .use { cursor ->
                        cursor
                            .rows { Triple(sms(), long(Sms.THREAD_ID), string(Sms.ADDRESS)) }
                            .take(limit)
                            .toList()
                    }
            val records = outgoing.ofSms(found.map { (message) -> message.id.value }).associateBy { it.smsId }
            return found.map { (message, conversationId, address) ->
                HistorySms(
                    message = message,
                    conversationId = conversationId,
                    address = address?.takeIf { it.isNotBlank() }?.let(::MessageAddress),
                    record = records[message.id.value],
                )
            }
        }

        private fun HistoryPosition.condition(
            dateColumn: String,
            idColumn: String,
        ) = "$dateColumn < $date OR ($dateColumn = $date AND $idColumn < $id)"

        private val Conversation.isGroup: Boolean get() = recipients.size > 1
    }
