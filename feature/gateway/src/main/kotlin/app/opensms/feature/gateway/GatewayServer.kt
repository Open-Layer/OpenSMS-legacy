package app.opensms.feature.gateway

import io.ktor.server.application.Application
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.slf4j.helpers.NOPLogger
import java.net.InetAddress

/** The HTTP server, in some addresses of the phone. */
internal class GatewayServer(
    addresses: Set<InetAddress>,
    port: Int,
    api: Application.() -> Unit,
) {
    private val server: EmbeddedServer<*, *> =
        embeddedServer(
            CIO,
            // Its messages could contain data of the requests.
            environment = applicationEnvironment { log = NOPLogger.NOP_LOGGER },
            configure = {
                // Never in all the addresses at once, because it would include the mobile network.
                addresses.forEach { address ->
                    connector {
                        host = checkNotNull(address.hostAddress)
                        this.port = port
                    }
                }
                connectionIdleTimeoutSeconds = IDLE_SECONDS
                reuseAddress = true
            },
            module = api,
        )

    /** Fails with `BindException` if another app uses the port. */
    suspend fun start() {
        withContext(Dispatchers.IO) { server.start(wait = false) }
    }

    /** The requests that have already arrived can finish. */
    suspend fun stop() = withContext(NonCancellable + Dispatchers.IO) { server.stop(GRACE, TIMEOUT) }

    private companion object {
        const val IDLE_SECONDS = 30
        const val GRACE = 200L
        const val TIMEOUT = 2_000L
    }
}
