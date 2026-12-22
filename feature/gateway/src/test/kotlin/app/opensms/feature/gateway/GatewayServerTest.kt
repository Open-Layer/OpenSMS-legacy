package app.opensms.feature.gateway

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

@RunWith(RobolectricTestRunner::class)
class GatewayServerTest {
    private val port = freePort()
    private val client = TestClient(port)
    private var allowed = true
    private var server = server()

    @After
    fun stop() = runBlocking { server.stop() }

    @Test
    fun `the health does not need a token and has no personal data`() {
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

        val missing = client.send("GET", "/v1/nothing")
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

    private fun server() = GatewayServer(setOf(LOCALHOST), port) { GatewayApi().install(this) { allowed } }

    private fun start() = runBlocking { server.start() }

    private fun Answer.code() =
        Json
            .parseToJsonElement(body)
            .jsonObject["code"]
            ?.jsonPrimitive
            ?.content
}
