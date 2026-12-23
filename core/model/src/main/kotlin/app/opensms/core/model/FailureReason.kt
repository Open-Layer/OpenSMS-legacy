package app.opensms.core.model

/**
 * Why a message was not sent.
 *
 * @property code value that identifies the reason in the message store. It must never change.
 * @property temporary Android did not try to send the message, so another attempt cannot duplicate it.
 */
enum class FailureReason(
    val code: Int,
    val temporary: Boolean = false,
) {
    /** Android or the network did not say why. Part of the message could have been sent. */
    UNSPECIFIED(code = 0),

    NO_SERVICE(code = 1, temporary = true),

    /** For example, in airplane mode. */
    RADIO_OFF(code = 2, temporary = true),

    /** The selected SIM is not in the phone or is not ready. */
    SIM_UNAVAILABLE(code = 3, temporary = true),

    /** The SIM or the user does not allow sending to this number. */
    BLOCKED_DESTINATION(code = 4),

    /** Android limits how many messages an app can send, and the user did not allow more. */
    LIMIT_EXCEEDED(code = 5),

    /** Android does not accept the number or the text. */
    INVALID_MESSAGE(code = 6),

    /** OpenSMS has no permission to send. */
    NOT_ALLOWED(code = 7),

    /** Only some parts of a long message were sent. Another attempt would duplicate them. */
    PARTIALLY_SENT(code = 8),

    /** OpenSMS stopped being the default messaging app before sending it. */
    ROLE_LOST(code = 9),

    /** The network said that it cannot deliver it. */
    NOT_DELIVERED(code = 10),

    /** It is not a phone number, or it is not clear of which country. */
    INVALID_NUMBER(code = 11),

    /** The API never sends to emergency numbers. */
    EMERGENCY_NUMBER(code = 12),

    /** A short code or a premium number, which the user did not allow. */
    SPECIAL_NUMBER(code = 13),
}
