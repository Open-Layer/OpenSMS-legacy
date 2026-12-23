package app.opensms.core.messaging

import app.opensms.core.data.MessageRepository
import app.opensms.core.data.OutgoingRepository
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageId
import app.opensms.core.model.SimCard
import app.opensms.core.telephony.MessageTransport
import app.opensms.core.telephony.SimCards
import app.opensms.core.telephony.countSmsParts
import javax.inject.Inject

/** What the screens need to write messages. */
class MessageSender
    @Inject
    internal constructor(
        private val queue: SendQueue,
        private val outgoing: OutgoingRepository,
        private val messages: MessageRepository,
        private val simCards: SimCards,
        private val transport: MessageTransport,
    ) {
        /** Whether this build only pretends to send. The user must know it. */
        val simulated: Boolean get() = !transport.sendsRealMessages

        /** The SIMs that can send now. */
        fun sims(): List<SimCard> = simCards.active()

        /** To show the SIM of each message, by its Android identifier. It is empty if the phone can only have one. */
        fun simsByIdentifier(): Map<Int, SimCard> =
            if (simCards.multiple) sims().associateBy { it.subscriptionId } else emptyMap()

        /** The SIM that is used if the user does not choose another one. */
        fun defaultSim(): SimCard? = simCards.default()

        /** @return the ISO code of the country of a SIM, or of the default one, if known. */
        internal fun country(slot: Int?): String? = simCards.country(slot)

        /** @return how many SMS the text uses. The carrier charges each one. */
        fun countParts(text: String): Int = countSmsParts(text)

        /**
         * Stores the message and sends it as soon as possible.
         *
         * @param sim `null` to use the default one.
         * @return whether it was accepted. The result of the send is in the status of the message.
         */
        suspend fun send(
            recipient: MessageAddress,
            text: String,
            sim: SimCard?,
        ): Boolean = queue.enqueue(recipient, text, sim ?: defaultSim()) != null

        /**
         * Replaces a failed message with a new one. Only the user can decide it: the first one could have arrived.
         *
         * @return whether it was accepted. If not, the failed message is still there.
         */
        suspend fun sendAgain(
            id: MessageId,
            sim: SimCard?,
        ): Boolean {
            val (recipient, text) = outgoing.read(id.value).takeIf { id.type == MessageId.Type.SMS } ?: return false
            return send(recipient, text, sim).also { if (it) messages.delete(id) }
        }
    }
