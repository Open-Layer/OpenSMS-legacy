package app.opensms.feature.gateway

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.FakeMessageStore
import app.opensms.core.data.Operation
import app.opensms.core.data.OperationFilter
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** The messages are simulated, and also what arrives from Google. */
@RunWith(RobolectricTestRunner::class)
class FirebaseRequestsTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val test = TestGateway(application)
    private val clock = test.clock
    private val settings = test.firebase
    private val gateway =
        Gateway(application, test.settings, LocalNetworks(application), test.messaging.access, test.keys, test.api)
    private val requests = FirebaseRequests(settings, gateway, test.keys, test.messaging.api, clock)
    private val key = test.createKey()

    @Before
    fun turnOn() =
        runBlocking {
            FakeMessageStore.register()
            test.settings.update { it.copy(enabled = true) }
            settings.update { it.copy(enabled = true, project = FirebaseProject("my-sms", "1", "2", "3")) }
        }

    @Test
    fun `it accepts the same request as the API, and starts it if Android stopped it`() =
        runBlocking {
            receive(request("+15555550101", "+15555550102", reference = "order-1"))

            assertEquals(FirebaseResult(clock.millis(), problem = null), settings.read().last)
            val operation = operations().single()
            assertEquals(
                listOf("firebase", "order-1", "Hello"),
                operation.record.run { listOf(client, reference, text) },
            )
            assertEquals(2, operation.stats[MessageStatus.QUEUED])
            assertEquals(GatewayService::class.java.name, shadowOf(application).nextStartedService.component?.className)
        }

    @Test
    fun `a request that Google delivers twice sends its messages once`() =
        runBlocking {
            repeat(2) { receive(request("+15555550101"), id = "0:1") }
            assertEquals(1, operations().size)
            assertNull(settings.read().last?.problem)

            receive(request("+15555550101"), id = "0:2")
            assertEquals(2, operations().size)
        }

    @Test
    fun `a client can repeat a request without sending its messages again`() =
        runBlocking {
            listOf("0:1", "0:2").forEach { receive(request("+15555550101"), id = it, idempotencyKey = "order-1") }
            assertEquals(1, operations().size)

            receive(request("+15555550102"), id = "0:3", idempotencyKey = "order-1")
            assertEquals("idempotency_key_reused", settings.read().last?.problem)
            receive(request("+15555550102"), id = "0:4", idempotencyKey = "ó")
            assertEquals("invalid_idempotency_key", settings.read().last?.problem)
        }

    @Test
    fun `it needs a key that works`() =
        runBlocking {
            receive(request("+15555550101"), apiKey = null)
            assertEquals("unauthorized", settings.read().last?.problem)

            test.keys.revoke(checkNotNull(test.keys.matching(key)).id)
            receive(request("+15555550101"))

            assertEquals("unauthorized", settings.read().last?.problem)
            assertTrue(operations().isEmpty())
        }

    @Test
    fun `it says why it rejects a request`() =
        runBlocking {
            val rejected =
                mapOf(
                    null to "invalid_json",
                    "hello" to "invalid_json",
                    """{"to": "+15555550101"}""" to "invalid_message",
                    """{"to": "+15555550101", "message": "Hello", "sim": 1}""" to "unknown_field",
                    """{"to": "112", "message": "Hello"}""" to "emergency_number",
                )

            rejected.forEach { (request, problem) ->
                receive(request)
                assertEquals(problem, settings.read().last?.problem)
            }
            requests.onLost()
            assertEquals("requests_lost", settings.read().last?.problem)
            assertTrue(operations().isEmpty())
        }

    @Test
    fun `a request that arrives a day later does not send anything`() =
        runBlocking {
            val sentAt = clock.millis()
            clock.now += Duration.ofDays(1)
            receive(request("+15555550101"), sentAt = sentAt)
            assertEquals(1, operations().size)

            clock.now += Duration.ofMillis(1)
            receive(request("+15555550102"), sentAt = sentAt)

            assertEquals("request_too_old", settings.read().last?.problem)
            assertEquals(1, operations().size)
        }

    @Test
    fun `it does not accept anything while it is off`() =
        runBlocking {
            test.settings.update { it.copy(enabled = false) }
            receive(request("+15555550101"))
            assertEquals("api_off", settings.read().last?.problem)

            settings.update { it.copy(enabled = false, last = null) }
            test.settings.update { it.copy(enabled = true) }
            receive(request("+15555550101"))

            assertNull(settings.read().last)
            assertTrue(operations().isEmpty())
        }

    @Test
    fun `it says that OpenSMS is not the default app`() =
        runBlocking {
            test.messaging.loseRole()

            receive(request("+15555550101"))

            assertEquals("phone_not_ready", settings.read().last?.problem)
        }

    private fun request(
        vararg to: String,
        reference: String? = null,
    ): String =
        buildJsonObject {
            put("to", buildJsonArray { to.forEach { add(it) } })
            put("message", "Hello")
            reference?.let { put("reference", it) }
        }.toString()

    private suspend fun receive(
        request: String?,
        id: String = "0:${System.nanoTime()}",
        apiKey: String? = key,
        idempotencyKey: String? = null,
        sentAt: Long = clock.millis(),
    ) {
        val data = mapOf("request" to request, "apiKey" to apiKey, "idempotencyKey" to idempotencyKey)
        requests.receive(FirebasePush(data.filterValues { it != null }.mapValues { it.value.orEmpty() }, id, sentAt))
    }

    private suspend fun operations(): List<Operation> =
        test.repositories.operations.list(OperationFilter(), after = null, limit = 10)
}
