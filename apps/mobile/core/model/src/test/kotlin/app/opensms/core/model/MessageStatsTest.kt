package app.opensms.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageStatsTest {
    @Test
    fun `the status of an operation depends on all its messages`() {
        mapOf(
            stats(MessageStatus.SCHEDULED to 3, MessageStatus.REJECTED to 1) to OperationStatus.SCHEDULED,
            stats(MessageStatus.QUEUED to 3, MessageStatus.REJECTED to 1) to OperationStatus.QUEUED,
            stats(MessageStatus.QUEUED to 2, MessageStatus.SENT to 1) to OperationStatus.PROCESSING,
            stats(MessageStatus.QUEUED to 2, MessageStatus.CANCELED to 1) to OperationStatus.PROCESSING,
            stats(MessageStatus.SUBMITTED to 1) to OperationStatus.PROCESSING,
            stats(MessageStatus.SENT to 1, MessageStatus.DELIVERED to 2) to OperationStatus.COMPLETED,
            stats(MessageStatus.DELIVERED to 2, MessageStatus.REJECTED to 1) to OperationStatus.PARTIALLY_COMPLETED,
            stats(MessageStatus.SENT to 2, MessageStatus.UNKNOWN to 1) to OperationStatus.PARTIALLY_COMPLETED,
            stats(MessageStatus.SENT to 2, MessageStatus.CANCELED to 1) to OperationStatus.PARTIALLY_COMPLETED,
            stats(MessageStatus.FAILED to 2, MessageStatus.CANCELED to 1) to OperationStatus.PARTIALLY_COMPLETED,
            stats(MessageStatus.UNKNOWN to 1) to OperationStatus.PARTIALLY_COMPLETED,
            stats(
                MessageStatus.FAILED to 1,
                MessageStatus.UNDELIVERED to 1,
                MessageStatus.REJECTED to 1,
            ) to OperationStatus.FAILED,
            stats(MessageStatus.CANCELED to 2, MessageStatus.REJECTED to 1) to OperationStatus.CANCELED,
        ).forEach { (stats, expected) ->
            val counts = MessageStatus.entries.associateWith(stats::get).filterValues { it > 0 }
            assertEquals("$counts", expected, stats.toStatus())
            assertEquals(stats.total, MessageStatus.entries.sumOf(stats::get))
        }
    }

    private fun stats(vararg counts: Pair<MessageStatus, Int>) = MessageStats(mapOf(*counts))
}
