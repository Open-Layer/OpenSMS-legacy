package app.opensms.core.model

/**
 * Why a message was not sent.
 *
 * @property temporary Android did not try to send the message, so another attempt cannot duplicate it.
 */
enum class FailureReason(
    val temporary: Boolean = false,
) {
    NO_SERVICE(temporary = true),

    /** For example, in airplane mode. */
    RADIO_OFF(temporary = true),

    /** The selected SIM is not in the phone or is not ready. */
    SIM_UNAVAILABLE(temporary = true),

    /** The SIM or the user does not allow sending to this number. */
    BLOCKED_DESTINATION,

    /** Android limits how many messages an app can send, and the user did not allow more. */
    LIMIT_EXCEEDED,

    /** Android does not accept the number or the text. */
    INVALID_MESSAGE,

    /** OpenSMS has no permission to send. */
    NOT_ALLOWED,

    /** Android or the network did not say why. Part of the message could have been sent. */
    UNSPECIFIED,
}
