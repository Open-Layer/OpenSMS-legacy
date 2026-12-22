package app.opensms.core.data

import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Who asked to send a message and when. It has neither the text nor the number, and it stays if the user deletes the
 * message, so that a client that repeats its request does not send it again.
 *
 * @property id the one of its [OutgoingRecord].
 * @property simSlot `null` if the app did not know which SIM Android was going to use.
 * @property parts how many SMS it uses.
 * @property client address of the client of the API, or `null` if the user wrote the message on the phone.
 * @property keyHash hash of the `Idempotency-Key`, while it is valid.
 * @property contentHash what the client asked for. Without the key of the client, nobody can use it to guess the text.
 */
@Entity(tableName = "accepted_message", indices = [Index("keyHash", unique = true), Index("acceptedAt")])
data class AcceptedMessage(
    @PrimaryKey val id: String,
    val simSlot: Int?,
    val parts: Int,
    val acceptedAt: Long,
    val client: String? = null,
    val keyHash: String? = null,
    val contentHash: String? = null,
)

/** @property status `null` if the user deleted the message. */
data class ApiActivity(
    @Embedded val message: AcceptedMessage,
    val status: MessageStatus?,
)

@Dao
internal interface AcceptedDao {
    @Query("SELECT * FROM accepted_message WHERE id = :id")
    suspend fun find(id: String): AcceptedMessage?

    @Query("SELECT * FROM accepted_message WHERE id IN (:ids)")
    suspend fun find(ids: Collection<String>): List<AcceptedMessage>

    @Query("SELECT * FROM accepted_message WHERE keyHash = :keyHash")
    suspend fun withKey(keyHash: String): AcceptedMessage?

    /** In the order in which they were accepted. */
    @Query("SELECT * FROM accepted_message WHERE simSlot IS :simSlot AND acceptedAt > :time ORDER BY acceptedAt")
    suspend fun ofSim(
        simSlot: Int?,
        time: Long,
    ): List<AcceptedMessage>

    /** In the order in which they were accepted. */
    @Query("SELECT * FROM accepted_message WHERE client IS NOT NULL AND acceptedAt > :time ORDER BY acceptedAt")
    suspend fun ofApi(time: Long): List<AcceptedMessage>

    @Query(
        "SELECT a.*, o.status AS status FROM accepted_message a LEFT JOIN outgoing_message o ON o.id = a.id " +
            "WHERE a.client IS NOT NULL ORDER BY a.acceptedAt DESC",
    )
    fun activity(): Flow<List<ApiActivity>>

    @Query("UPDATE accepted_message SET keyHash = NULL, contentHash = NULL WHERE acceptedAt <= :time")
    suspend fun forgetKeys(time: Long)

    @Query("DELETE FROM accepted_message WHERE acceptedAt <= :time")
    suspend fun delete(time: Long)
}

/** The messages that OpenSMS accepted, without their content. */
class AcceptedMessages
    @Inject
    internal constructor(
        private val dao: AcceptedDao,
    ) {
        suspend fun find(id: String): AcceptedMessage? = dao.find(id)

        /** @param ids one page of messages at most. */
        suspend fun find(ids: Collection<String>): List<AcceptedMessage> = dao.find(ids)

        suspend fun withKey(keyHash: String): AcceptedMessage? = dao.withKey(keyHash)

        /** The messages of the API, from the newest to the oldest. */
        val activity: Flow<List<ApiActivity>> get() = dao.activity()

        /** The messages of a SIM after [time], also the ones that the user wrote. */
        suspend fun ofSim(
            simSlot: Int?,
            time: Long,
        ): List<AcceptedMessage> = dao.ofSim(simSlot, time)

        /** The messages of the API after [time]. */
        suspend fun ofApi(time: Long): List<AcceptedMessage> = dao.ofApi(time)

        /** Deletes what is too old. See docs/adr/0010-persistence-and-data-protection.md. */
        suspend fun forgetOld(now: Long) {
            dao.forgetKeys(now - KEY_AGE)
            dao.delete(now - RECORD_AGE)
        }

        companion object {
            const val DAY = 24 * 60 * 60 * 1_000L
            const val KEY_AGE = DAY
            const val RECORD_AGE = 30 * DAY
        }
    }
