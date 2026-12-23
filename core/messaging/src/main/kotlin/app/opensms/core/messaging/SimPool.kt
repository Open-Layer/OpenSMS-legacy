package app.opensms.core.messaging

import app.opensms.core.data.MessageRecord
import app.opensms.core.data.Senders
import app.opensms.core.data.SimRecord
import app.opensms.core.data.SimStore
import app.opensms.core.data.SimSummary
import app.opensms.core.telephony.SimCards
import app.opensms.core.telephony.SimDetails
import app.opensms.core.telephony.SimMonitor
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The SIMs that send the messages of the API. The ones that the user writes do not depend on it.
 *
 * See docs/adr/0021-sim-selection.md.
 */
@Singleton
class SimPool
    @Inject
    internal constructor(
        private val cards: SimCards,
        private val monitor: SimMonitor,
        private val store: SimStore,
        internal val turns: SimTurns,
        private val timer: QueueTimer,
    ) {
        private val mutex = Mutex()

        private val edits =
            MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

        /** The SIMs that the phone has or had, with what they did. */
        val summaries: Flow<List<SimSummary>> get() = store.summaries

        /** It emits when a SIM appears, disappears, its signal changes, or the user decides something about it. */
        internal val changes: Flow<Unit> get() = merge(monitor.changes, edits)

        /** The SIMs that the phone has or had. It is empty if OpenSMS cannot read them. */
        suspend fun all(): List<SimRecord> = mutex.withLock { refresh() }

        /** The SIMs that can send now. If OpenSMS cannot read them, Android chooses the SIM. */
        internal suspend fun ready(): Senders {
            val sims = all()
            return if (cards.known) Senders(sims.filter { it.usable }.map { it.slot }) else UNKNOWN
        }

        /**
         * @return the SIMs that cannot send since before that date. If there is no other one, it includes `null`, for
         *   the messages that do not ask for any.
         */
        internal suspend fun stoppedSince(time: Long): List<Int?> {
            val sims = all()
            val stopped = sims.filter { sim -> sim.unusableSince?.let { it <= time } == true }.map { it.slot }
            return if (cards.known && stopped.size == sims.size) stopped + null else stopped
        }

        /** @return the SIM for this message, or `null` if Android chooses it. */
        internal fun slotFor(
            message: MessageRecord,
            senders: Senders,
        ): Int? {
            // The user does not expect that their messages take turns with the ones of another system.
            val turn = if (message.operationId == null) null else turns.choose(senders)
            return message.requestedSlot ?: turn ?: cards.default()?.slot
        }

        internal fun subscriptionId(slot: Int?): Int? = cards.active().find { it.slot == slot }?.subscriptionId

        /**
         * Stops using a SIM if its last messages failed without a known reason, for example because it has no credit.
         *
         * @return whether it stopped now.
         */
        internal suspend fun stopIfFailing(slot: Int?): Boolean =
            change(slot) { sim ->
                sim.copy(pausedAt = timer.now).takeIf { sim.pausedAt == null && store.failsAlways(sim, FAILURES) }
            }

        /** Uses again a SIM that stopped because of its failures. */
        suspend fun resume(slot: Int) {
            change(slot) { it.copy(pausedAt = null, resumedAt = timer.now) }
        }

        /** Lets the API use a SIM, or not. */
        suspend fun enable(
            slot: Int,
            enabled: Boolean,
        ) {
            change(slot) { it.copy(enabled = enabled) }
        }

        /** @param name empty to use the one of Android. */
        suspend fun rename(
            slot: Int,
            name: String,
        ) {
            change(slot) { it.copy(alias = name.trim().ifEmpty { null }) }
        }

        /** @return whether it changed. */
        private suspend fun change(
            slot: Int?,
            action: suspend (SimRecord) -> SimRecord?,
        ): Boolean =
            mutex.withLock {
                val changed = refresh().find { it.slot == slot }?.let { action(it) }
                changed?.let { store.save(listOf(it.checked().copy(updatedAt = timer.now))) }
                if (changed != null) edits.tryEmit(Unit)
                changed != null
            }

        /** Writes what changed in the phone since the last time. */
        private suspend fun refresh(): List<SimRecord> {
            val old = store.all()
            if (!cards.known) return emptyList()
            val present = cards.details().associateBy { it.slot }
            val slots = (old.map { it.slot } + present.keys).distinct().sorted()
            val current =
                slots.map { slot ->
                    val previous = old.find { it.slot == slot }
                    val details = present[slot]
                    (if (details == null) checkNotNull(previous).copy(present = false) else previous.with(details))
                        .checked()
                }
            store.save((current - old.toSet()).map { it.copy(updatedAt = timer.now) })
            return current
        }

        private fun SimRecord?.with(details: SimDetails): SimRecord {
            val base = this ?: SimRecord(details.slot, details.subscriptionId, details.name, updatedAt = timer.now)
            // With another SIM, the name that the user wrote and the failures of the previous one are not valid.
            val same = base.subscriptionId == details.subscriptionId
            return base.copy(
                subscriptionId = details.subscriptionId,
                name = details.name,
                alias = base.alias.takeIf { same },
                operator = details.operator,
                number = details.number,
                present = true,
                service = monitor.hasService(details.subscriptionId),
                pausedAt = base.pausedAt.takeIf { same },
                resumedAt = if (same) base.resumedAt else timer.now,
            )
        }

        private fun SimRecord.checked(): SimRecord =
            copy(unusableSince = if (usable) null else unusableSince ?: timer.now)

        internal companion object {
            /** How many messages in a row have to fail to stop using a SIM. */
            const val FAILURES = 3

            /** Without the permission to read the SIMs, there can be one, and only Android knows it. */
            val UNKNOWN = Senders(emptyList(), any = true)
        }
    }
