package app.opensms.core.model

/** Status of all the messages of one request. See docs/adr/0020-operations-and-bulk-sending.md. */
enum class OperationStatus {
    /** All its messages wait for their date. */
    SCHEDULED,

    /** No message has been sent yet. */
    QUEUED,

    /** Some messages do not have a result yet. */
    PROCESSING,

    /** All the messages were sent. Some of them may never have a delivery report. */
    COMPLETED,

    /** It finished, but not all the messages were sent. */
    PARTIALLY_COMPLETED,

    /** No message was sent. */
    FAILED,

    /** It was canceled before sending any message. */
    CANCELED,
}

/** How many messages have each status. Each message is only in one. */
class MessageStats(
    private val counts: Map<MessageStatus, Int>,
) {
    val total: Int get() = counts.values.sum()

    /** The messages without a result. */
    val pending: Int get() = count { it.waiting || it.inProgress }

    operator fun get(status: MessageStatus): Int = counts[status] ?: 0

    /** The status of an operation with these messages. */
    fun toStatus(): OperationStatus {
        val rejected = get(MessageStatus.REJECTED)
        val sent = get(MessageStatus.SENT) + get(MessageStatus.DELIVERED)
        val failed = count { it.retryable }
        return when {
            pending > 0 -> pendingStatus(rejected)
            sent == total -> OperationStatus.COMPLETED
            failed + rejected == total -> OperationStatus.FAILED
            get(MessageStatus.CANCELED) + rejected == total -> OperationStatus.CANCELED
            else -> OperationStatus.PARTIALLY_COMPLETED
        }
    }

    private fun pendingStatus(rejected: Int): OperationStatus =
        when (total - rejected) {
            get(MessageStatus.SCHEDULED) -> OperationStatus.SCHEDULED
            count { it.waiting } -> OperationStatus.QUEUED
            else -> OperationStatus.PROCESSING
        }

    private fun count(condition: (MessageStatus) -> Boolean): Int = counts.filterKeys(condition).values.sum()
}
