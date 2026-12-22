package app.opensms.core.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import androidx.room3.Upsert
import app.opensms.core.model.MessageStatus

@Dao
internal interface OutgoingDao {
    /** Both or none. */
    @Insert
    suspend fun insert(
        record: OutgoingRecord,
        accepted: AcceptedMessage,
    )

    @Update
    suspend fun update(record: OutgoingRecord)

    @Query("SELECT * FROM outgoing_message WHERE id = :id")
    suspend fun find(id: String): OutgoingRecord?

    /** @param smsIds one page of messages at most, because SQLite limits how many it accepts. */
    @Query("SELECT * FROM outgoing_message WHERE smsId IN (:smsIds)")
    suspend fun ofSms(smsIds: Collection<Long>): List<OutgoingRecord>

    @Query("SELECT * FROM outgoing_message WHERE status = :status ORDER BY acceptedAt")
    suspend fun withStatus(status: MessageStatus): List<OutgoingRecord>

    @Query("SELECT * FROM outgoing_message WHERE NOT stored")
    suspend fun notStored(): List<OutgoingRecord>

    @Query("SELECT smsId FROM outgoing_message")
    suspend fun smsIds(): List<Long>

    @Query("DELETE FROM outgoing_message WHERE smsId IN (:smsIds)")
    suspend fun delete(smsIds: Collection<Long>)

    @Upsert
    suspend fun save(part: OutgoingPart)

    @Query("SELECT * FROM outgoing_part WHERE messageId = :messageId AND attempt = :attempt")
    suspend fun parts(
        messageId: String,
        attempt: Int,
    ): List<OutgoingPart>
}
