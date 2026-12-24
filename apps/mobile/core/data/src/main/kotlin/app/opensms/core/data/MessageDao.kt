package app.opensms.core.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import androidx.room3.Upsert
import app.opensms.core.model.MessageStatus

/** The queue. The other modules use it through [OutgoingRepository]. */
@Dao
@Suppress("TooManyFunctions") // They are the statements of the same tables.
internal interface MessageDao {
    @Insert
    suspend fun insert(messages: List<MessageRecord>)

    @Insert
    suspend fun insertEvents(events: List<EventRecord>)

    @Update
    suspend fun update(record: MessageRecord)

    @Insert
    suspend fun insert(attempt: AttemptRecord)

    @Transaction
    suspend fun add(messages: List<MessageRecord>) {
        insert(messages)
        insertEvents(messages.map { it.toEvent() })
    }

    /** Changes the status, and remembers it in the events. */
    @Transaction
    suspend fun changeStatus(record: MessageRecord) {
        update(record)
        insertEvents(listOf(record.toEvent()))
    }

    /** As [changeStatus], when the reason is the last attempt. */
    @Transaction
    suspend fun updateAttempt(record: MessageRecord) {
        changeStatus(record)
        updateAttempt(record.id, record.attempt, record.status, record.failure?.name, record.updatedAt)
    }

    /** As [changeStatus], for a new attempt. */
    @Transaction
    suspend fun startAttempt(
        record: MessageRecord,
        attempt: AttemptRecord,
    ) {
        changeStatus(record)
        insert(attempt)
    }

    /** While the message waits for another attempt, the last one did not work. */
    @Query(
        "UPDATE message_attempts SET status = CASE :status WHEN 'QUEUED' THEN 'FAILED' ELSE :status END, " +
            "failure = :failure, updatedAt = :time WHERE messageId = :messageId AND number = :number",
    )
    suspend fun updateAttempt(
        messageId: String,
        number: Int,
        status: MessageStatus,
        failure: String?,
        time: Long,
    )

    @Query("UPDATE messages SET stored = 1 WHERE id = :id AND status = :status")
    suspend fun setStored(
        id: String,
        status: MessageStatus,
    )

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun find(id: String): MessageRecord?

    /** @param smsIds one page of messages at most, because SQLite limits how many it accepts. */
    @Query("SELECT * FROM messages WHERE smsId IN (:smsIds)")
    suspend fun ofSms(smsIds: Collection<Long>): List<MessageRecord>

    @Query("SELECT * FROM messages WHERE status IN (:statuses) ORDER BY createdAt, id")
    suspend fun withStatus(statuses: Collection<MessageStatus>): List<MessageRecord>

    /**
     * The next message to send. The ones of a bulk request go after the others.
     *
     * @param any whether a SIM can send the ones of the API that do not ask for one.
     * @param slots the SIMs that can send the others.
     * @param anyBulk as [any], for the ones of a bulk request.
     * @param bulkSlots as [slots], for the ones of a bulk request.
     */
    @Query(
        "SELECT * FROM messages WHERE status = 'QUEUED' AND nextAttemptAt <= :time AND (operationId IS NULL OR " +
            "CASE WHEN bulk THEN (requestedSlot IS NULL AND :anyBulk) OR requestedSlot IN (:bulkSlots) " +
            "ELSE (requestedSlot IS NULL AND :any) OR requestedSlot IN (:slots) END) " +
            "ORDER BY bulk, nextAttemptAt, id LIMIT 1",
    )
    suspend fun nextDue(
        time: Long,
        any: Boolean,
        slots: List<Int>,
        anyBulk: Boolean,
        bulkSlots: List<Int>,
    ): MessageRecord?

    /** When the next queued message that a SIM can send has to be sent. */
    @Query(
        "SELECT MIN(nextAttemptAt) FROM messages WHERE status = 'QUEUED' AND " +
            "(operationId IS NULL OR (requestedSlot IS NULL AND :any) OR requestedSlot IN (:slots))",
    )
    suspend fun nextAttempt(
        any: Boolean,
        slots: List<Int>,
    ): Long?

