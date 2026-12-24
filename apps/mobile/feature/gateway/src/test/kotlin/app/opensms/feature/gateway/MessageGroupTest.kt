package app.opensms.feature.gateway

import app.opensms.core.model.MessageStats
import app.opensms.core.model.MessageStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageGroupTest {
    @Test
    fun `each status is in only one group`() {
        assertEquals(MessageStatus.entries.sorted(), MessageGroup.entries.flatMap { it.statuses }.sorted())
    }

    @Test
    fun `a group counts all its statuses`() {
        val stats =
            MessageStats(
                mapOf(
                    MessageStatus.QUEUED to 1,
                    MessageStatus.SUBMITTED to 2,
                    MessageStatus.SENT to 3,
                    MessageStatus.DELIVERED to 4,
                    MessageStatus.UNKNOWN to 5,
                    MessageStatus.REJECTED to 6,
                    MessageStatus.CANCELED to 7,
                ),
            )

        assertEquals(listOf(3, 7, 11, 7), MessageGroup.entries.map { stats.count(it) })
    }
}
