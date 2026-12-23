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
    val record: MessageRecord?,
)

/**
 * Which SMS of a conversation to read.
 *
 * @property incoming `null` for both.
 * @property status only the outgoing ones have it.
 * @property since the first date to include.
 * @property before the first date to exclude.
 */
data class HistoryFilter(
    val conversationId: Long,
    val incoming: Boolean? = null,
    val status: MessageStatus? = null,
    val since: Long? = null,
    val before: Long? = null,
)

/** Reads the message store in pages, for the API. The MMS are not included yet. */
class MessageHistory
    @Inject
    internal constructor(
        @ApplicationContext context: Context,
        private val outgoing: MessageDao,
    ) {
        private val resolver = context.contentResolver

        /**
         * @param after with the identifier that the message store uses.
         * @return the SMS that are older than [after], the most recent first.
         */
        suspend fun messages(
            filter: HistoryFilter,
            after: Position?,
            limit: Int,
        ): List<HistorySms> =
            withContext(Dispatchers.IO) {
                val conditions = filter.conditions() + listOfNotNull(after?.condition(Sms.DATE, Sms._ID))
                readSms(conditions.joinToString(" AND ") { "($it)" }, limit)
            }

        suspend fun count(filter: HistoryFilter): Int =
            withContext(Dispatchers.IO) {
                val selection = filter.conditions().joinToString(" AND ") { "($it)" }
                resolver.read(Sms.CONTENT_URI, arrayOf(Sms._ID), selection, null).use { it.count }
            }

        /** @return the conversations with one person that are older than [after], the most recent first. */
        suspend fun conversations(
            after: Position?,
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

        /** @return how many conversations with one person there are. */
        suspend fun countConversations(): Int =
            withContext(Dispatchers.IO) {
                resolver.readConversations(selection = null) { all ->
                    all.count { it.messageCount > 0 && !it.conversation.isGroup }
                }
            }

        /** @return whether it exists and is with one person. */
        suspend fun hasConversation(id: Long): Boolean =
            withContext(Dispatchers.IO) {
                resolver.readConversations("${Threads._ID} = $id") { all -> all.any { !it.conversation.isGroup } }
            }

        private fun HistoryFilter.conditions(): List<String> =
            listOfNotNull(
                NOT_DRAFT,
                "${Sms.THREAD_ID} = $conversationId",
                incoming?.let { "${Sms.TYPE} ${if (it) "=" else "!="} ${Sms.MESSAGE_TYPE_INBOX}" },
                status?.let(StoredStatus::selection),
                since?.let { "${Sms.DATE} >= $it" },
                before?.let { "${Sms.DATE} < $it" },
            )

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

        private fun Position.condition(
            dateColumn: String,
            idColumn: String,
        ) = "$dateColumn < $date OR ($dateColumn = $date AND $idColumn < ${id.toLong()})"

        private val Conversation.isGroup: Boolean get() = recipients.size > 1
    }
