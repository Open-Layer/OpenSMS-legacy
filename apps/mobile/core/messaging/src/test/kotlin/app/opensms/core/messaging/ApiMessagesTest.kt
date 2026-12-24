package app.opensms.core.messaging

import android.app.AlarmManager
import android.app.Application
import android.provider.Telephony.Sms
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.FakeMessageStore
import app.opensms.core.data.MessageFilter
import app.opensms.core.data.Operation
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageId
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.OperationStatus
import app.opensms.core.telephony.SendReport
import app.opensms.core.telephony.SendReport.Outcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class ApiMessagesTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private var now = Instant.parse("2026-01-01T00:00:00Z")
    private val clock =
        object : Clock() {
            override fun instant() = now

            override fun getZone(): ZoneId = ZoneOffset.UTC

            override fun withZone(zone: ZoneId) = this
        }
    private val messaging = FakeMessaging(application, clock = clock)
    private val api = messaging.api
    private val operations = messaging.repositories.operations

    @Before
    fun prepare() {
        FakeMessageStore.register()
        messaging.queue.apiOpen = true
    }

    @Test
    fun `each request is an operation, although it has one message`() =
        runTest {
            val operation = accept(request())

            assertEquals(OperationStatus.QUEUED, operation.stats.toStatus())
            pass(0)

            val message = messages(operation).single()
            assertEquals(MessageStatus.SUBMITTED, message.record.status)
            assertEquals("+15555550101" to "hello", message.record.number to message.text)
            assertEquals(message.record.id, messaging.sent.single().id)
            assertEquals(OperationStatus.PROCESSING, status(operation))
            report(message.record.id, Outcome.Sent)
            assertEquals(OperationStatus.COMPLETED, status(operation))
        }

    @Test
    fun `the messages of a request with many people wait for their turn`() =
        runTest {
            val operation = accept(request(to = people(4)))

            pass(5_000)
            assertEquals(1, messaging.sent.size)
            // It does not wait for the others.
            accept(request(to = listOf("+15555550199"), text = "urgent"))
            pass(0)
            assertEquals(2, messaging.sent.size)
            pass(5_000)
            assertEquals(3, messaging.sent.size)
            pass(20_000)

            val texts = messaging.sent.map { it.recipient.value to it.text }
            val bulk = people(4).map { it to "hello" }
            assertEquals(listOf(bulk.first(), "+15555550199" to "urgent") + bulk.drop(1), texts)
            assertEquals(4, messages(operation).count { it.record.status == MessageStatus.SUBMITTED })
        }

    @Test
    fun `the user decides how long they wait, and a long text waits more`() =
        runTest {
            messaging.settings.setInterval(2)
            accept(request(to = people(3), text = "a".repeat(200)))

            pass(3_999)
            assertEquals(1, messaging.sent.size)
            pass(1)
            assertEquals(2, messaging.sent.size)
        }

    @Test
    fun `the numbers that are not valid do not stop the others`() =
        runTest {
            shadowOf(application.getSystemService(TelephonyManager::class.java)).setSimCountryIso("hn")
            val numbers =
                listOf("+1 (555) 555-0101", "+15555550101", "9999-0001", "+123", "hello", "911", "24273", "")

            val operation = accept(request(to = numbers))

            // One of them was repeated.
            val found = messages(operation).associate { it.record.number to it.record.failure }
            assertEquals(
                mapOf(
                    "+15555550101" to null,
                    "+50499990001" to null,
                    "+123" to FailureReason.INVALID_NUMBER,
                    "hello" to FailureReason.INVALID_NUMBER,
                    "911" to FailureReason.EMERGENCY_NUMBER,
                    "24273" to FailureReason.SPECIAL_NUMBER,
                    "" to FailureReason.INVALID_NUMBER,
                ),
                found,
            )
            assertEquals(2 to 5, operation.stats.run { get(MessageStatus.QUEUED) to get(MessageStatus.REJECTED) })
            pass(60_000)
            assertEquals(2, messaging.sent.size)
            assertEquals(OperationStatus.PROCESSING, status(operation))
            messages(operation).forEach { report(it.record.id, Outcome.Sent) }
            assertEquals(OperationStatus.PARTIALLY_COMPLETED, status(operation))
        }

    @Test
    fun `without a valid number, nothing is accepted`() =
        runTest {
            messaging.destinations.allowSpecialNumbers(false)

            mapOf(
                listOf("5550101") to SendResult.Rejected.INVALID_NUMBER,
                listOf("911") to SendResult.Rejected.EMERGENCY_NUMBER,
                listOf("24273") to SendResult.Rejected.SPECIAL_NUMBER,
                listOf("+19002345678") to SendResult.Rejected.SPECIAL_NUMBER,
                listOf("911", "24273") to SendResult.Rejected.NO_VALID_NUMBER,
            ).forEach { (to, expected) -> assertEquals("$to", expected, api.send(request(to = to))) }

            messaging.destinations.allowSpecialNumbers(true)
            listOf("24273", "+19002345678").forEach { accept(request(to = listOf(it))) }
            listOf("911", "112", "999", "000").forEach {
                assertEquals(it, SendResult.Rejected.EMERGENCY_NUMBER, api.send(request(to = listOf(it))))
            }
        }

    @Test
    fun `the same key does not send again, even after a restart`() =
        runTest {
            val first = accept(request(to = people(2), key = "a"))

            val second = messaging.newApi().send(request(to = people(2), key = "a", client = "192.168.1.9"))

            assertTrue((second as SendResult.Accepted).repeated)
            assertEquals(first.record.id, second.operation.record.id)
            pass(60_000)
            assertEquals(2, messaging.sent.size)
        }

    @Test
    fun `simultaneous requests with the same key are only one`() =
        runTest {
            val results = List(5) { async { api.send(request(key = "a")) as SendResult.Accepted } }.awaitAll()
            pass(0)

            assertEquals(4, results.count { it.repeated })
            assertEquals(1, messaging.sent.size)
        }

    @Test
    fun `the same key with another content is an error`() =
        runTest {
            accept(request(key = "a"))

            listOf(
                request(key = "a", text = "bye"),
                request(key = "a", to = people(2)),
                request(key = "a", reference = "order"),
            ).forEach { assertEquals(SendResult.Rejected.KEY_REUSED, api.send(it)) }
        }

    @Test
    fun `the keys are valid for 24 hours`() =
        runTest {
            accept(request(key = "a"))

            pass(Duration.ofHours(24).toMillis() - 1)
            assertTrue((api.send(request(key = "a")) as SendResult.Accepted).repeated)
            pass(1)
            assertFalse((api.send(request(key = "a")) as SendResult.Accepted).repeated)
        }

    @Test
    fun `the messages wait while the API is off, and continue in the same place`() =
        runTest {
            val operation = accept(request(to = people(3)))
            pass(0)
            messaging.queue.apiOpen = false

            pass(60_000)
            messaging.queue.process()
            assertEquals(1, messaging.sent.size)
            // The messages of the user do not depend on the API.
            messaging.queue.enqueue(MessageAddress("+15555550199"), "hello", sim = null)
            assertEquals(2, messaging.sent.size)

            pass(60_000, messaging.newQueue().apply { apiOpen = true })
            assertEquals(4, messaging.sent.size)
            assertEquals(4, messaging.sent.distinctBy { it.recipient }.size)
            assertEquals(3, messages(operation).size)
        }

    @Test
    fun `while the API is on, the queue does not need anything else to continue`() =
        runBlocking {
            messaging.settings.setInterval(1)
            val service = launch(Dispatchers.Default) { api.serve() }
            // The clock of this test does not move, so only the first one can be sent.
            accept(request(to = people(2)))
            withTimeout(10_000) { while (messaging.sent.isEmpty()) delay(10) }
            service.cancelAndJoin()
        }

    @Test
    fun `canceling an operation only stops what was not sent`() =
        runTest {
            val operation = accept(request(to = people(3)))
            pass(0)

            assertEquals(ChangeResult.DONE, api.cancelOperation(operation.record.id))
            // Again, it changes nothing.
            assertEquals(ChangeResult.DONE, api.cancelOperation(operation.record.id))
            pass(60_000)

            assertEquals(1, messaging.sent.size)
            report(messaging.sent.single().id, Outcome.Sent)
            assertEquals(OperationStatus.PARTIALLY_COMPLETED, status(operation))
            assertEquals(2, checkNotNull(operations.find(operation.record.id)).stats[MessageStatus.CANCELED])
            assertEquals(ChangeResult.NOT_FOUND, api.cancelOperation("other"))
        }

    @Test
    fun `the scheduled messages wait for their date`() =
        runTest {
            val date = now + Duration.ofDays(2)
            val operation = accept(request(to = people(2) + "hello", scheduledAt = date))

            assertEquals(OperationStatus.SCHEDULED, status(operation))
            assertEquals(1, messages(operation).count { it.record.status == MessageStatus.REJECTED })
            pass(0)
            assertEquals(date.toEpochMilli(), nextAlarm())
            pass(Duration.ofDays(2).toMillis() - 1)
            assertEquals(0, messaging.sent.size)
            // The other messages do not wait for them.
            accept(request(text = "now"))
            pass(0)
            assertEquals("now", messaging.sent.single().text)
            pass(1)
            assertEquals(2, messaging.sent.size)
            assertEquals(OperationStatus.PROCESSING, status(operation))
            pass(10_000)
            assertEquals(3, messaging.sent.size)
        }

    @Test
    fun `while the API is on and the phone awake, the scheduled messages do not need the alarm`() =
        runBlocking {
            accept(request(scheduledAt = now.plusMillis(300)))
            val service = launch(Dispatchers.Default) { api.serve() }

            delay(100)
            assertEquals(0, messaging.sent.size)
            now = now.plusMillis(300)
            withTimeout(5_000) { while (messaging.sent.isEmpty()) delay(10) }

            service.cancelAndJoin()
        }

    @Test
    fun `the scheduled messages are not lost if the phone restarts, or if the API is off at their date`() =
        runTest {
            messaging.queue.apiOpen = false
            val operation = accept(request(scheduledAt = now + Duration.ofHours(1)))
            val restarted = messaging.newQueue()
            now += Duration.ofHours(2)

            restarted.process()
            assertEquals(OperationStatus.QUEUED, status(operation))
            assertEquals(0, messaging.sent.size)
            restarted.apiOpen = true
            pass(0, restarted)

            assertEquals(1, messaging.sent.size)
        }

    @Test
    fun `the scheduled messages can be canceled`() =
        runTest {
            val operation = accept(request(scheduledAt = now + Duration.ofHours(1)))

            assertEquals(ChangeResult.DONE, api.cancelOperation(operation.record.id))
            pass(Duration.ofHours(2).toMillis())

            assertEquals(OperationStatus.CANCELED, status(operation))
            assertEquals(0, messaging.sent.size)
            assertNull(nextAlarm())
        }

    @Test
    fun `a date that passed or that is too far is not valid`() =
        runTest {
            suspend fun send(date: Instant) = api.send(request(scheduledAt = date, key = "$date"))

            assertEquals(SendResult.Rejected.INVALID_DATE, send(now - Duration.ofMinutes(2)))
            assertEquals(SendResult.Rejected.INVALID_DATE, send(now + Duration.ofDays(400)))
            // The clock of the client can be a bit slow.
            assertTrue(send(now - Duration.ofSeconds(30)) is SendResult.Accepted)
            pass(0)
            assertEquals(1, messaging.sent.size)
        }

    @Test
    fun `a request is another one with another date or another address for its events`() =
        runTest {
            val date = now + Duration.ofMinutes(5)
            val first = accept(request(key = "a", scheduledAt = date))

            assertEquals(SendResult.Rejected.KEY_REUSED, api.send(request(key = "a")))
            assertEquals(SendResult.Rejected.KEY_REUSED, api.send(request(key = "a", scheduledAt = date.plusMillis(1))))
            val withCallback = request(key = "a", scheduledAt = date, callbackUrl = "https://example.com")
            assertEquals(SendResult.Rejected.KEY_REUSED, api.send(withCallback))
            // The client can repeat the request after its date.
            now += Duration.ofHours(1)
            val repeated = api.send(request(key = "a", scheduledAt = date)) as SendResult.Accepted
            assertEquals(first.record.id to true, repeated.operation.record.id to repeated.repeated)
        }

    @Test
    fun `an operation can be canceled before its first message`() =
        runTest {
            val operation = accept(request(to = people(3)))

            assertEquals(ChangeResult.DONE, api.cancelOperation(operation.record.id))

            assertEquals(OperationStatus.CANCELED, status(operation))
        }

    @Test
    fun `a message can be canceled only if it was not sent`() =
        runTest {
            val operation = accept(request(to = people(2)))
            pass(0)
            val (first, second) = messages(operation).map { it.record.id }

            assertEquals(ChangeResult.NOT_POSSIBLE, api.cancel(first))
            assertEquals(ChangeResult.DONE, api.cancel(second))
            assertEquals(ChangeResult.NOT_FOUND, api.cancel("other"))
            pass(60_000)

            assertEquals(first, messaging.sent.single().id)
        }

    @Test
    fun `a message that failed can be sent again with the same identifier`() =
        runTest {
            messaging.rejectWith(FailureReason.UNSPECIFIED)
            val id = messages(accept(request())).single().record.id
            pass(0)
            assertEquals(MessageStatus.FAILED, find(id).status)
            messaging.rejectWith(null)

            assertEquals(ChangeResult.DONE, api.retry(id))
            pass(0)
            assertEquals(2, messaging.sent.size)
            assertEquals(MessageStatus.SUBMITTED to 2, find(id).run { status to attempt })
            assertEquals(ChangeResult.NOT_POSSIBLE, api.retry(id))
            report(id, Outcome.Sent, attempt = 2)
            report(id, Outcome.Undelivered, attempt = 2)
            assertEquals(ChangeResult.DONE, api.retry(id))
            pass(0)

            assertEquals(listOf(1, 2, 3), operations.attempts(id).map { it.number })
            assertEquals(1, conversationMessages())
        }

    @Test
    fun `a message with an unknown result is not sent again`() =
        runTest {
            val id = messages(accept(request())).single().record.id
            pass(0)
            pass(SendQueue.REPORT_TIMEOUT)
            messaging.queue.process()

            assertEquals(MessageStatus.UNKNOWN, find(id).status)
            assertEquals(ChangeResult.NOT_POSSIBLE, api.retry(id))
        }

    @Test
    fun `a message appears in its conversation when it is sent`() =
        runTest {
            val operation = accept(request(to = people(2)))
            pass(0)

            assertEquals(1, conversationMessages())
            val (first, second) = messages(operation).map { it.record }
            assertNotNull(first.smsId)
            assertNull(second.smsId)
        }

    @Test
    fun `if the user deletes a message, its number and its text are forgotten`() =
        runTest {
            val operation = accept(request(key = "a"))
            pass(0)
            val message = messages(operation).single().record

            messaging.repositories.messages.delete(MessageId(MessageId.Type.SMS, checkNotNull(message.smsId)))

            val forgotten = messages(operation).single()
            assertNull(forgotten.record.number)
            assertNull(forgotten.text)
            assertTrue((api.send(request(key = "a")) as SendResult.Accepted).repeated)
            assertEquals(1, messaging.sent.size)
        }

    @Test
    fun `the messages that the user wrote on the phone are private`() =
        runTest {
            val id = checkNotNull(messaging.queue.enqueue(MessageAddress("+15555550101"), "hello", null))

            assertNull(operations.message(id))
            assertEquals(ChangeResult.NOT_FOUND, api.cancel(id))
            assertEquals(ChangeResult.NOT_FOUND, api.retry(id))
        }

    @Test
    fun `it does not send if OpenSMS is not the default app`() =
        runTest {
            messaging.loseRole()

            assertEquals(SendResult.Rejected.UNAVAILABLE, api.send(request()))
        }

    @Test
    fun `it does not use another SIM if the one of the request is not ready`() =
        runTest { assertEquals(SendResult.Rejected.SIM_UNAVAILABLE, api.send(request(slot = 1))) }

    @Test
    fun `a text that does not fit in one message is rejected`() =
        runTest {
            accept(request(text = "a".repeat(255 * 153)))
            assertEquals(SendResult.Rejected.TOO_MANY_PARTS, api.send(request(text = "a".repeat(255 * 153 + 1))))
        }

    @Test
    fun `the old operations are deleted, except the ones that did not finish`() =
        runTest {
            val finished = accept(request())
            pass(0)
            report(messaging.sent.single().id, Outcome.Sent)
            messaging.queue.enqueue(MessageAddress("+15555550101"), "hello", null)
            pass(Duration.ofDays(30).toMillis())

            messaging.repositories.retention.deleteOld(now.toEpochMilli())

            assertNull(operations.find(finished.record.id))
        }

    @Test
    fun `the scheduled operations are kept the same time after their date`() =
        runTest {
            val operation = accept(request(scheduledAt = now + Duration.ofDays(60)))
            pass(Duration.ofDays(60).toMillis())
            report(messaging.sent.single().id, Outcome.Sent)

            messaging.repositories.retention.deleteOld(now.toEpochMilli())
            assertNotNull(operations.find(operation.record.id))
            now += Duration.ofDays(30)
            messaging.repositories.retention.deleteOld(now.toEpochMilli())
            assertNull(operations.find(operation.record.id))
        }

    @Test
    fun `the records do not show their content`() =
        runTest {
            val operation = accept(request(key = "secret-key"))
            val message = messages(operation).single()

            val texts = listOf(operation.record, message, message.record).map { it.toString() }

            assertFalse(operation.record.keyHash == "secret-key")
            texts.forEach { text -> listOf("hello", "5550101").forEach { assertFalse(it in text) } }
        }

    /** Does the same as the service of the API, without waiting. */
    private suspend fun pass(
        millis: Long,
        queue: SendQueue = messaging.queue,
    ) {
        val end = now.plusMillis(millis)
        while (true) {
            val next = queue.step()?.let(now::plusMillis)
            if (next == null || next > end) break
            now = next
        }
        now = end
        queue.step()
    }

    private suspend fun accept(request: SendRequest): Operation = (api.send(request) as SendResult.Accepted).operation

    private suspend fun messages(operation: Operation) =
        operations.messages(MessageFilter(operationId = operation.record.id), after = null, limit = 100)

    private suspend fun status(operation: Operation): OperationStatus =
        checkNotNull(operations.find(operation.record.id)).stats.toStatus()

    private fun conversationMessages(): Int =
        checkNotNull(application.contentResolver.query(Sms.CONTENT_URI, null, null, null, null)).use { it.count }

    private suspend fun find(id: String) = checkNotNull(operations.message(id)).record

    private suspend fun report(
        id: String,
        outcome: Outcome,
        attempt: Int = 1,
    ) = messaging.queue.onReport(SendReport(id, attempt, part = 0, parts = 1, outcome))

    private fun nextAlarm(): Long? =
        shadowOf(application.getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm()?.triggerAtMs

    private fun people(count: Int) = List(count) { "+1555555010${it + 1}" }

    @Suppress("LongParameterList") // Each test changes one of them.
    private fun request(
        to: List<String> = listOf("+15555550101"),
        text: String = "hello",
        slot: Int? = null,
        reference: String? = null,
        client: String = "192.168.1.20",
        key: String? = null,
        callbackUrl: String? = null,
        scheduledAt: Instant? = null,
    ): SendRequest {
        val options = SendOptions(slot, reference, callbackUrl, scheduledAt?.toEpochMilli())
        return SendRequest(to, text, options, ApiClient(client, "key_1"), key)
    }
}
