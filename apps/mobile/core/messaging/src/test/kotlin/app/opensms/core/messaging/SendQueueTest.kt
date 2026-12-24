package app.opensms.core.messaging

import android.app.AlarmManager
import android.app.Application
import android.content.ContentValues
import android.provider.Telephony.Sms
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.FakeMessageStore
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.SimCard
import app.opensms.core.telephony.Handover
import app.opensms.core.telephony.SendReport
import app.opensms.core.telephony.SendReport.Outcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class SendQueueTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val provider = FakeMessageStore.register()
    private var now = 1_000_000L
    private val clock =
        object : Clock() {
            override fun instant() = Instant.ofEpochMilli(now)

            override fun getZone() = ZoneOffset.UTC

            override fun withZone(zone: ZoneId?) = this
        }
    private val messaging = FakeMessaging(application, clock = clock)
    private val messages = messaging.repositories.outgoing
    private val transport = messaging.transport
    private val queue = messaging.queue

    @Test
    fun `a message goes from submitted to sent and delivered`() =
        runTest {
            val id = enqueue()

            assertEquals("hello", transport.sent.single().text)
            assertEquals(0, transport.sent.single().simSlot)
            assertStatus(id, MessageStatus.SUBMITTED, type = Sms.MESSAGE_TYPE_OUTBOX)

            report(id, Outcome.Sent)
            assertStatus(id, MessageStatus.SENT, type = Sms.MESSAGE_TYPE_SENT)
            assertNull(nextAlarm())

            report(id, Outcome.Delivered)
            assertStatus(id, MessageStatus.DELIVERED, type = Sms.MESSAGE_TYPE_SENT)
            assertEquals(Sms.STATUS_COMPLETE, row(id).getAsInteger(Sms.STATUS))
        }

    @Test
    fun `a long message is sent and delivered only when all its parts are`() =
        runTest {
            val id = enqueue()

            report(id, Outcome.Sent, part = 0, parts = 2)
            assertStatus(id, MessageStatus.SUBMITTED)
            report(id, Outcome.Sent, part = 1, parts = 2)
            assertStatus(id, MessageStatus.SENT)
            report(id, Outcome.Delivered, part = 1, parts = 2)
            assertStatus(id, MessageStatus.SENT)
            report(id, Outcome.Delivered, part = 0, parts = 2)
            assertStatus(id, MessageStatus.DELIVERED)
        }

    @Test
    fun `a report can say that the message will not arrive`() =
        runTest {
            val id = enqueue()

            report(id, Outcome.Sent)
            report(id, Outcome.Undelivered)

            assertStatus(id, MessageStatus.UNDELIVERED, FailureReason.NOT_DELIVERED, Sms.MESSAGE_TYPE_SENT)
            assertEquals(Sms.STATUS_FAILED, row(id).getAsInteger(Sms.STATUS))
        }

    @Test
    fun `each attempt is recorded`() =
        runTest {
            val id = enqueue()
            report(id, Outcome.Failed(FailureReason.NO_SERVICE), attempt = 1)
            now = nextAlarm()!!
            queue.process()
            report(id, Outcome.Sent, attempt = 2)

            val attempts = messaging.repositories.operations.attempts(id)

            assertEquals(listOf(1, 2), attempts.map { it.number })
            assertEquals(listOf(MessageStatus.FAILED, MessageStatus.SENT), attempts.map { it.status })
            assertEquals(listOf(FailureReason.NO_SERVICE, null), attempts.map { it.failure })
            assertEquals(listOf(0, 0), attempts.map { it.simSlot })
        }

    @Test
    fun `the user decides how many attempts there are`() =
        runTest {
            messaging.settings.setAttempts(1)
            val id = enqueue()

            report(id, Outcome.Failed(FailureReason.NO_SERVICE))

            assertStatus(id, MessageStatus.FAILED, FailureReason.NO_SERVICE)
        }

    @Test
    fun `a message without service is retried five times within an hour`() =
        runTest {
            val id = enqueue()
            val start = now
            val times = mutableListOf(0L)

            repeat(4) { attempt ->
                report(id, Outcome.Failed(FailureReason.NO_SERVICE), attempt = attempt + 1)
                assertStatus(id, MessageStatus.QUEUED, FailureReason.NO_SERVICE, Sms.MESSAGE_TYPE_QUEUED)
                now = nextAlarm()!!
                times += (now - start) / SendQueue.MINUTE
                queue.process()
            }
            report(id, Outcome.Failed(FailureReason.NO_SERVICE), attempt = 5)

            assertEquals(listOf(0L, 1L, 6L, 21L, 51L), times)
            assertEquals(5, transport.sent.size)
            assertStatus(id, MessageStatus.FAILED, FailureReason.NO_SERVICE, Sms.MESSAGE_TYPE_FAILED)
            assertNull(nextAlarm())
        }

    @Test
    fun `a message is not retried an hour after it was accepted`() =
        runTest {
            val id = enqueue()
            now += 60 * SendQueue.MINUTE

            report(id, Outcome.Failed(FailureReason.NO_SERVICE))

            assertStatus(id, MessageStatus.FAILED, FailureReason.NO_SERVICE)
        }

    @Test
    fun `a message is not sent before its time`() =
        runTest {
            val id = enqueue()
            report(id, Outcome.Failed(FailureReason.NO_SERVICE))

            queue.process()

            assertEquals(1, transport.sent.size)
        }

    @Test
    fun `a failure without a clear cause is not retried`() =
        runTest {
            val id = enqueue()

            report(id, Outcome.Failed(FailureReason.UNSPECIFIED))

            assertStatus(id, MessageStatus.FAILED, FailureReason.UNSPECIFIED)
        }

    @Test
    fun `a long message is not retried if some part was sent`() =
        runTest {
            val id = enqueue()

            report(id, Outcome.Sent, part = 0, parts = 2)
            report(id, Outcome.Failed(FailureReason.NO_SERVICE), part = 1, parts = 2)

            assertStatus(id, MessageStatus.FAILED, FailureReason.PARTIALLY_SENT)
        }

    @Test
    fun `a message that Android rejects is retried only if the reason is temporary`() =
        runTest {
            transport.handover = Handover.Rejected(FailureReason.SIM_UNAVAILABLE)
            assertStatus(enqueue(), MessageStatus.QUEUED, FailureReason.SIM_UNAVAILABLE)

            transport.handover = Handover.Rejected(FailureReason.INVALID_MESSAGE)
            assertStatus(enqueue(), MessageStatus.FAILED, FailureReason.INVALID_MESSAGE)
        }

    @Test
    fun `without a result the status is unknown and the message is never resent`() =
        runTest {
            val id = enqueue()
            now += SendQueue.REPORT_TIMEOUT

            val restarted = messaging.newQueue()
            restarted.process()
            assertStatus(id, MessageStatus.UNKNOWN, type = Sms.MESSAGE_TYPE_FAILED)
            now += 60 * SendQueue.MINUTE
            restarted.process()

            assertEquals(1, transport.sent.size)
            assertNull(nextAlarm())
        }

    @Test
    fun `a late result replaces the unknown status without a retry`() =
        runTest {
            val sent = enqueue()
            val failed = enqueue()
            now += SendQueue.REPORT_TIMEOUT
            queue.process()

            report(sent, Outcome.Sent)
            report(failed, Outcome.Failed(FailureReason.NO_SERVICE))

            assertStatus(sent, MessageStatus.SENT)
            assertStatus(failed, MessageStatus.FAILED, FailureReason.NO_SERVICE)
        }

    @Test
    fun `an unexpected error while sending does not cause a second message`() =
        runTest {
            transport.error = IllegalStateException()
            val id = enqueue()

            messaging.newQueue().process()

            assertEquals(1, transport.sent.size)
            assertStatus(id, MessageStatus.PROCESSING, type = Sms.MESSAGE_TYPE_OUTBOX)
        }

    @Test
    fun `the report of a previous attempt is ignored`() =
        runTest {
            val id = enqueue()
            report(id, Outcome.Failed(FailureReason.NO_SERVICE), attempt = 1)
            now = nextAlarm()!!
            queue.process()

            report(id, Outcome.Sent, attempt = 1)

            assertStatus(id, MessageStatus.SUBMITTED)
        }

    @Test
    fun `a queued message survives a restart`() =
        runTest {
            val id = enqueue()
            report(id, Outcome.Failed(FailureReason.NO_SERVICE))
            now += SendQueue.MINUTE

            messaging.newQueue().process()

            assertEquals(2, transport.sent.size)
            assertStatus(id, MessageStatus.SUBMITTED)
        }

    @Test
    fun `queued messages fail when the role is lost and are not sent later`() =
        runTest {
            val id = enqueue()
            report(id, Outcome.Failed(FailureReason.NO_SERVICE))

            loseRole()
            queue.process()
            assertEquals(FailureReason.ROLE_LOST, messages.find(id)?.failure)
            assertNull(nextAlarm())

            becomeDefaultAppAgain()
            now += SendQueue.MINUTE
            queue.process()
            assertEquals(1, transport.sent.size)
            assertStatus(id, MessageStatus.FAILED, FailureReason.ROLE_LOST, Sms.MESSAGE_TYPE_FAILED)
        }

    @Test
    fun `a message being sent when the role is lost does not keep waking the phone up`() =
        runTest {
            val id = enqueue()
            loseRole()
            now += SendQueue.REPORT_TIMEOUT

            queue.process()

            assertEquals(MessageStatus.UNKNOWN, messages.find(id)?.status)
            assertNull(nextAlarm())
        }

    @Test
    fun `without the role nothing is accepted`() =
        runTest {
            loseRole()

            assertNull(queue.enqueue(RECIPIENT, "hello", SIM))
            assertEquals(0, transport.sent.size)
        }

    @Test
    fun `a message that the user deletes is not sent`() =
        runTest {
            val id = enqueue()
            report(id, Outcome.Failed(FailureReason.NO_SERVICE))
            application.contentResolver.delete(Sms.CONTENT_URI, null, null)
            now += SendQueue.MINUTE

            queue.process()

            assertEquals(1, transport.sent.size)
            assertNull(messages.find(id))
        }

    @Test
    fun `an error of the message store does not lose the message`() =
        runTest {
            val id = enqueue()
            report(id, Outcome.Failed(FailureReason.NO_SERVICE))
            now += SendQueue.MINUTE
            provider.failQueries = true
            queue.process()
            assertNotNull(nextAlarm())

            provider.failQueries = false
            now = nextAlarm()!!
            queue.process()

            assertEquals(2, transport.sent.size)
        }

    @Test
    fun `messages that another app left unfinished are closed and not sent`() =
        runTest {
            val queued = insertForeign(Sms.MESSAGE_TYPE_QUEUED)
            val sending = insertForeign(Sms.MESSAGE_TYPE_OUTBOX)

            queue.process()

            assertEquals(0, transport.sent.size)
            assertEquals(Sms.MESSAGE_TYPE_FAILED, rowOf(queued).getAsInteger(Sms.TYPE))
            assertEquals(Sms.MESSAGE_TYPE_FAILED, rowOf(sending).getAsInteger(Sms.TYPE))
        }

    private suspend fun enqueue(): String = queue.enqueue(RECIPIENT, "hello", SIM)!!

    private suspend fun report(
        id: String,
        outcome: Outcome,
        attempt: Int = 1,
        part: Int = 0,
        parts: Int = 1,
    ) = queue.onReport(SendReport(id, attempt, part, parts, outcome))

    private fun loseRole() {
        messaging.loseRole()
        provider.readOnly = true
    }

    private fun becomeDefaultAppAgain() {
        messaging.holdRole()
        provider.readOnly = false
    }

    private suspend fun assertStatus(
        id: String,
        status: MessageStatus,
        failure: FailureReason? = null,
        type: Int? = null,
    ) {
        val record = messages.find(id)!!
        assertEquals(status to failure, record.status to record.failure)
        if (type != null) assertEquals(type, row(id).getAsInteger(Sms.TYPE))
    }

    private suspend fun row(id: String) = rowOf(messages.find(id)!!.smsId!!)

    private fun rowOf(smsId: Long): ContentValues =
        application.contentResolver.query(Sms.CONTENT_URI, null, "_id = $smsId", null, null)!!.use {
            it.moveToFirst()
            ContentValues().apply { android.database.DatabaseUtils.cursorRowToContentValues(it, this) }
        }

    private fun insertForeign(type: Int): Long {
        val values =
            ContentValues().apply {
                put(Sms.ADDRESS, RECIPIENT.value)
                put(Sms.BODY, "hello")
                put(Sms.TYPE, type)
            }
        return android.content.ContentUris.parseId(application.contentResolver.insert(Sms.CONTENT_URI, values)!!)
    }

    private fun nextAlarm(): Long? =
        shadowOf(application.getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm()?.triggerAtMs

    private companion object {
        val RECIPIENT = MessageAddress("+15555550100")
        val SIM = SimCard(slot = 0, subscriptionId = 1, name = "SIM")
    }
}
