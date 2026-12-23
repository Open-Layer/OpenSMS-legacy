package app.opensms.core.messaging

import app.opensms.core.data.HistoryFilter
import app.opensms.core.data.HistorySms
import app.opensms.core.data.MessageHistory
import app.opensms.core.data.Position
import app.opensms.core.model.Conversation
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
import java.time.Instant
import javax.inject.Inject

/**
 * An SMS of the phone, for the clients of the API.
 *
 * It is not a data class on purpose: a generated `toString` would expose the text in logs.
 *
 * @property simSlot `null` if the phone could not know it, or if the SIM is not in the phone anymore.
 * @property segments how many SMS it uses, or `null` if it is an incoming message.
 */
class ConversationMessage internal constructor(
    private val sms: HistorySms,
    val simSlot: Int?,
    val segments: Int?,
) {
    /** The one of the queue, if OpenSMS sent it. The others have the one of the message store. */
    val id: String get() = sms.record?.id ?: "sms-${sms.message.id.value}"
    val conversationId: Long get() = sms.conversationId

    /** The other end, or `null` if the phone does not know it. */
    val address: MessageAddress? get() = sms.address
    val text: String get() = sms.message.text.orEmpty()

    /** `null` if it is an incoming message. */
    val status: MessageStatus? get() = sms.record?.status ?: sms.message.status

    /** Why the last attempt failed, also while the message waits for another one. */
    val failure: FailureReason? get() = if (sms.record == null) sms.message.failure else sms.record?.failure
    val date: Instant get() = Instant.ofEpochMilli(sms.message.date)
    val position: Position get() =
        Position(
            sms.message.date,
            sms.message.id.value
                .toString(),
        )
}

/**
 * All the SMS of the phone, also the ones that were not sent through the API.
 *
 * The user has to allow it, which the caller checks. See docs/adr/0007-rest-api-contract-v1.md.
 */
class ApiHistory
    @Inject
    internal constructor(
        private val history: MessageHistory,
        private val sender: MessageSender,
    ) {
        /** @return the SMS of a conversation after that position, from the newest to the oldest. */
        suspend fun messages(
            filter: HistoryFilter,
            after: Position?,
            limit: Int,
        ): List<ConversationMessage> {
            val slots = sender.sims().associate { it.subscriptionId to it.slot }
            return history.messages(filter, after, limit).map { sms ->
                val text = sms.message.text.orEmpty()
                ConversationMessage(
                    sms = sms,
                    simSlot = sms.record?.simSlot ?: slots[sms.message.subscriptionId],
                    segments = if (sms.message.incoming) null else sms.record?.segments ?: sender.countParts(text),
                )
            }
        }

        suspend fun count(filter: HistoryFilter): Int = history.count(filter)

        /** @return the conversations after that position, from the newest to the oldest. */
        suspend fun conversations(
            after: Position?,
            limit: Int,
        ): List<Conversation> = history.conversations(after, limit)

        suspend fun countConversations(): Int = history.countConversations()

        suspend fun hasConversation(id: Long): Boolean = history.hasConversation(id)
    }