    /** The ones that were waiting for their date. */
    @Query("SELECT * FROM messages WHERE status = 'SCHEDULED' AND nextAttemptAt <= :time")
    suspend fun scheduledUntil(time: Long): List<MessageRecord>

    @Transaction
    suspend fun queueScheduled(time: Long) =
        scheduledUntil(time).forEach { changeStatus(it.copy(status = MessageStatus.QUEUED, updatedAt = time)) }

    /** The next date of the ones that wait for one. */
    @Query("SELECT MIN(nextAttemptAt) FROM messages WHERE status = 'SCHEDULED'")
    suspend fun nextScheduled(): Long?

    /** Whether some message of the API has not been sent yet. */
    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE status = 'QUEUED' AND operationId IS NOT NULL)")
    suspend fun hasWaiting(): Boolean

    /** The messages of the API that should have been sent before a date, and still wait for this SIM. */
    @Query(
        "SELECT * FROM messages WHERE status = 'QUEUED' AND operationId IS NOT NULL AND nextAttemptAt <= :time " +
            "AND requestedSlot IS :slot",
    )
    suspend fun overdue(
        time: Long,
        slot: Int?,
    ): List<MessageRecord>

    /** When the oldest message without a result was handed to Android. */
    @Query("SELECT MIN(updatedAt) FROM messages WHERE status IN ('PROCESSING', 'SUBMITTED')")
    suspend fun oldestInProgress(): Long?

    @Query("SELECT * FROM messages WHERE NOT stored")
    suspend fun notStored(): List<MessageRecord>

    @Query("SELECT smsId FROM messages WHERE smsId IS NOT NULL")
    suspend fun smsIds(): List<Long>

    /** The messages of the versions that did not store the number. */
    @Query("SELECT * FROM messages WHERE operationId IS NOT NULL AND number IS NULL AND smsId IS NOT NULL")
    suspend fun withoutNumber(): List<MessageRecord>

    @Upsert
    suspend fun save(part: PartRecord)

    @Query("SELECT * FROM message_parts WHERE messageId = :messageId AND attempt = :attempt")
    suspend fun parts(
        messageId: String,
        attempt: Int,
    ): List<PartRecord>

    /** Forgets the content of messages that the user deleted. The ones that were waiting are not sent. */
    @Transaction
    suspend fun forget(
        smsIds: Collection<Long>,
        time: Long,
    ) {
        deleteWritten(smsIds)
        val waiting = ofSms(smsIds).filter { it.status.waiting }
        waiting.forEach { changeStatus(it.copy(status = MessageStatus.CANCELED, failure = null, updatedAt = time)) }
        forgetNumbers(smsIds)
        forgetTexts()
    }

    @Query("DELETE FROM messages WHERE smsId IN (:smsIds) AND operationId IS NULL")
    suspend fun deleteWritten(smsIds: Collection<Long>)

    @Query("UPDATE messages SET number = NULL, smsId = NULL, stored = 1 WHERE smsId IN (:smsIds)")
    suspend fun forgetNumbers(smsIds: Collection<Long>)

    /** The text of a request is not needed when the user deleted all its messages. */
    @Query(
        "UPDATE operations SET text = NULL WHERE text IS NOT NULL AND NOT EXISTS " +
            "(SELECT 1 FROM messages WHERE operationId = operations.id AND number IS NOT NULL)",
    )
    suspend fun forgetTexts()

    @Query("SELECT * FROM messages WHERE operationId = :operationId AND status IN ('SCHEDULED', 'QUEUED')")
    suspend fun waiting(operationId: String): List<MessageRecord>

    @Transaction
    suspend fun cancel(
        messages: List<MessageRecord>,
        time: Long,
    ) = messages.forEach {
        changeStatus(
            it.copy(
                status = MessageStatus.CANCELED,
                failure = null,
                updatedAt = time,
                // If there was an attempt, the message store has it.
                stored = it.smsId == null,
            ),
        )
    }
}

private fun MessageRecord.toEvent() =
    EventRecord(messageId = id, status = status, failure = failure, simSlot = simSlot, createdAt = updatedAt)
