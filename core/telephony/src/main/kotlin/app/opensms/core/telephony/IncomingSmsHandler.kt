package app.opensms.core.telephony

import app.opensms.core.model.IncomingSms

/**
 * Receives every incoming SMS.
 *
 * OpenSMS is the only app that receives it, so the message is lost if the handler does not store it.
 */
fun interface IncomingSmsHandler {
    suspend fun onSms(sms: IncomingSms)
}
