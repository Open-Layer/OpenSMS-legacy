package app.opensms.feature.gateway

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.WebAddress
import app.opensms.core.model.DeliveryProblem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.IOException
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import kotlin.concurrent.thread

/** With a system in this computer. Only the first test uses the names of others, which the phone rejects. */
@RunWith(RobolectricTestRunner::class)
class WebhookClientTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val server = ServerSocket(0, 1, LOCALHOST)

    @After
    fun stop() = server.close()

    @Test
    fun `with HTTP, nothing leaves the local network`() =
        runBlocking {
            val client = WebhookClient(LocalNetworks(application), TestGateway(application).settings)

            suspend fun post(url: String) = client.post(checkNotNull(WebAddress.parse(url)), emptyMap(), "{}").problem

            listOf(
                "http://8.8.8.8/",
                "http://127.0.0.1:${server.localPort}/",
                "http://localhost/",
                "http://100.64.0.1/",
            ).forEach { assertEquals(it, DeliveryProblem.NOT_LOCAL, post(it)) }
            // The mobile network is not an alternative to the Wi-Fi.
            shadowOf(application.getSystemService(ConnectivityManager::class.java)).run {
                val mobile = ShadowNetworkCapabilities.newInstance()
                shadowOf(mobile).addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                clearAllNetworks()
                addNetwork(ShadowNetwork.newInstance(7), null)
                setNetworkCapabilities(ShadowNetwork.newInstance(7), mobile)
            }
            assertEquals(DeliveryProblem.NO_CONNECTION, post("http://192.168.1.9/"))
        }

    @Test
    fun `an event arrives as it was signed`() =
        runBlocking {
            val request = answer("HTTP/1.1 204 No Content\r\n\r\n")

            val answer = open().send(mapOf("webhook-id" to "evt_1"), """{"a":"ñ"}""")

            assertEquals(WebhookAnswer(204), answer)
            val received = request.await()
            assertEquals("POST /sms?a=b HTTP/1.1", received.lines().first())
            assertEquals(true, "webhook-id: evt_1\r\n" in received)
            assertEquals("""{"a":"ñ"}""", received.substringAfter("\r\n\r\n"))
        }

    @Test
    fun `an error and a redirect are not a success`() =
        runBlocking {
            listOf(
                "HTTP/1.1 302 Found\r\nLocation: http://127.0.0.1:${server.localPort}/other\r\n\r\n" to 302,
                "HTTP/1.1 500 Error\r\nContent-Length: 5\r\n\r\nerror" to 500,
            ).forEach { (text, status) ->
                val request = answer(text)
                assertEquals(WebhookAnswer(status, DeliveryProblem.REJECTED), open().send(emptyMap(), "{}"))
                request.await()
            }
        }

    @Test
    fun `a system that does not exist or never answers does not block the phone`() {
        runBlocking(Dispatchers.IO) {
            val waiting = async { runCatching { open().send(emptyMap(), "{}") } }
            val connection = server.accept()
            delay(100)
            waiting.cancelAndJoin()
            // The phone closed it.
            connection.soTimeout = 10_000
            connection.use { it.getInputStream().readBytes() }
        }
        server.close()
        assertThrows(IOException::class.java) { runBlocking { open().send(emptyMap(), "{}") } }
    }

    private fun open() = URL("http", "127.0.0.1", server.localPort, "/sms?a=b").openConnection() as HttpURLConnection

    /** Receives one request. */
    private fun answer(text: String): Request = Request(server, text)

    private class Request(
        server: ServerSocket,
        answer: String,
    ) {
        private var content = ""
        private val work =
            thread {
                server.accept().use { socket ->
                    content = socket.readRequest()
                    socket.getOutputStream().write(answer.toByteArray())
                    socket.shutdownOutput()
                }
            }

        fun await(): String {
            work.join()
            return content
        }

        private fun Socket.readRequest(): String {
            val bytes = mutableListOf<Byte>()
            val input = getInputStream()
            while (true) {
                bytes += input.read().toByte()
                val text = bytes.toByteArray().decodeToString()
                val size = Regex("content-length: (\\d+)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)
                val body = text.substringAfter("\r\n\r\n", missingDelimiterValue = "-")
                if (body != "-" && body.toByteArray().size >= (size?.toInt() ?: 0)) return text
            }
        }
    }
}
