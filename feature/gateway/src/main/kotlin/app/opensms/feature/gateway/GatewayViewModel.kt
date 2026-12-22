package app.opensms.feature.gateway

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
internal class GatewayViewModel
    @Inject
    constructor(
        private val gateway: Gateway,
        private val settings: GatewaySettings,
    ) : ViewModel() {
        val status: StateFlow<GatewayStatus> = gateway.status
        val options: StateFlow<GatewayOptions> = settings.options

        fun turn(on: Boolean) = if (on) gateway.turnOn() else gateway.turnOff()

        fun setPort(port: Int) = settings.update { it.copy(port = port) }

        fun setVpn(allowed: Boolean) = settings.update { it.copy(vpn = allowed) }

        fun setStartOnBoot(start: Boolean) = settings.update { it.copy(startOnBoot = start) }

        fun resume() {
            if (status.value == GatewayStatus.Off) gateway.resume()
        }
    }
