package app.opensms.core.telephony

import app.opensms.core.model.OutgoingMessage

/**
 * The only way to send a message. No other module may call the SMS and MMS APIs of Android.
 *
 * See docs/adr/0004-application-architecture.md.
 */
interface MessageTransport {
    suspend fun send(message: OutgoingMessage): SendResult
}

sealed interface SendResult {
    data object Sent : SendResult

    data class Failed(
        val reason: FailureReason,
    ) : SendResult
}

enum class FailureReason {
    /** This build cannot send messages. */
    TRANSPORT_UNAVAILABLE,
}
