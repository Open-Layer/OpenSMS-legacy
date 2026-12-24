package app.opensms.core.data

import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.flow.Flow

internal data class StatusCount(
    val status: MessageStatus,
    val count: Int,
)

internal data class OperationCount(
    val operationId: String,
    val status: MessageStatus,
    val count: Int,
    val updatedAt: Long,
)

/** @property number to whom it is, or `null` if the user deleted the message or wrote it on the phone. */
data class MessageEvent(
    @Embedded val event: EventRecord,
    val number: String?,
) {
    /** Without the number, so that an accidental log does not expose it. */
    override fun toString(): String = event.toString()
}

/** The requests of the API. The other modules use it through [Operations]. */
@Dao
@Suppress("TooManyFunctions", "LongParameterList") // Each condition of a query is a parameter.
internal interface OperationDao {
    @Insert
    suspend fun insert(operation: OperationRecord)

    @Insert
    suspend fun insert(messages: List<MessageRecord>)

    @Query(
        "INSERT INTO message_events (messageId, status, failure, simSlot, createdAt) " +
            "SELECT id, status, failure, simSlot, updatedAt FROM messages WHERE operationId = :id ORDER BY id",
    )
    suspend fun insertEvents(id: String)

    @Transaction
    suspend fun add(
        operation: OperationRecord,
        messages: List<MessageRecord>,
    ) {
        insert(operation)
        insert(messages)
        insertEvents(operation.id)
    }

    /** Each change adds an event, so this emits every time. */
    @Query("SELECT COALESCE(MAX(id), 0) FROM message_events")
    fun changes(): Flow<Long>

    @Query("SELECT * FROM operations WHERE id = :id")
    suspend fun find(id: String): OperationRecord?

    @Query("SELECT * FROM operations WHERE keyHash = :keyHash")
    suspend fun withKey(keyHash: String): OperationRecord?

    @Query(
        "SELECT * FROM operations WHERE (:reference IS NULL OR reference = :reference) " +
            "AND (:since IS NULL OR createdAt >= :since) AND (:before IS NULL OR createdAt < :before) " +
            "AND (:lastDate IS NULL OR createdAt < :lastDate OR (createdAt = :lastDate AND id < :lastId)) " +
            "ORDER BY createdAt DESC, id DESC LIMIT :limit",
    )
    suspend fun list(
        reference: String?,
        since: Long?,
        before: Long?,
        lastDate: Long?,
        lastId: String?,
        limit: Int,
    ): List<OperationRecord>

    @Query(
        "SELECT COUNT(*) FROM operations WHERE (:reference IS NULL OR reference = :reference) " +
            "AND (:since IS NULL OR createdAt >= :since) AND (:before IS NULL OR createdAt < :before)",
    )
    suspend fun count(
        reference: String?,
        since: Long?,
        before: Long?,
    ): Int

    /** @param ids one page of operations at most, because SQLite limits how many it accepts. */
    @Query(
        "SELECT operationId, status, COUNT(*) AS count, MAX(updatedAt) AS updatedAt FROM messages " +
            "WHERE operationId IN (:ids) GROUP BY operationId, status",
    )
    suspend fun stats(ids: Collection<String>): List<OperationCount>

    @Query("SELECT status, COUNT(*) AS count FROM messages WHERE operationId IS NOT NULL GROUP BY status")
    suspend fun stats(): List<StatusCount>

    @Query("$MESSAGES WHERE m.id = :id")
    suspend fun message(id: String): ApiMessage?

    /** The ones of the same request are in the order in which the client wrote them. */
    @Query(
        "$MESSAGES WHERE $CONDITIONS " +
            "AND (:lastDate IS NULL OR m.createdAt < :lastDate OR (m.createdAt = :lastDate AND m.id > :lastId)) " +
            "ORDER BY m.createdAt DESC, m.id LIMIT :limit",
    )
    suspend fun messages(
        operationId: String?,
        reference: String?,
        status: MessageStatus?,
        number: String?,
        slot: Int?,
        sentSince: Long?,
        sentBefore: Long?,
        lastDate: Long?,
        lastId: String?,
        limit: Int,
    ): List<ApiMessage>

    @Query("SELECT COUNT(*) FROM messages m JOIN operations o ON o.id = m.operationId WHERE $CONDITIONS")
    suspend fun countMessages(
        operationId: String?,
        reference: String?,
        status: MessageStatus?,
        number: String?,
        slot: Int?,
        sentSince: Long?,
        sentBefore: Long?,
    ): Int

    @Query(
        "SELECT e.*, m.number AS number FROM message_events e JOIN messages m ON m.id = e.messageId " +
            "WHERE m.operationId IS NOT NULL AND (NOT :onlyErrors OR e.failure IS NOT NULL) " +
            "ORDER BY e.id DESC LIMIT :limit",
    )
    fun events(
        onlyErrors: Boolean,
        limit: Int,
    ): Flow<List<MessageEvent>>

    @Query("SELECT * FROM message_attempts WHERE messageId = :messageId ORDER BY number")
    suspend fun attempts(messageId: String): List<AttemptRecord>

    @Query("UPDATE operations SET text = :text WHERE id = :id")
    suspend fun setText(
        id: String,
        text: String,
    )

    @Query("UPDATE operations SET keyHash = NULL, contentHash = NULL WHERE keyHash IS NOT NULL AND createdAt <= :time")
    suspend fun forgetKeys(time: Long)

    /**
     * The ones that did not finish stay, and also the ones that a webhook does not know yet. The time of the scheduled
     * ones starts at their date.
     */
    @Query(
        "DELETE FROM operations WHERE COALESCE(scheduledAt, createdAt) <= :time " +
            "AND NOT EXISTS (SELECT 1 FROM messages " +
            "WHERE operationId = operations.id AND status IN ('SCHEDULED', 'QUEUED', 'PROCESSING', 'SUBMITTED')) " +
            "AND NOT EXISTS (SELECT 1 FROM webhook_deliveries " +
            "WHERE operationId = operations.id AND nextAttemptAt IS NOT NULL)",
    )
    suspend fun deleteOperations(time: Long)

    /** Their content is still in the message store. */
    @Query(
        "DELETE FROM messages WHERE operationId IS NULL AND createdAt <= :time AND stored " +
            "AND status NOT IN ('SCHEDULED', 'QUEUED', 'PROCESSING', 'SUBMITTED')",
    )
    suspend fun deleteWrittenMessages(time: Long)

    private companion object {
        /** A request keeps its text for its other messages, but a deleted message must not show it. */
        const val MESSAGES =
            "SELECT m.*, CASE WHEN m.number IS NOT NULL THEN o.text END AS text, o.reference AS reference " +
                "FROM messages m JOIN operations o ON o.id = m.operationId"

        const val CONDITIONS =
            "(:operationId IS NULL OR m.operationId = :operationId) " +
                "AND (:reference IS NULL OR o.reference = :reference) " +
                "AND (:status IS NULL OR m.status = :status) " +
                "AND (:number IS NULL OR m.number = :number) " +
                "AND (:slot IS NULL OR COALESCE(m.simSlot, m.requestedSlot) = :slot) " +
                "AND (:sentSince IS NULL OR m.sentAt >= :sentSince) " +
                "AND (:sentBefore IS NULL OR m.sentAt < :sentBefore)"
    }
}
