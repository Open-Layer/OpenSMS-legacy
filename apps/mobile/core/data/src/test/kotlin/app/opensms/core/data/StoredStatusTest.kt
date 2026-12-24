package app.opensms.core.data

import android.provider.Telephony.Sms
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class StoredStatusTest {
    @Test
    fun `each status is read as it was written`() {
        val undelivered = MessageStatus.UNDELIVERED to FailureReason.NOT_DELIVERED
        assertEquals(undelivered, StoredStatus.of(undelivered.first, undelivered.second).toStatus())
        // The others are only in the queue.
        val queue = setOf(MessageStatus.SCHEDULED, MessageStatus.PROCESSING, MessageStatus.REJECTED)
        (MessageStatus.entries - queue - undelivered.first).forEach {
            assertEquals(it to null, StoredStatus.of(it, null).toStatus())
        }
        FailureReason.entries.forEach {
            assertEquals(MessageStatus.FAILED to it, StoredStatus.of(MessageStatus.FAILED, it).toStatus())
            assertEquals(MessageStatus.QUEUED to it, StoredStatus.of(MessageStatus.QUEUED, it).toStatus())
        }
    }

    @Test
    fun `messages of other apps have a status without a reason`() {
        assertEquals(
            MessageStatus.SENT to null,
            StoredStatus(Sms.MESSAGE_TYPE_SENT, Sms.STATUS_NONE, errorCode = 0).toStatus(),
        )
        assertEquals(
            MessageStatus.FAILED to null,
            StoredStatus(Sms.MESSAGE_TYPE_FAILED, Sms.STATUS_NONE, errorCode = 38).toStatus(),
        )
    }
}
