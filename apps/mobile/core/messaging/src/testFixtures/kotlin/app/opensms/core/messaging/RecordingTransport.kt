package app.opensms.core.messaging

import app.opensms.core.model.OutgoingMessage
import app.opensms.core.telephony.Handover
import app.opensms.core.telephony.MessageTransport

/** Never sends anything. The test decides the result. */
class RecordingTransport : MessageTransport {
    val sent = mutableListOf<OutgoingMessage>()
    var handover: Handover = Handover.Accepted
    var error: RuntimeException? = null

    override val sendsRealMessages = false

    override suspend fun send(
        message: OutgoingMessage,
        attempt: Int,
    ): Handover {
        sent += message
        error?.let { throw it }
        return handover
    }
}
