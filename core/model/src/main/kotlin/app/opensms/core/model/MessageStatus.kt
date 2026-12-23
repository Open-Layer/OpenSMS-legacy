package app.opensms.core.model

/** Status of an outgoing message, as defined in docs/adr/0020-operations-and-bulk-sending.md. */
enum class MessageStatus {
    /** It waits for its date. */
    SCHEDULED,

    /** Accepted and stored. It waits for its turn, or for another attempt. */
    QUEUED,

    /** It is being handed to Android. */
    PROCESSING,

    /** Android has it, without a result yet. */
    SUBMITTED,

    /** Android confirmed the send. It only changes if a delivery report arrives. */
    SENT,

    /** A delivery report says that it arrived. */
    DELIVERED,

    /** A delivery report says that it will not arrive. */
    UNDELIVERED,

    /** Definite failure. */
    FAILED,

    /** The app stopped before learning the result. It is never resent automatically. */
    UNKNOWN,

    /** It was never in the queue, because its number is not valid or not allowed. */
    REJECTED,

    /** Someone canceled it before it was sent. */
    CANCELED,
    ;

    /** Whether nothing has been sent, so it can still be canceled. */
    val waiting: Boolean get() = this == SCHEDULED || this == QUEUED

    /** Whether Android could have it, without a result yet. */
    val inProgress: Boolean get() = this == PROCESSING || this == SUBMITTED

    /** Whether it did not arrive, so another attempt does not duplicate it. */
    val retryable: Boolean get() = this == FAILED || this == UNDELIVERED
}
