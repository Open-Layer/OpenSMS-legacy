package app.opensms.core.data

import android.telephony.PhoneNumberUtils
import app.opensms.core.model.MessageAddress

/** Whether both are the same phone, although one of them has no country code or is written in another way. */
fun MessageAddress.isSameNumber(other: MessageAddress): Boolean {
    // The alternative to this function requires Android 12.
    @Suppress("DEPRECATION")
    return isNumber && other.isNumber && PhoneNumberUtils.compare(value, other.value)
}
