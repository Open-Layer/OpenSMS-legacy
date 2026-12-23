package app.opensms.feature.gateway

import android.app.AlarmManager
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.DeliveryRecord
import app.opensms.core.data.FakeMessageStore
import app.opensms.core.data.WebAddress
import app.opensms.core.messaging.ApiClient
import app.opensms.core.messaging.SendOptions
import app.opensms.core.messaging.SendRequest
import app.opensms.core.messaging.SendResult
import app.opensms.core.model.DeliveryProblem
import app.opensms.core.model.FailureReason
import app.opensms.core.model.WebhookEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** The systems are simulated, and also the messages. */
@RunWith(RobolectricTestRunner::class)
class WebhookSenderTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val clock = TestClock()
    private val gateway = TestGateway(application, clock)
    private val repositories = gateway.repositories
    private val timer = WebhookTimer(application, clock)
    private val transport = RecordingWebhooks()
    private val sender =
        WebhookSender(gateway.webhooks, repositories.outbox, repositories.operations, TestBox, transport, timer)
    private val all = WebhookEvent.entries.toSet()

    @Before
    fun prepare() {
        FakeMessageStore.register()
    }

    @Test
    fun `a system receives the signed events that the document describes`() =
        run {
            val secret = gateway.webhooks.create(WebhookDraft("https://example.com/sms", all, always = true))
            gateway.messaging.rejectWith(FailureReason.INVALID_MESSAGE)
            val operation = send("+15555550101")

            val failed = transport.next()
            assertEquals("https://example.com/sms", failed.url)
            val message = failed.json()
            assertEquals(
                listOf("message.failed", operation, "+15555550101", "FAILED", "invalid_message", "order-1"),
                listOf("event", "operationId", "to", "status", "errorCode", "reference").map { message.text(it) },
            )
            assertEquals("2026-01-01T00:00:00.000Z", message.text("timestamp"))
            assertEquals(message.text("eventId"), failed.headers["webhook-id"])
            val time = checkNotNull(failed.headers["webhook-timestamp"]).toLong()
            assertEquals(clock.instant().epochSecond, time)
            val signature = sign(secret, message.text("eventId"), time, failed.body)
            assertEquals(signature, failed.headers["webhook-signature"])
            assertEquals("The text never leaves the phone", false, "private" in failed.body)

            val finished = transport.next()
            assertEquals("operation.completed" to "FAILED", finished.json().run { text("event") to text("status") })
            val contract = Contract()
            contract.checkEvent("message", failed.body)
            contract.checkEvent("operation", finished.body)
            assertEquals(setOf("message", "operation"), contract.webhooks)
        }

    @Test
    fun `an event that did not arrive is sent again later, with the same identifier`() =
        run {
            gateway.webhooks.create(
                WebhookDraft("https://example.com/sms", setOf(WebhookEvent.SUBMITTED), always = true),
            )
            transport.answer = WebhookAnswer(503, DeliveryProblem.REJECTED)
            send("+15555550101")
            val first = transport.next().json()
            val waiting = delivery { it.attempts == 1 }
            assertEquals(listOf(503, DeliveryProblem.REJECTED), waiting.run { listOf(answer, problem) })
            assertEquals(clock.millis() + 10_000, waiting.nextAttemptAt)

            transport.answer = WebhookAnswer(200)
            clock.now += Duration.ofSeconds(10)
            timer.ring()
            assertEquals(first, transport.next().json())
            val received = delivery { it.attempts == 2 }
            assertEquals(listOf(200, null, null), received.run { listOf(answer, problem, nextAttemptAt) })
        }

    @Test
    fun `the phone wakes up for a long wait`() =
        run {
            gateway.webhooks.create(
                WebhookDraft("https://example.com/sms", setOf(WebhookEvent.SUBMITTED), always = true),
            )
            transport.answer = WebhookAnswer(500, DeliveryProblem.REJECTED)
            send("+15555550101")
            listOf(10L, 30L).forEachIndexed { i, wait ->
                delivery { it.attempts == i + 1 }
                clock.now += Duration.ofSeconds(wait)
                timer.ring()
            }
            val expected = checkNotNull(delivery { it.attempts == 3 }.nextAttemptAt)
            assertEquals(clock.millis() + 120_000, expected)
            // The pause of the webhook after a failure.
            clock.now += Duration.ofSeconds(5)
            timer.ring()

            val alarms = shadowOf(application.getSystemService(AlarmManager::class.java))
            // The queue of the messages has its own alarm.
            withTimeout(TIMEOUT) { while (alarms.scheduledAlarms.none { it.triggerAtMs == expected }) delay(10) }
        }

    @Test
    fun `a request can choose where to receive its events`() =
        run {
            gateway.webhooks.create(WebhookDraft("https://example.com/sms", all, always = false))
            send("+15555550101")
            val id = send("+15555550102", callback = "https://example.com/sms/2?a=b")

            val event = transport.next()
            assertEquals("https://example.com/sms/2?a=b" to id, event.url to event.json().text("operationId"))
        }

    @Test
    fun `without its secret, an event does not leave the phone`() =
        run {
            val draft = WebhookDraft("https://example.com/sms", setOf(WebhookEvent.SUBMITTED), always = true)
            gateway.webhooks.create(draft)
            val webhook =
                repositories.webhooks.all
                    .first()
                    .single()
            repositories.webhooks.save(webhook.copy(secret = "lost"))
            send("+15555550101")

            assertEquals(DeliveryProblem.NO_SECRET, delivery { it.attempts == 1 }.problem)
            assertNull(transport.sent.tryReceive().getOrNull())
        }

    @Test
    fun `an event waits longer after each failure, and one day at most`() {
        val rejected = WebhookAnswer(500, DeliveryProblem.REJECTED)
        val lost = WebhookAnswer(problem = DeliveryProblem.NO_CONNECTION)
        assertEquals(listOf(10L, 30, 120, 600, 1_800, 3_600, 10_800, 10_800), waits(rejected).take(8))
        assertEquals(listOf(10L, 30, 120, 300, 300), waits(lost).take(5))
        listOf(rejected, lost).forEach {
            val total = waits(it).sum()
            assertEquals("$total", true, total in 20 * 3_600..24 * 3_600)
        }
        assertEquals(listOf(1L, 2, 4, 256, 300, 300), listOf(1, 2, 3, 9, 10, 1_000).map { pauseAfter(it) / 1_000 })
    }

    /** @return the seconds between the attempts of an event that never arrives. */
    private fun waits(answer: WebhookAnswer): List<Long> {
        val start =
            DeliveryRecord(webhookId = "", eventId = "", event = WebhookEvent.SENT, operationId = "", createdAt = 0)
        val attempts = generateSequence(start) { last -> last.nextAttemptAt?.let { last.after(answer, it) } }
        return attempts.mapNotNull { it.nextAttemptAt }.zipWithNext { a, b -> (b - a) / 1_000 }.toList()
    }

    private fun run(test: suspend CoroutineScope.() -> Unit) =
        runBlocking {
            val service = launch(Dispatchers.Default) { sender.run() }
            test()
            service.cancelAndJoin()
        }

    private suspend fun send(
        to: String,
        callback: String? = null,
    ): String {
        val options = SendOptions(reference = "order-1", callbackUrl = callback)
        val request = SendRequest(listOf(to), "private", options, ApiClient("192.168.1.9", keyId = null))
        val result = gateway.messaging.api.send(request) as SendResult.Accepted
        gateway.messaging.sendDue()
        return result.operation.record.id
    }

    private suspend fun delivery(condition: (DeliveryRecord) -> Boolean): DeliveryRecord {
        val deliveries = repositories.outbox.deliveries(1)
        val found = withTimeout(TIMEOUT) { deliveries.first { list -> list.singleOrNull()?.let(condition) == true } }
        return checkNotNull(found.singleOrNull()).also { assertNotNull(it) }
    }

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    private class Post(
        val url: String,
        val headers: Map<String, String>,
        val body: String,
    ) {
        fun json() = Json.parseToJsonElement(body).jsonObject
    }

    private class RecordingWebhooks : WebhookTransport {
        @Volatile
        var answer = WebhookAnswer(200)
        val sent = Channel<Post>(Channel.UNLIMITED)

        suspend fun next(): Post = withTimeout(TIMEOUT) { sent.receive() }

        override suspend fun post(
            address: WebAddress,
            headers: Map<String, String>,
            body: String,
        ): WebhookAnswer {
            sent.send(Post(address.toString(), headers, body))
            return answer
        }
    }

    private companion object {
        const val TIMEOUT = 20_000L
    }
}
