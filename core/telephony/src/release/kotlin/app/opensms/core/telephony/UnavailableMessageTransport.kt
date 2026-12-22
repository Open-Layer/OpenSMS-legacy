package app.opensms.core.telephony

import app.opensms.core.model.OutgoingMessage
import javax.inject.Inject

/** Rejects every message, so that nobody believes that it was sent. */
class UnavailableMessageTransport
    @Inject
    constructor() : MessageTransport {
        override suspend fun send(message: OutgoingMessage): SendResult =
            SendResult.Failed(FailureReason.TRANSPORT_UNAVAILABLE)
    }
