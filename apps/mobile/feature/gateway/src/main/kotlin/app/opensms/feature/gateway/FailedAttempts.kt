package app.opensms.feature.gateway

import java.net.InetAddress
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Blocks for a while the addresses that try keys. See docs/adr/0012-abuse-prevention-and-rate-limiting.md. */
@Singleton
internal class FailedAttempts
    @Inject
    constructor(
        private val clock: Clock,
    ) {
        private class Attempts(
            val count: Int,
            val last: Instant,
        )

        /** The oldest ones first. */
        private val addresses = LinkedHashMap<InetAddress, Attempts>()

        /** @return how long the address is still blocked, or `null` if it is not. */
        @Synchronized
        fun blockOf(address: InetAddress): Duration? {
            val attempts = addresses[address]?.takeIf { it.count >= MAX_ATTEMPTS } ?: return null
            return Duration.between(clock.instant(), attempts.last + BLOCK).takeIf { it > Duration.ZERO }
        }

        /** @return whether it is blocked since now. */
        @Synchronized
        fun add(address: InetAddress): Boolean {
            val now = clock.instant()
            val previous = addresses.remove(address)?.takeIf { it.last + BLOCK > now }?.count ?: 0
            addresses[address] = Attempts(previous + 1, now)
            if (addresses.size > MAX_ADDRESSES) addresses.remove(addresses.keys.first())
            return previous + 1 == MAX_ATTEMPTS
        }

        @Synchronized
        fun forget(address: InetAddress) {
            addresses.remove(address)
        }

        companion object {
            const val MAX_ATTEMPTS = 10
            val BLOCK: Duration = Duration.ofMinutes(15)

            /** A local network can have many addresses, and the memory of the phone is limited. */
            private const val MAX_ADDRESSES = 1_000
        }
    }
