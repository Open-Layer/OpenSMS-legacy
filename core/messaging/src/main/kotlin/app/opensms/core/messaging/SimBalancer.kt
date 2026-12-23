package app.opensms.core.messaging

import javax.inject.Inject

/** Chooses the SIM of each message that does not ask for one. */
internal interface SimBalancer {
    /** @param slots the SIMs that can send now, at least one. */
    fun choose(slots: List<Int>): Int
}

/** One message with each SIM, in turns. */
internal class RoundRobin
    @Inject
    constructor() : SimBalancer {
        private var last = -1

        override fun choose(slots: List<Int>): Int = (slots.find { it > last } ?: slots.min()).also { last = it }
    }
