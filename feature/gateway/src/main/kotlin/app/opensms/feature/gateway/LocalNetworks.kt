package app.opensms.feature.gateway

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN
import android.net.NetworkCapabilities.TRANSPORT_ETHERNET
import android.net.NetworkCapabilities.TRANSPORT_VPN
import android.net.NetworkCapabilities.TRANSPORT_WIFI
import android.net.NetworkRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import java.net.Inet4Address
import java.net.InetAddress
import java.nio.ByteBuffer
import javax.inject.Inject

/** The networks where the API can be. See docs/adr/0005-connectivity-model.md. */
internal class LocalNetworks
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        /**
         * The addresses of the phone in Wi-Fi and Ethernet, and never in the mobile network.
         *
         * @param vpn whether to include the VPNs.
         */
        fun addresses(vpn: Boolean): Flow<Set<InetAddress>> =
            callbackFlow {
                val found = mutableMapOf<Network, Set<InetAddress>>()

                fun update(change: () -> Unit) {
                    synchronized(found) {
                        change()
                        trySend(found.values.flatten().toSet())
                    }
                }
                val callback =
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onLinkPropertiesChanged(
                            network: Network,
                            properties: LinkProperties,
                        ) = update {
                            found[network] =
                                properties.linkAddresses
                                    .map { it.address }
                                    .filter { it.isLocal(vpn) }
                                    .toSet()
                        }

                        override fun onLost(network: Network) = update { found.remove(network) }
                    }
                trySend(emptySet())
                val connectivity = context.getSystemService(ConnectivityManager::class.java)
                connectivity.registerNetworkCallback(request(vpn), callback)
                awaitClose { connectivity.unregisterNetworkCallback(callback) }
            }.conflate().distinctUntilChanged()

        /**
         * Finds how to reach an address that is not in the internet.
         *
         * @param vpn whether to also look for it in the VPNs.
         * @return `null` if there is no way without the mobile network, which is not private.
         */
        @Suppress("DEPRECATION") // The alternative is to listen to all the networks all the time.
        fun towards(
            address: InetAddress,
            vpn: Boolean,
        ): Network? {
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            val networks =
                connectivity.allNetworks.filter { network ->
                    val capabilities = connectivity.getNetworkCapabilities(network)
                    val types = listOfNotNull(TRANSPORT_WIFI, TRANSPORT_ETHERNET, TRANSPORT_VPN.takeIf { vpn })
                    capabilities != null && types.any(capabilities::hasTransport)
                }
            // One can be connected directly to it. If not, a router can know the way.
            val direct =
                networks.find { network ->
                    val routes = connectivity.getLinkProperties(network)?.routes.orEmpty()
                    routes.any { !it.isDefaultRoute && it.matches(address) }
                }
            return direct ?: networks.firstOrNull()
        }

        private fun request(vpn: Boolean): NetworkRequest =
            NetworkRequest
                .Builder()
                .addTransportType(TRANSPORT_WIFI)
                .addTransportType(TRANSPORT_ETHERNET)
                .apply { if (vpn) addTransportType(TRANSPORT_VPN).removeCapability(NET_CAPABILITY_NOT_VPN) }
                .build()
    }

/**
 * Whether the address belongs to a private network. Any other one could be reachable from the internet.
 *
 * @param vpn whether to include the range that some VPNs use, which mobile networks also use.
 */
internal fun InetAddress.isLocal(vpn: Boolean): Boolean =
    this is Inet4Address && (isSiteLocalAddress || (vpn && ByteBuffer.wrap(address).getInt() and SHARED_MASK == SHARED))

/** 100.64.0.0/10 (RFC 6598). */
private const val SHARED = 0x64400000
private const val SHARED_MASK = 0xFFC00000.toInt()
