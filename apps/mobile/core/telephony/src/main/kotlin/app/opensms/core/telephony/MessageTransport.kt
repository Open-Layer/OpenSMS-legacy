package app.opensms.core.telephony

import app.opensms.core.model.FailureReason
import app.opensms.core.model.OutgoingMessage

/**
 * The only way to send a message. No other module may call the SMS and MMS APIs of Android.
 *
 * See docs/adr/0004-application-architecture.md.
 */
interface MessageTransport {
    /** Whether the messages reach the network. The interface must tell the user when they do not. */
    val sendsRealMessages: Boolean

    /**
     * Hands the message to Android. The result of each part arrives later at [SendReportHandler].
     *
     * @param attempt number that tells the reports of one attempt from those of the previous ones.
     */
    suspend fun send(
        message: OutgoingMessage,
        attempt: Int,
    ): Handover
}

sealed interface Handover {
    data object Accepted : Handover

    /** Nothing was sent, and there will be no reports. */
    data class Rejected(
        val reason: FailureReason,
    ) : Handover
}

/**
 * What happened to one part of a message.
 *
 * @property part position of the part, starting at 0.
 */
data class SendReport(
    val messageId: String,
    val attempt: Int,
    val part: Int,
    val parts: Int,
    val outcome: Outcome,
) {
    sealed interface Outcome {
        data object Sent : Outcome

        data object Delivered : Outcome

        /** It was sent, but the network cannot deliver it and will not try again. */
        data object Undelivered : Outcome

        data class Failed(
            val reason: FailureReason,
        ) : Outcome
    }
}

/** Receives the reports, even if the app was closed after sending the message. */
fun interface SendReportHandler {
    suspend fun onReport(report: SendReport)
}
