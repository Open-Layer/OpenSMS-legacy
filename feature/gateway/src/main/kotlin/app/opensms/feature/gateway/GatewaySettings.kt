package app.opensms.feature.gateway

import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the user chose for the API. Only the phone can change it.
 *
 * @property enabled whether the user turned on the API. It can be on without a network.
 * @property vpn whether the API is also available in the VPNs of the phone.
 * @property startOnBoot whether it is turned on again after the phone restarts.
 * @property history whether the clients can read all the messages of the phone.
 */
internal data class GatewayOptions(
    val enabled: Boolean = false,
    val port: Int = DEFAULT_PORT,
    val vpn: Boolean = false,
    val startOnBoot: Boolean = false,
    val history: Boolean = false,
) {
    companion object {
        const val DEFAULT_PORT = 8080

        /** Android does not let the apps use the lower ones. */
        val PORTS = 1024..65535
    }
}

@Singleton
internal class GatewaySettings
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        /** Android can announce a reboot that did not happen, so this counts them. */
        private val boots = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        private val file = context.getSharedPreferences("gateway", Context.MODE_PRIVATE)
        private val _options = MutableStateFlow(read())
        val options: StateFlow<GatewayOptions> = _options

        @Synchronized
        fun update(change: (GatewayOptions) -> GatewayOptions) {
            val options = change(_options.value)
            require(options.port in GatewayOptions.PORTS) { "The port is not valid" }
            file.edit {
                putBoolean(ENABLED, options.enabled)
                putInt(PORT, options.port)
                putBoolean(VPN, options.vpn)
                putBoolean(START_ON_BOOT, options.startOnBoot)
                putBoolean(HISTORY, options.history)
                putInt(BOOTS, boots)
            }
            _options.value = options
        }

        private fun read(): GatewayOptions {
            val default = GatewayOptions()
            val startOnBoot = file.getBoolean(START_ON_BOOT, default.startOnBoot)
            val rebooted = file.getInt(BOOTS, boots) != boots
            return GatewayOptions(
                enabled = file.getBoolean(ENABLED, default.enabled) && (startOnBoot || !rebooted),
                port = file.getInt(PORT, default.port),
                vpn = file.getBoolean(VPN, default.vpn),
                startOnBoot = startOnBoot,
                history = file.getBoolean(HISTORY, default.history),
            )
        }

        private companion object {
            const val ENABLED = "enabled"
            const val PORT = "port"
            const val VPN = "vpn"
            const val START_ON_BOOT = "start_on_boot"
            const val HISTORY = "history"
            const val BOOTS = "boots"
        }
    }
