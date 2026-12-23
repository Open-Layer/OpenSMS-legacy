package app.opensms.feature.gateway

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.AuditAction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.BindException
import java.net.InetAddress
import java.net.ServerSocket
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class GatewayServerTest {
    private val port = freePort()
    private val client = TestClient(port)
    private val clock = TestClock()
    private val gateway = TestGateway(ApplicationProvider.getApplicationContext<Application>(), clock)
    private val valid = gateway.createKey()
    private val api = gateway.api
    private var allowed = true
    private var server = server()

    @After
    fun stop() = runBlocking { server.stop() }

    @Test
    fun `the health does not need a key and has no personal data`() {
        start()

        val answer = client.send("GET", "/v1/health")

        assertEquals(200, answer.status)
        assertEquals("""{"status":"ok"}""", answer.body)
        assertEquals("no-store", answer.headers["cache-control"])
    }

    @Test
    fun `a web page of another site cannot read the answers`() {
        start()

        val answer = client.send("GET", "/v1/health", mapOf("Origin" to "https://example.com"))

        assertNull(answer.headers["access-control-allow-origin"])
    }

    @Test
    fun `the errors have a fixed code`() {
        start()

        val missing = client.send("GET", "/v1/nothing", bearer(valid))
        val method = client.send("DELETE", "/v1/health")

        assertEquals(404 to "not_found", missing.status to missing.code())
        assertEquals(405 to "method_not_allowed", method.status to method.code())
        assertEquals("GET", method.headers["allow"])
        assertEquals("application/problem+json", missing.headers["content-type"])
    }

    @Test
    fun `an address that is not from the local network is rejected`() {
        allowed = false
        start()

        val answer = client.send("GET", "/v1/health")

        assertEquals(403 to "address_not_allowed", answer.status to answer.code())
    }

    @Test
    fun `everything except the health needs a key`() {
        start()

        val missing = client.send("GET", "/v1/nothing")
        val wrong = client.send("GET", "/v1/nothing", bearer("$valid."))
        val inTheAddress = client.send("GET", "/v1/nothing?token=$valid")
        val otherScheme = client.send("GET", "/v1/nothing", mapOf("Authorization" to "Basic $valid"))

        listOf(missing, wrong, inTheAddress, otherScheme).forEach {
            assertEquals(401 to "unauthorized", it.status to it.code())
            assertEquals("Bearer", it.headers["www-authenticate"])
        }
        assertEquals(404, client.send("GET", "/v1/nothing", bearer(valid)).status)
    }

    @Test
    fun `a revoked key does not work, and the others do`() {
        start()
        val other = gateway.createKey("Other")

        runBlocking { gateway.keys.run { revoke(checkNotNull(matching(valid)).id) } }

        assertEquals(401, client.send("GET", "/v1/nothing", bearer(valid)).status)
        assertEquals(404, client.send("GET", "/v1/nothing", bearer(other)).status)
    }

    @Test
    fun `an address that sends too many requests has to wait`() {
        start()

        repeat(300) { assertEquals(200, client.send("GET", "/v1/health").status) }
        val blocked = client.send("GET", "/v1/health")

        assertEquals(429 to "too_many_requests", blocked.status to blocked.code())
        assertEquals("61", blocked.headers["retry-after"])
        clock.now += Duration.ofMinutes(1)
        assertEquals(200, client.send("GET", "/v1/health").status)
    }

    @Test
    fun `an address that tries keys is blocked for a while`() {
        start()

        repeat(10) { assertEquals(401, client.send("GET", "/v1/nothing", bearer("wrong")).status) }
        val blocked = client.send("GET", "/v1/nothing", bearer(valid))

        assertEquals(429 to "too_many_failed_attempts", blocked.status to blocked.code())
        assertEquals("901", blocked.headers["retry-after"])
        val event =
            runBlocking {
                gateway.repositories.audit
                    .events(1)
                    .first()
                    .single()
            }
        assertEquals(AuditAction.ADDRESS_BLOCKED to "127.0.0.1", event.action to event.detail)
        clock.now += Duration.ofMinutes(15)
        assertEquals(404, client.send("GET", "/v1/nothing", bearer(valid)).status)
    }

    @Test
    fun `a request without a key does not count as an attempt`() {
        start()

        repeat(20) { client.send("GET", "/v1/nothing") }

        assertEquals(404, client.send("GET", "/v1/nothing", bearer(valid)).status)
    }

    @Test
    fun `a name that points to the phone is rejected`() {
        start()

        listOf("example.com", "example.com:$port", "127.0.0.1", "127.0.0.1:1", "localhost:$port").forEach {
            val answer = client.send("GET", "/v1/health", mapOf("Host" to it))
            assertEquals(403 to "host_not_allowed", answer.status to answer.code())
        }
    }

    @Test
    fun `it fails if another app uses the port`() {
        ServerSocket(port, 1, LOCALHOST).use {
            val error = assertThrows(Exception::class.java) { start() }
            assertTrue(generateSequence<Throwable>(error) { it.cause }.any { it is BindException })
        }
    }

    @Test
    fun `it can start again in the same port`() {
        repeat(3) {
            start()
            assertEquals(200, client.send("GET", "/v1/health").status)
            stop()
            server = server()
        }
    }

    @Test
    fun `only the private addresses are local`() {
        val local = listOf("10.0.0.1", "172.16.0.1", "172.31.255.254", "192.168.1.20")
        val shared = listOf("100.64.0.1", "100.127.255.254")
        val others =
            listOf("8.8.8.8", "172.32.0.1", "100.63.0.1", "100.128.0.1", "127.0.0.1", "fd00::1", "::1")

        assertEquals(local, (local + shared + others).filter { InetAddress.getByName(it).isLocal(vpn = false) })
        assertEquals(local + shared, (local + shared + others).filter { InetAddress.getByName(it).isLocal(vpn = true) })
    }

    private fun server() =
        GatewayServer(setOf(LOCALHOST), port) {
            api.install(this, GatewayPlace(setOf("127.0.0.1:$port"), clock.instant()) { allowed })
        }

    private fun bearer(key: String) = mapOf("Authorization" to "Bearer $key")

    private fun start() = runBlocking { server.start() }

    private fun Answer.code() =
        Json
            .parseToJsonElement(body)
            .jsonObject["code"]
            ?.jsonPrimitive
            ?.content
}
