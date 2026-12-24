package app.opensms.feature.gateway

import java.net.InetAddress
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** So that a client with an error, or an attack, does not keep the phone busy. It does not limit the messages. */
@Singleton
internal class RequestLimit
    @Inject
    constructor(
        private val clock: Clock,
    ) {
        private class Requests(
            val since: Instant,
            val count: Int,
        )

        /** The ones that were used the longest time ago first. */
        private val addresses = LinkedHashMap<InetAddress, Requests>()

        /** Counts a request. @return how long the address has to wait, or `null` if it can continue. */
        @Synchronized
        fun add(address: InetAddress): Duration? {
            val now = clock.instant()
            val previous = addresses.remove(address)?.takeIf { now >= it.since && now < it.since + PERIOD }
            val current = Requests(previous?.since ?: now, (previous?.count ?: 0) + 1)
            addresses[address] = current
            if (addresses.size > MAX_ADDRESSES) addresses.remove(addresses.keys.first())
            return Duration.between(now, current.since + PERIOD).takeIf { current.count > MAX_REQUESTS }
        }

        companion object {
            const val MAX_REQUESTS = 300
            val PERIOD: Duration = Duration.ofMinutes(1)

            /** A local network can have many addresses, and the memory of the phone is limited. */
            private const val MAX_ADDRESSES = 1_000
        }
    }
