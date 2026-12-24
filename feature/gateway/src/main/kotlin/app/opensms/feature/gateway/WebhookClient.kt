package app.opensms.feature.gateway

import android.net.Network
import app.opensms.core.data.WebAddress
import app.opensms.core.model.DeliveryProblem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL
import javax.inject.Inject
import javax.net.ssl.SSLException

/**
 * @property status the one of HTTP, if there was an answer.
 * @property problem `null` if the system received the event.
 */
internal data class WebhookAnswer(
    val status: Int? = null,
    val problem: DeliveryProblem? = null,
)

internal interface WebhookTransport {
    suspend fun post(
        address: WebAddress,
        headers: Map<String, String>,
        body: String,
    ): WebhookAnswer
}

/**
 * Sends the events. It checks the address each time, because a name can change its address between two events.
 *
 * With HTTP, only to the local network, and never through the mobile one. With HTTPS, the certificate proves that it is
 * the right system.
 */
internal class WebhookClient
    @Inject
    constructor(
        private val networks: LocalNetworks,
        private val settings: GatewaySettings,
    ) : WebhookTransport {
        override suspend fun post(
            address: WebAddress,
            headers: Map<String, String>,
            body: String,
        ): WebhookAnswer {
            val vpn = settings.read().vpn
            return withTimeoutOrNull(TOTAL_TIMEOUT) {
                try {
                    val found = withContext(Dispatchers.IO) { InetAddress.getByName(address.host) }
                    val network = if (found.isLocal(vpn)) networks.towards(found, vpn) else null
                    when {
                        address.secure -> open(address.toUrl(address.host), network).send(headers, body)

                        !found.isLocal(vpn) -> WebhookAnswer(problem = DeliveryProblem.NOT_LOCAL)

                        network == null -> WebhookAnswer(problem = DeliveryProblem.NO_CONNECTION)

                        // With the address that was checked, and not with the name.
                        else -> open(address.toUrl(found.hostAddress), network).send(headers + address.name(), body)
                    }
                } catch (e: IOException) {
                    WebhookAnswer(problem = e.problem())
                }
            } ?: WebhookAnswer(problem = DeliveryProblem.TIMEOUT)
        }

        private fun WebAddress.toUrl(host: String?) = URL(if (secure) "https" else "http", host, port, file)

        private fun WebAddress.name() = "Host" to "$host:$port"

        private fun open(
            url: URL,
            network: Network?,
        ) = (network?.openConnection(url) ?: url.openConnection()) as HttpURLConnection

        private fun IOException.problem(): DeliveryProblem =
            when (this) {
                is SocketTimeoutException -> DeliveryProblem.TIMEOUT
                is SSLException -> DeliveryProblem.BAD_CERTIFICATE
                else -> DeliveryProblem.NO_CONNECTION
            }

        private companion object {
            const val TOTAL_TIMEOUT = 20_000L
        }
    }

/** Closes the connection if nobody waits for the answer anymore. */
internal suspend fun HttpURLConnection.send(
    headers: Map<String, String>,
    body: String,
): WebhookAnswer =
    suspendCancellableCoroutine { waiting ->
        waiting.invokeOnCancellation { Dispatchers.IO.asExecutor().execute(::disconnect) }
        Dispatchers.IO.asExecutor().execute { waiting.resumeWith(runCatching { sendNow(headers, body) }) }
    }

private fun HttpURLConnection.sendNow(
    headers: Map<String, String>,
    body: String,
): WebhookAnswer =
    try {
        val bytes = body.encodeToByteArray()
        requestMethod = "POST"
        instanceFollowRedirects = false
        useCaches = false
        connectTimeout = TIMEOUT
        readTimeout = TIMEOUT
        doOutput = true
        // The body is not repeated if the connection fails.
        setFixedLengthStreamingMode(bytes.size)
        headers.forEach(::setRequestProperty)
        outputStream.use { it.write(bytes) }
        val status = responseCode
        // The content of the answer does not matter, so nobody reads it.
        WebhookAnswer(status, DeliveryProblem.REJECTED.takeIf { status !in SUCCESS })
    } finally {
        disconnect()
    }

private const val TIMEOUT = 10_000
private val SUCCESS = HttpURLConnection.HTTP_OK..<HttpURLConnection.HTTP_MULT_CHOICE
