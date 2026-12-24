package app.opensms.feature.gateway

import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import app.opensms.core.messaging.MessagingAccess
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.net.BindException
import java.net.InetAddress
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** What the API is doing. */
internal sealed interface GatewayStatus {
    data object Off : GatewayStatus

    data object Starting : GatewayStatus

    /** It starts as soon as there is a network where it can be. */
    data object NoNetwork : GatewayStatus

    /** @property urls where the clients can find it. */
    data class Running(
        val urls: List<String>,
    ) : GatewayStatus

    /** Another app uses the port. */
    data class PortInUse(
        val port: Int,
    ) : GatewayStatus

    data object Failed : GatewayStatus
}

/** Turns the API on and off, and keeps it in the current networks. */
@Singleton
internal class Gateway
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val settings: GatewaySettings,
        private val networks: LocalNetworks,
        private val access: MessagingAccess,
        private val keys: ApiKeys,
        private val api: GatewayApi,
    ) {
        private val _status = MutableStateFlow<GatewayStatus>(GatewayStatus.Off)
        val status: StateFlow<GatewayStatus> = _status

        /** Whether it has to be running. */
        suspend fun wanted(): Boolean = settings.read().enabled && access.allowed

        /** Whether the user turned it on, even if it cannot run now. */
        suspend fun isOn(): Boolean = settings.read().enabled

        /** It needs a key. */
        suspend fun turnOn() {
            check(keys.exist()) { "There are no keys" }
            settings.update { it.copy(enabled = true) }
            resume()
        }

        suspend fun turnOff() {
            settings.update { it.copy(enabled = false) }
            context.stopService(GatewayService.intent(context))
        }

        /** Android can forbid it if the user is not looking at the app. Then, it stays off until the user opens it. */
        suspend fun resume() {
            if (!wanted()) return
            try {
                ContextCompat.startForegroundService(context, GatewayService.intent(context))
            } catch (e: IllegalStateException) {
                Log.w(TAG, "The API could not be started: ${e.javaClass.simpleName}")
            }
        }

        /** Works until it is cancelled, or until OpenSMS is not the default app anymore. */
        suspend fun run() {
            _status.value = GatewayStatus.Starting
            try {
                coroutineScope {
                    val server = launch { serve() }
                    access.changes.first { allowed -> !allowed }
                    server.cancel()
                }
            } finally {
                _status.value = GatewayStatus.Off
            }
        }

        private suspend fun serve() {
            settings.options
                .map { it.port to it.vpn }
                .distinctUntilChanged()
                .collectLatest { (port, vpn) -> networks.addresses(vpn).collectLatest { serve(it, port, vpn) } }
        }

        private suspend fun serve(
            addresses: Set<InetAddress>,
            port: Int,
            vpn: Boolean,
        ) {
            if (addresses.isEmpty()) {
                _status.value = GatewayStatus.NoNetwork
                return
            }
            val place = GatewayPlace(addresses.map { it.withPort(port) }.toSet(), Instant.now()) { it.isLocal(vpn) }
            val server = GatewayServer(addresses, port) { api.install(this, place) }
            try {
                _status.value = server.tryToStart(port) ?: GatewayStatus.Running(place.hosts.map { "http://$it" })
                awaitCancellation()
            } finally {
                server.stop()
            }
        }

        /** @return the problem, or `null` if it started. */
        @Suppress("TooGenericExceptionCaught") // The user has to know it, whatever the reason is.
        private suspend fun GatewayServer.tryToStart(port: Int): GatewayStatus? =
            try {
                start()
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "The API could not listen: ${e.javaClass.simpleName}")
                val inUse = generateSequence<Throwable>(e) { it.cause }.any { it is BindException }
                if (inUse) GatewayStatus.PortInUse(port) else GatewayStatus.Failed
            }

        private companion object {
            const val TAG = "OpenSMS"
        }
    }

private fun InetAddress.withPort(port: Int) = "$hostAddress:$port"
