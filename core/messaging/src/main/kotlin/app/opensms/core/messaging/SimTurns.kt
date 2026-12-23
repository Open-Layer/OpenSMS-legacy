package app.opensms.core.messaging

import app.opensms.core.data.Senders
import javax.inject.Inject
import javax.inject.Singleton

/** Decides which SIM sends the next message, and how long each one waits between the messages of a bulk request. */
@Singleton
internal class SimTurns
    @Inject
    constructor(
        private val balancer: SimBalancer,
        private val timer: QueueTimer,
    ) {
        /** Without the permission to read the SIMs, there is only one, and its slot is `null`. */
        private val pauses = mutableMapOf<Int?, Pause>()

        /** @return the SIMs that do not have to wait before a message of a bulk request. */
        fun free(ready: Senders): Senders =
            if (ready.unknown) {
                if (pauseLeft(null) == 0L) ready else Senders.NONE
            } else {
                Senders(ready.slots.filter { pauseLeft(it) == 0L })
            }

        /** @return how long until one of these SIMs is free, or 0 if there is one now. */
        fun shortestPause(ready: Senders): Long =
            (if (ready.unknown) listOf(null) else ready.slots).minOfOrNull(::pauseLeft) ?: 0

        /** @return `null` if only Android knows the SIMs. */
        fun choose(senders: Senders): Int? = senders.slots.takeIf { it.isNotEmpty() }?.let(balancer::choose)

        fun pause(
            slot: Int?,
            millis: Long,
        ) {
            pauses[slot] = Pause(timer.now, millis)
        }

        /** If the clock of the phone changes, the next message does not wait. */
        private fun pauseLeft(slot: Int?): Long =
            pauses[slot]?.run { (since + millis - timer.now).takeIf { it in 1..millis } } ?: 0

        private class Pause(
            val since: Long,
            val millis: Long,
        )
    }

private val Senders.unknown: Boolean get() = any && slots.isEmpty()
