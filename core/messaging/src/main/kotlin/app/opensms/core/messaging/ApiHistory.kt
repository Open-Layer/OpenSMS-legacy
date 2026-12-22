package app.opensms.core.messaging

import app.opensms.core.data.AcceptedMessage
import app.opensms.core.data.AcceptedMessages
import app.opensms.core.data.HistoryFilter
import app.opensms.core.data.HistoryPosition
import app.opensms.core.data.HistorySms
import app.opensms.core.data.MessageHistory
import app.opensms.core.data.OutgoingRepository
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
 * @property parts how many SMS it uses, or `null` if it is an incoming message.
 */
class ApiMessage internal constructor(
    private val sms: HistorySms,
    val simSlot: Int?,
    val parts: Int?,
) {
    /** The one that the client received when it sent the message. The others have the one of the message store. */
    val id: String get() = sms.record?.id ?: "$STORE_PREFIX${sms.message.id.value}"
    val conversationId: Long get() = sms.conversationId

    /** The other end, or `null` if the phone does not know it. */
    val address: MessageAddress? get() = sms.address
    val text: String get() = sms.message.text.orEmpty()

    /** `null` if it is an incoming message. */
    val status: MessageStatus? get() = sms.record?.status ?: sms.message.status

    /** Why the last attempt failed, also while the message waits for another one. */
    val failure: FailureReason? get() = if (sms.record == null) sms.message.failure else sms.record?.failure

    /** When the phone accepted or received it. */
    val acceptedAt: Instant get() = Instant.ofEpochMilli(sms.record?.acceptedAt ?: sms.message.date)
    val updatedAt: Instant get() = Instant.ofEpochMilli(sms.record?.updatedAt ?: sms.message.date)
    val position: HistoryPosition get() = HistoryPosition(sms.message.date, sms.message.id.value)

    internal companion object {
        const val STORE_PREFIX = "sms-"
    }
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
        private val outgoing: OutgoingRepository,
        private val accepted: AcceptedMessages,
        private val sender: MessageSender,
    ) {
        /** @return the SMS after that position, from the newest to the oldest. */
        suspend fun messages(
            filter: HistoryFilter,
            after: HistoryPosition?,
            limit: Int,
        ): List<ApiMessage> = history.messages(filter, after, limit).toApi()

        /** @return the conversations after that position, from the newest to the oldest. */
        suspend fun conversations(
            after: HistoryPosition?,
            limit: Int,
        ): List<Conversation> = history.conversations(after, limit)

        suspend fun hasConversation(id: Long): Boolean = history.hasConversation(id)

        /** @return `null` if it does not exist. */
        suspend fun find(id: String): ApiMessage? {
            val smsId =
                if (id.startsWith(ApiMessage.STORE_PREFIX)) {
                    id.removePrefix(ApiMessage.STORE_PREFIX).toLongOrNull()
                } else {
                    outgoing.find(id)?.smsId
                }
            return smsId?.let { history.find(it) }?.let { listOf(it).toApi().single() }
        }

        /** @return `null` if the message was deleted or the message store failed. */
        internal suspend fun read(accepted: AcceptedMessage): ApiMessage? {
            // It also deletes the record if the user deleted the message.
            val exists = outgoing.find(accepted.id)?.let { outgoing.message(it) } != null
            return if (exists) find(accepted.id) else null
        }

        internal suspend fun isDeleted(message: AcceptedMessage): Boolean = outgoing.find(message.id) == null

        private suspend fun List<HistorySms>.toApi(): List<ApiMessage> {
            val sent = accepted.find(mapNotNull { it.record?.id }).associateBy { it.id }
            val slots = sender.sims().associate { it.subscriptionId to it.slot }
            return map { sms ->
                val known = sent[sms.record?.id]
                val incoming = sms.message.incoming
                ApiMessage(
                    sms = sms,
                    simSlot = known?.simSlot ?: sms.record?.simSlot ?: slots[sms.message.subscriptionId],
                    parts = if (incoming) null else known?.parts ?: sender.countParts(sms.message.text.orEmpty()),
                )
            }
        }
    }
