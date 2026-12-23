package app.opensms.core.messaging

import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat.E164
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * A number that a client of the API wrote.
 *
 * @property number in the E.164 format, or as the client wrote it if it is not valid.
 * @property problem why the API cannot send to it, or `null` if it can.
 */
internal data class Recipient(
    val number: String,
    val problem: FailureReason?,
) {
    /** Without the number, so that an accidental log does not expose it. */
    override fun toString(): String = "Recipient(problem=$problem)"
}

/** Decides to which numbers the API can send. The messages of the user do not pass through here. */
internal class PhoneNumbers
    @Inject
    constructor(
        private val settings: DestinationSettings,
        private val destinations: Destinations,
    ) {
        /** @param country of the numbers without the code of the country. */
        suspend fun check(
            text: String,
            country: String?,
        ): Recipient {
            val number = normalize(text, country) ?: return Recipient(text, FailureReason.INVALID_NUMBER)
            val problem =
                when (destinations.typeOf(MessageAddress(number))) {
                    DestinationType.EMERGENCY -> FailureReason.EMERGENCY_NUMBER
                    DestinationType.SPECIAL -> FailureReason.SPECIAL_NUMBER.takeIf { !settings.specialNumbers.first() }
                    DestinationType.NORMAL -> null
                }
            return Recipient(number, problem)
        }

        /** @return the number in the E.164 format, or only its digits if it is a short code. */
        fun normalize(
            text: String,
            country: String?,
        ): String? {
            val digits = text.filter { it in '0'..'9' }
            return when {
                text.isBlank() || !MessageAddress(text).isNumber -> null
                text.trim().startsWith("+") || digits.length > SHORT_CODE.last -> parse(text, country)
                else -> digits.takeIf { it.length in SHORT_CODE }
            }
        }

        private fun parse(
            text: String,
            country: String?,
        ): String? =
            try {
                val numbers = PhoneNumberUtil.getInstance()
                val number = numbers.parse(text, country)
                // Some valid numbers are too new for the library, so it is enough that the length is correct.
                if (numbers.isPossibleNumber(number)) numbers.format(number, E164) else null
            } catch (_: NumberParseException) {
                null
            }

        private companion object {
            /** The numbers without the code of the country are longer. */
            val SHORT_CODE = 3..6
        }
    }
