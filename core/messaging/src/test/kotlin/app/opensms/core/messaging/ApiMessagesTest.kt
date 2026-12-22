package app.opensms.core.messaging

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.FakeMessageStore
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageId
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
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

    @Before
    fun prepare() {
        Robolectric.setupContentProvider(FakeMessageStore::class.java, "sms")
    }

    @Test
    fun `it sends the message and tells its status`() =
        runTest {
            val message = (api.send(request()) as ApiResult.Accepted).message

            assertEquals(MessageStatus.SENDING, message.status)
            assertEquals("+15555550101" to "hello", message.address?.value to message.text)
            assertEquals(1, message.parts)
            assertEquals(now, message.acceptedAt)
            assertEquals(message.id, messaging.sent.single().id)
            assertEquals(message.id, api.find(message.id)?.id)
        }

    @Test
    fun `the same key does not send again, even after a restart`() =
        runTest {
            val first = (api.send(request(key = "a")) as ApiResult.Accepted).message

            val second =
                (
                    messaging.newApi().send(
                        request(key = "a", client = "192.168.1.9"),
                    ) as ApiResult.Repeated
                ).message

            assertEquals(first.id, second.id)
            assertEquals(1, messaging.sent.size)
        }

    @Test
    fun `two simultaneous requests with the same key send one message`() =
        runTest {
            val results = List(5) { async { api.send(request(key = "a")) } }.awaitAll()

            assertEquals(1, results.count { it is ApiResult.Accepted })
            assertEquals(4, results.count { it is ApiResult.Repeated })
            assertEquals(1, messaging.sent.size)
        }

    @Test
    fun `the same key with another content is an error`() =
        runTest {
            api.send(request(key = "a"))

            val others = listOf(request(key = "a", text = "bye"), request(key = "a", to = "+15555550102"))

            others.forEach { assertEquals(ApiResult.KeyReused, api.send(it)) }
            assertEquals(1, messaging.sent.size)
        }

    @Test
    fun `without a key, or with another one, it is another message`() =
        runTest {
            listOf(null, null, "a", "b").forEach { assertTrue(api.send(request(key = it)) is ApiResult.Accepted) }

            assertEquals(4, messaging.sent.size)
        }

    @Test
    fun `the keys are valid for 24 hours`() =
        runTest {
            api.send(request(key = "a"))

            now += Duration.ofHours(24) - Duration.ofSeconds(1)
            assertTrue(api.send(request(key = "a")) is ApiResult.Repeated)
            now += Duration.ofSeconds(1)
            assertTrue(api.send(request(key = "a")) is ApiResult.Accepted)
        }

    @Test
    fun `a message that the user deleted is not sent again`() =
        runTest {
            val message = (api.send(request(key = "a")) as ApiResult.Accepted).message
            val smsId = checkNotNull(messaging.repositories.outgoing.find(message.id)).smsId

            messaging.repositories.messages.delete(MessageId(MessageId.Type.SMS, smsId))

            assertEquals(ApiResult.Deleted, api.send(request(key = "a")))
            assertNull(api.find(message.id))
            assertEquals(1, messaging.sent.size)
        }

    @Test
    fun `the messages that the user wrote on the phone are private`() =
        runTest {
            val id = messaging.queue.enqueue(RECIPIENT, "hello", null)!!

            assertNull(api.find(id))
            assertNull(api.find("other"))
        }

    @Test
    fun `it does not send if OpenSMS is not the default app`() =
        runTest {
            messaging.loseRole()

            assertEquals(ApiResult.Unavailable, api.send(request()))
            assertTrue(messaging.sent.isEmpty())
        }

    @Test
    fun `it does not use another SIM if the one of the request is not ready`() =
        runTest {
            assertEquals(ApiResult.SimUnavailable, api.send(request(slot = 1)))
            assertTrue(messaging.sent.isEmpty())
        }

    @Test
    fun `the record has neither the text, the number nor the key`() =
        runTest {
            val message = (api.send(request(key = "secret-key")) as ApiResult.Accepted).message

            val record = checkNotNull(messaging.repositories.accepted.find(message.id))

            assertEquals("192.168.1.20", record.client)
            assertNotEquals("secret-key", record.keyHash)
            listOf("hello", "5550101", "secret-key").forEach { assertFalse(it in record.toString()) }
        }

    @Test
    fun `each person has a limit, and the parts count separately`() =
        runTest {
            repeat(3) { assertTrue(api.send(request()) is ApiResult.Accepted) }
            now += Duration.ofMinutes(4)
            assertTrue(api.send(request(text = "a".repeat(200))) is ApiResult.Accepted)

            // The same number, written in another way.
            val limited = api.send(request()) as ApiResult.LimitReached
            assertEquals(Duration.ofMinutes(6), limited.retryAfter)
            assertTrue(api.send(request(to = "+15555550102")) is ApiResult.Accepted)
            now += limited.retryAfter
            assertTrue(api.send(request()) is ApiResult.Accepted)
        }

    @Test
    fun `each SIM has a limit, which includes the messages of the user`() =
        runTest {
            repeat(24) { messaging.sender.send(MessageAddress("+1555555${1000 + it}"), "hello", sim = null) }
            assertTrue(api.send(request()) is ApiResult.Accepted)

            assertEquals(Duration.ofMinutes(30), (api.send(request()) as ApiResult.LimitReached).retryAfter)
            // The user can always send.
            assertTrue(messaging.sender.send(RECIPIENT, "hello", sim = null))
            assertEquals(26, messaging.sent.size)
        }

    @Test
    fun `each SIM has a limit for the day`() =
        runTest {
            messaging.limits.update { it.copy(simDay = 3) }
            repeat(3) {
                assertTrue(api.send(request(to = "+1555555010$it")) is ApiResult.Accepted)
                now += Duration.ofHours(1)
            }

            assertEquals(Duration.ofHours(21), (api.send(request()) as ApiResult.LimitReached).retryAfter)
        }

    @Test
    fun `repeating a request does not count`() =
        runTest {
            repeat(5) { api.send(request(key = "$it")) }

            assertTrue(api.send(request(key = "0")) is ApiResult.Repeated)
            assertTrue(api.send(request(key = "5")) is ApiResult.LimitReached)
        }

    @Test
    fun `a text that would never fit is rejected`() =
        runTest {
            assertEquals(ApiResult.TooManyParts, api.send(request(text = "a".repeat(1_000))))
            messaging.limits.update { it.copy(recipient = 10) }
            assertTrue(api.send(request(text = "a".repeat(1_000))) is ApiResult.Accepted)
        }

    @Test
    fun `it never sends to the emergency numbers of any country`() =
        runTest {
            messaging.limits.update { it.copy(specialNumbers = true) }

            listOf("911", "112", "999", "000").forEach {
                assertEquals(it, ApiResult.EmergencyNumber, api.send(request(to = it)))
            }
            assertTrue(messaging.sent.isEmpty())
        }

    @Test
    fun `short codes and premium numbers need the permission of the user`() =
        runTest {
            val special = listOf("24273", "+19002345678", "+999123456789")
            special.forEach { assertEquals(it, ApiResult.SpecialNumber, api.send(request(to = it))) }

            messaging.limits.update { it.copy(specialNumbers = true) }

            special.forEach { assertTrue(it, api.send(request(to = it)) is ApiResult.Accepted) }
        }

    @Test
    fun `the activity has only the messages of the API`() =
        runTest {
            messaging.sender.send(RECIPIENT, "hello", sim = null)
            api.send(request())
            now += Duration.ofMinutes(1)
            api.send(request(client = "192.168.1.9"))

            val activity = api.activity.first()
            assertEquals(listOf("192.168.1.9", "192.168.1.20"), activity.map { it.message.client })
            assertEquals(List(2) { MessageStatus.SENDING }, activity.map { it.status })
        }

    private fun request(
        to: String = RECIPIENT.value,
        text: String = "hello",
        slot: Int? = null,
        client: String = "192.168.1.20",
        key: String? = null,
    ) = ApiRequest(MessageAddress(to), text, slot, client, key)

    private companion object {
        val RECIPIENT = MessageAddress("+15555550101")
    }
}
