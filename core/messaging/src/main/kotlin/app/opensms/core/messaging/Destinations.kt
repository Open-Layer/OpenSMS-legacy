package app.opensms.core.messaging

import app.opensms.core.model.MessageAddress
import app.opensms.core.telephony.EmergencyNumbers
import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType.PREMIUM_RATE
import com.google.i18n.phonenumbers.ShortNumberInfo
import javax.inject.Inject

internal enum class DestinationType {
    NORMAL,

    /** Of any country, because the phone may not know in which one it is. */
    EMERGENCY,

    /** A short code or a premium number. It can cost much more. */
    SPECIAL,
}

/** Knows the numbers that are not of a person. See docs/adr/0017-destination-types.md. */
internal class Destinations
    @Inject
    constructor(
        private val emergencyNumbers: EmergencyNumbers,
    ) {
        fun typeOf(address: MessageAddress): DestinationType =
            when {
                isEmergency(address.value) -> DestinationType.EMERGENCY
                !address.value.startsWith("+") || isPremium(address.value) -> DestinationType.SPECIAL
                else -> DestinationType.NORMAL
            }

        /** The complete numbers, with the code of the country, are never emergency numbers. */
        private fun isEmergency(number: String): Boolean {
            if (number.startsWith("+")) return false
            val countries = PhoneNumberUtil.getInstance().supportedRegions
            val short = ShortNumberInfo.getInstance()
            return number in emergencyNumbers || countries.any { short.isEmergencyNumber(number, it) }
        }

        private fun isPremium(number: String): Boolean =
            try {
                val numbers = PhoneNumberUtil.getInstance()
                numbers.getNumberType(numbers.parse(number, null)) == PREMIUM_RATE
            } catch (_: NumberParseException) {
                // Its country does not exist, so nobody knows its price.
                true
            }
    }
