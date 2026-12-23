package app.opensms.feature.gateway

import androidx.lifecycle.ViewModel
import app.opensms.core.messaging.DestinationSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
internal class GatewayViewModel
    @Inject
    constructor(
        private val gateway: Gateway,
        private val settings: GatewaySettings,
        private val token: GatewayToken,
        private val destinations: DestinationSettings,
    ) : ViewModel() {
        private val _newToken = MutableStateFlow<String?>(null)

        /** The token that the user has to copy now, because it cannot be read again. */
        val newToken: StateFlow<String?> = _newToken
        val tokenCreatedAt: StateFlow<Instant?> = token.createdAt
        val status: StateFlow<GatewayStatus> = gateway.status
        val options: StateFlow<GatewayOptions> = settings.options
        val specialNumbers: StateFlow<Boolean> = destinations.specialNumbers

        /** The first time, it also creates the token. */
        fun turnOn() {
            if (token.createdAt.value == null) createToken()
            gateway.turnOn()
        }

        fun turnOff() = gateway.turnOff()

        fun createToken() {
            _newToken.value = token.create()
        }

        fun forgetNewToken() {
            _newToken.value = null
        }

        fun setPort(port: Int) = settings.update { it.copy(port = port) }

        fun setVpn(allowed: Boolean) = settings.update { it.copy(vpn = allowed) }

        fun setStartOnBoot(start: Boolean) = settings.update { it.copy(startOnBoot = start) }

        fun setHistory(allowed: Boolean) = settings.update { it.copy(history = allowed) }

        fun allowSpecialNumbers(allowed: Boolean) = destinations.allowSpecialNumbers(allowed)

        fun resume() {
            if (status.value == GatewayStatus.Off) gateway.resume()
        }
    }
