package app.opensms.feature.gateway

import android.content.Context
import android.provider.Settings
import app.opensms.core.data.AuditLog
import app.opensms.core.data.SettingsStore
import app.opensms.core.model.AuditAction
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the user chose for the API.
 *
 * @property enabled whether the user turned it on. After a reboot it is `false`, unless [startOnBoot].
 * @property vpn whether the clients can also come from a VPN of the phone.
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
        private val store: SettingsStore,
        private val audit: AuditLog,
        private val clock: Clock,
    ) {
        /** Android can announce a reboot that did not happen, so this counts them. */
        private val boots = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        private val mutex = Mutex()

        val options: Flow<GatewayOptions> = store.all.map(::read).distinctUntilChanged()

        suspend fun read(): GatewayOptions = options.first()

        suspend fun update(change: (GatewayOptions) -> GatewayOptions) =
            mutex.withLock {
                val previous = read()
                val options = change(previous)
                require(options.port in GatewayOptions.PORTS) { "The port is not valid" }
                store.save(
                    mapOf(
                        ENABLED to options.enabled.toString(),
                        PORT to options.port.toString(),
                        VPN to options.vpn.toString(),
                        START_ON_BOOT to options.startOnBoot.toString(),
                        HISTORY to options.history.toString(),
                        BOOTS to boots.toString(),
                    ),
                )
                changes(previous, options).forEach { audit.add(it, clock.millis()) }
            }

        /** Only what changes who can use the API, or what they can do. */
        private fun changes(
            old: GatewayOptions,
            new: GatewayOptions,
        ): List<AuditAction> =
            listOfNotNull(
                (if (new.enabled) AuditAction.API_ON else AuditAction.API_OFF).takeIf { new.enabled != old.enabled },
                (if (new.vpn) AuditAction.VPN_ON else AuditAction.VPN_OFF).takeIf { new.vpn != old.vpn },
                (if (new.history) AuditAction.HISTORY_ON else AuditAction.HISTORY_OFF)
                    .takeIf { new.history != old.history },
            )

        private fun read(all: Map<String, String>): GatewayOptions {
            val default = GatewayOptions()
            val startOnBoot = all[START_ON_BOOT].toBoolean()
            val rebooted = all[BOOTS].let { it != null && it != boots.toString() }
            return GatewayOptions(
                enabled = all[ENABLED].toBoolean() && (startOnBoot || !rebooted),
                port = all[PORT]?.toIntOrNull() ?: default.port,
                vpn = all[VPN].toBoolean(),
                startOnBoot = startOnBoot,
                history = all[HISTORY].toBoolean(),
            )
        }

        private companion object {
            const val ENABLED = "api_enabled"
            const val PORT = "api_port"
            const val VPN = "api_vpn"
            const val START_ON_BOOT = "api_start_on_boot"
            const val HISTORY = "api_history"
            const val BOOTS = "api_boots"
        }
    }
