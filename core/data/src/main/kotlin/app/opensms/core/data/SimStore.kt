package app.opensms.core.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageStats
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.SimStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import javax.inject.Inject

/**
 * A SIM that OpenSMS has seen in the phone, and what the user chose for it.
 *
 * @property slot position in the phone, starting at 0. It identifies the SIM.
 * @property subscriptionId its last identifier in Android, which changes with another SIM.
 * @property name the one of Android.
 * @property alias the one that the user wrote.
 * @property present whether the SIM is in the phone.
 * @property service whether it has signal.
 * @property enabled whether the user lets the API use it.
 * @property pausedAt since when OpenSMS does not use it, because several messages in a row failed.
 * @property resumedAt the failures before this date do not count.
 * @property unusableSince since when it cannot send, for any reason, or `null` if it can.
 */
@Entity(tableName = "sim_cards")
data class SimRecord(
    @PrimaryKey val slot: Int,
    val subscriptionId: Int,
    val name: String,
    val alias: String? = null,
    val operator: String? = null,
    val number: String? = null,
    val present: Boolean = true,
    val service: Boolean = true,
    val enabled: Boolean = true,
    val pausedAt: Long? = null,
    val resumedAt: Long = 0,
    val unusableSince: Long? = null,
    val updatedAt: Long,
) {
    val status: SimStatus
        get() =
            when {
                !present -> SimStatus.ABSENT
                pausedAt != null -> SimStatus.PAUSED
                !service -> SimStatus.NO_SERVICE
                else -> SimStatus.AVAILABLE
            }

    /** Whether the API can use it now. */
    val usable: Boolean get() = enabled && status == SimStatus.AVAILABLE

    /** Without the number, so that an accidental log does not expose it. */
    override fun toString(): String = "SimRecord(slot=$slot, status=$status, enabled=$enabled)"
}

/**
 * A SIM and what it did with the messages of the API.
 *
 * @property lastUsedAt when it tried to send the last one, if any.
 */
class SimSummary(
    val sim: SimRecord,
    val stats: MessageStats,
    val lastUsedAt: Long?,
)

internal data class SlotCount(
    val slot: Int,
    val status: MessageStatus,
    val count: Int,
)

internal data class SlotUse(
    val slot: Int,
    val time: Long,
)

/** @property failure `null` if it did not fail. */
internal data class AttemptResult(
    val status: MessageStatus,
    val failure: FailureReason?,
)

@Dao
internal interface SimDao {
    @Query("SELECT * FROM sim_cards ORDER BY slot")
    fun observe(): Flow<List<SimRecord>>

    @Query("SELECT * FROM sim_cards ORDER BY slot")
    suspend fun all(): List<SimRecord>

    @Upsert
    suspend fun save(sims: List<SimRecord>)

    @Query(
        "SELECT COALESCE(simSlot, requestedSlot) AS slot, status, COUNT(*) AS count FROM messages " +
            "WHERE operationId IS NOT NULL AND COALESCE(simSlot, requestedSlot) IS NOT NULL GROUP BY 1, 2",
    )
    fun counts(): Flow<List<SlotCount>>

    @Query(
        "SELECT a.simSlot AS slot, MAX(a.startedAt) AS time FROM message_attempts a " +
            "JOIN messages m ON m.id = a.messageId " +
            "WHERE m.operationId IS NOT NULL AND a.simSlot IS NOT NULL GROUP BY a.simSlot",
    )
    fun uses(): Flow<List<SlotUse>>

    /** The results of the API with a SIM, from the newest to the oldest. */
    @Query(
        "SELECT a.status, a.failure FROM message_attempts a JOIN messages m ON m.id = a.messageId " +
            "WHERE m.operationId IS NOT NULL AND a.simSlot = :slot AND a.startedAt > :since " +
            "AND a.status NOT IN ('PROCESSING', 'SUBMITTED') ORDER BY a.startedAt DESC, a.id DESC LIMIT :limit",
    )
    suspend fun results(
        slot: Int,
        since: Long,
        limit: Int,
    ): List<AttemptResult>
}

/** The SIMs of the local database. */
class SimStore
    @Inject
    internal constructor(
        private val dao: SimDao,
    ) {
        /** It emits again after each change of a SIM or of its messages. */
        val summaries: Flow<List<SimSummary>> get() =
            combine(dao.observe(), dao.counts(), dao.uses()) { sims, counts, uses ->
                sims.map { sim ->
                    val own = counts.filter { it.slot == sim.slot }.associate { it.status to it.count }
                    SimSummary(sim, MessageStats(own), uses.find { it.slot == sim.slot }?.time)
                }
            }.conflate()

        suspend fun all(): List<SimRecord> = dao.all()

        suspend fun save(sims: List<SimRecord>) = dao.save(sims)

        /** @return whether the last [count] messages of the API with this SIM failed, and nobody knows why. */
        suspend fun failsAlways(
            sim: SimRecord,
            count: Int,
        ): Boolean {
            val last = dao.results(sim.slot, sim.resumedAt, count)
            return last.size == count && last.all { it.failure == FailureReason.UNSPECIFIED }
        }
    }
