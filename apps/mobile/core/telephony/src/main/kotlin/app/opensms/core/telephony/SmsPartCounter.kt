package app.opensms.core.telephony

import android.telephony.SmsMessage

/** @return how many SMS the text uses. The carrier charges each one. */
fun countSmsParts(text: String): Int = if (text.isEmpty()) 0 else SmsMessage.calculateLength(text, false)[0]
