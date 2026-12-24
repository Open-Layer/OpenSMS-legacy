package app.opensms.core.model

/**
 * Something that a webhook can notify. See docs/adr/0023-webhooks-of-the-messages.md.
 *
 * @property code it never changes, because the systems of the user depend on it.
 */
enum class WebhookEvent(
    val code: String,
) {
    SUBMITTED("message.submitted"),
    SENT("message.sent"),
    DELIVERED("message.delivered"),
    UNDELIVERED("message.undelivered"),

    /** Also when nobody knows the result, because the message has to be checked. */
    FAILED("message.failed"),

    REJECTED("message.rejected"),
    CANCELED("message.canceled"),

    /** All the messages of a request have a result. */
    COMPLETED("operation.completed"),
    ;

    companion object {
        /** @return `null` if the message still waits, so there is nothing to notify. */
        fun of(status: MessageStatus): WebhookEvent? =
            when (status) {
                MessageStatus.SCHEDULED, MessageStatus.QUEUED, MessageStatus.PROCESSING -> null
                MessageStatus.SUBMITTED -> SUBMITTED
                MessageStatus.SENT -> SENT
                MessageStatus.DELIVERED -> DELIVERED
                MessageStatus.UNDELIVERED -> UNDELIVERED
                MessageStatus.FAILED, MessageStatus.UNKNOWN -> FAILED
                MessageStatus.REJECTED -> REJECTED
                MessageStatus.CANCELED -> CANCELED
            }
    }
}
