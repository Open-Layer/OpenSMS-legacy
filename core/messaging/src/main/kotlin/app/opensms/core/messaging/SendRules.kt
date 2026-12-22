package app.opensms.core.messaging

import app.opensms.core.data.AcceptedMessage
import app.opensms.core.data.AcceptedMessages
import app.opensms.core.data.OutgoingRepository
import app.opensms.core.data.isSameNumber
import app.opensms.core.model.MessageAddress
import java.time.Clock
import java.time.Duration
import javax.inject.Inject

/** Decides whether a client of the API can send a message now. The messages of the user do not pass through here. */
internal class SendRules
    @Inject
    constructor(
        private val settings: SendLimitSettings,
        private val destinations: Destinations,
        private val accepted: AcceptedMessages,
        private val outgoing: OutgoingRepository,
        private val clock: Clock,
    ) {
        /** @return `null` if the message can be sent. */
        suspend fun problemOf(
            recipient: MessageAddress,
            simSlot: Int?,
            parts: Int,
        ): ApiResult.Rejected? {
            val limits = settings.limits.value
            val type = destinations.typeOf(recipient)
            return when {
                type == DestinationType.EMERGENCY -> ApiResult.EmergencyNumber

                type == DestinationType.SPECIAL && !limits.specialNumbers -> ApiResult.SpecialNumber

                // It would never fit, even after waiting.
                parts > minOf(limits.sim, limits.simDay, limits.recipient) -> ApiResult.TooManyParts

                else -> waitFor(limits, recipient, simSlot, parts)?.let(ApiResult::LimitReached)
            }
        }

        /** @return how long until the message fits in every limit, or `null` if it already does. */
        private suspend fun waitFor(
            limits: SendLimits,
            recipient: MessageAddress,
            simSlot: Int?,
            parts: Int,
        ): Duration? {
            val now = clock.millis()
            val ofSim = accepted.ofSim(simSlot, now - DAY)
            val ofRecipient = accepted.ofApi(now - RECIPIENT_TIME).filter { isFor(recipient, it) }
            return listOfNotNull(
                ofSim.filter { it.acceptedAt > now - SIM_TIME }.waitFor(parts, limits.sim, SIM_TIME),
                ofSim.waitFor(parts, limits.simDay, DAY),
                ofRecipient.waitFor(parts, limits.recipient, RECIPIENT_TIME),
            ).maxOrNull()?.let { Duration.ofMillis(it - now) }
        }

        /** The records do not have the number, so it reads it from the message store. */
        private suspend fun isFor(
            recipient: MessageAddress,
            message: AcceptedMessage,
        ): Boolean {
            val address = outgoing.find(message.id)?.let { outgoing.read(it.smsId) }?.first ?: return false
            return address == recipient || address.isSameNumber(recipient)
        }

        /** @return when enough of these messages will be older than [time], or `null` if there is already room. */
        private fun List<AcceptedMessage>.waitFor(
            parts: Int,
            limit: Int,
            time: Long,
        ): Long? {
            var excess = sumOf { it.parts } + parts - limit
            if (excess <= 0) return null
            return first { message ->
                excess -= message.parts
                excess <= 0
            }.acceptedAt + time
        }

        private companion object {
            const val MINUTE = 60_000L
            const val RECIPIENT_TIME = 10 * MINUTE
            const val SIM_TIME = 30 * MINUTE
            const val DAY = AcceptedMessages.DAY
        }
    }
