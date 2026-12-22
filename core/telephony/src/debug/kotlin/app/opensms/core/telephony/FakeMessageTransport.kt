package app.opensms.core.telephony

import app.opensms.core.model.OutgoingMessage
import javax.inject.Inject
import javax.inject.Singleton

/** Records messages instead of sending them. */
@Singleton
class FakeMessageTransport
    @Inject
    constructor() : MessageTransport {
        private val recorded = mutableListOf<OutgoingMessage>()

        val messages: List<OutgoingMessage>
            get() = synchronized(recorded) { recorded.toList() }

        override suspend fun send(message: OutgoingMessage): SendResult {
            synchronized(recorded) { recorded += message }
            return SendResult.Sent
        }
    }
