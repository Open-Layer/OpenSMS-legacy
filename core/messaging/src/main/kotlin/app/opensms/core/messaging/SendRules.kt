package app.opensms.core.messaging

import app.opensms.core.model.MessageAddress
import javax.inject.Inject

/** Decides whether a client of the API can send a message. The messages of the user do not pass through here. */
internal class SendRules
    @Inject
    constructor(
        private val settings: DestinationSettings,
        private val destinations: Destinations,
    ) {
        /** @return `null` if the message can be sent. */
        fun problemOf(
            recipient: MessageAddress,
            parts: Int,
        ): ApiResult.Rejected? {
            val type = destinations.typeOf(recipient)
            return when {
                type == DestinationType.EMERGENCY -> ApiResult.EmergencyNumber
                type == DestinationType.SPECIAL && !settings.specialNumbers.value -> ApiResult.SpecialNumber
                parts > MAX_PARTS -> ApiResult.TooManyParts
                else -> null
            }
        }

        internal companion object {
            /** Each part has its number in one byte, in 3GPP TS 23.040, section 9.2.3.24.1. */
            const val MAX_PARTS = 255
        }
    }
