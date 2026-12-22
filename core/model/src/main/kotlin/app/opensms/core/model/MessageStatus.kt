package app.opensms.core.model

/** Status of an outgoing message, as defined in docs/adr/0008-outbound-queue-and-delivery-status.md. */
enum class MessageStatus {
    /** Accepted and stored. */
    QUEUED,

    /** Handed to Android, without a result yet. */
    SENDING,

    /** Android confirmed the send. It only changes if a delivery report arrives. */
    SENT,

    /** A delivery report arrived. */
    DELIVERED,

    /** Definite failure. */
    FAILED,

    /** The app stopped before learning the result. It is never resent automatically. */
    UNKNOWN,
}
