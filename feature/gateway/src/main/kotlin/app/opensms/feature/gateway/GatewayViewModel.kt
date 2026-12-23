package app.opensms.feature.gateway

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.data.Retention
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the user can change of the API. */
internal interface GatewayActions {
    fun turnOff()

    fun setVpn(allowed: Boolean)

    fun setStartOnBoot(start: Boolean)

    fun setHistory(allowed: Boolean)
}

@HiltViewModel
internal class GatewayViewModel
    @Inject
    constructor(
        private val gateway: Gateway,
        private val settings: GatewaySettings,
        private val keys: ApiKeys,
        private val retention: Retention,
    ) : ViewModel(),
        GatewayActions {
        private val _newKey = MutableStateFlow<String?>(null)

        /** The key that the user has to copy now, because it cannot be read again. */
        val newKey: StateFlow<String?> = _newKey
        val status: StateFlow<GatewayStatus> = gateway.status
        val options: StateFlow<GatewayOptions?> = settings.options.whileVisible(this)

        /** How many keys work. */
        val keyCount: StateFlow<Int?> =
            keys.all.map { all -> all.count { it.revokedAt == null } }.whileVisible(this)

        /** For how many days OpenSMS keeps what the API did. */
        val retentionDays: StateFlow<Int?> = retention.days.whileVisible(this)

        /** The first time, it also creates a key. */
        fun turnOn() {
            viewModelScope.launch {
                if (!keys.exist()) _newKey.value = keys.create(name = null)
                gateway.turnOn()
            }
        }

        override fun turnOff() {
            viewModelScope.launch { gateway.turnOff() }
        }

        fun forgetNewKey() {
            _newKey.value = null
        }

        fun setPort(port: Int) = update { it.copy(port = port) }

        override fun setVpn(allowed: Boolean) = update { it.copy(vpn = allowed) }

        override fun setStartOnBoot(start: Boolean) = update { it.copy(startOnBoot = start) }

        override fun setHistory(allowed: Boolean) = update { it.copy(history = allowed) }

        fun setRetention(days: Int) {
            viewModelScope.launch { retention.setDays(days) }
        }

        fun resume() {
            viewModelScope.launch { if (status.value == GatewayStatus.Off) gateway.resume() }
        }

        private fun update(change: (GatewayOptions) -> GatewayOptions) {
            viewModelScope.launch { settings.update(change) }
        }
    }
