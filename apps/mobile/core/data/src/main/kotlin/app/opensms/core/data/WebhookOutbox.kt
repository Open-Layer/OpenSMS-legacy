package app.opensms.core.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import androidx.room3.Upsert
import app.opensms.core.model.WebhookEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import javax.inject.Inject

@Dao
@Suppress("TooManyFunctions") // They are the statements of the same table.
internal interface DeliveryDao {
    /** Each change adds an event, so this emits every time. */
    @Query("SELECT COALESCE(MAX(id), 0) FROM message_events")
    fun changes(): Flow<Long>

    @Query("SELECT COALESCE(MAX(id), 0) FROM message_events")
    suspend fun lastChange(): Long

    @Query("SELECT COALESCE(MAX(lastChange), 0) FROM webhook_position")
    suspend fun position(): Long

    @Upsert
    suspend fun save(position: PositionRecord)

    @Query(
        "SELECT e.id, e.status, e.createdAt, o.id AS operationId, o.callbackUrl FROM message_events e " +
            "JOIN messages m ON m.id = e.messageId JOIN operations o ON o.id = m.operationId " +
            "WHERE e.id > :position ORDER BY e.id",
    )
    suspend fun changesAfter(position: Long): List<Change>

    /** The user asked to try again, so the operation will finish again. */
    @Query("UPDATE operations SET completedAt = NULL WHERE id = :id AND completedAt IS NOT NULL")
    suspend fun reopen(id: String)

    /** @return `1` if it finished now, or `0` if it did not finish or if it was already known. */
    @Query(
        "UPDATE operations SET completedAt = :time WHERE id = :id AND completedAt IS NULL AND NOT EXISTS (" +
            "SELECT 1 FROM messages WHERE operationId = :id " +
            "AND status IN ('SCHEDULED', 'QUEUED', 'PROCESSING', 'SUBMITTED'))",
    )
    suspend fun complete(
        id: String,
        time: Long,
    ): Int

    @Insert
    suspend fun insert(deliveries: List<DeliveryRecord>)

    @Update
    suspend fun update(delivery: DeliveryRecord)

    /**
     * Turns the new changes into deliveries. If the app stops in the middle, it starts again from the same place.
     *
     * @param create for each event of an operation.
     */
    @Transaction
    suspend fun collect(create: (Change, WebhookEvent) -> List<DeliveryRecord>) {
        val all = changesAfter(position())
        insert(all.flatMap { change -> WebhookEvent.of(change.status)?.let { create(change, it) }.orEmpty() })
        all.groupBy { it.operationId }.forEach { (id, changes) ->
            if (changes.any { it.status.waiting }) reopen(id)
            val end = changes.last()
            if (complete(id, end.createdAt) > 0) insert(create(end, WebhookEvent.COMPLETED))
        }
        save(PositionRecord(lastChange = lastChange()))
    }

    /** When to send the next one of this webhook, if any. */
    @Query("SELECT MIN(nextAttemptAt) FROM webhook_deliveries WHERE webhookId = :webhookId")
    fun nextAttempt(webhookId: String): Flow<Long?>

    @Query(
        "SELECT d.*, e.messageId, e.status, e.failure, COALESCE(e.simSlot, m.requestedSlot) AS slot, m.number, " +
            "o.reference FROM webhook_deliveries d LEFT JOIN message_events e ON e.id = d.changeId " +
            "LEFT JOIN messages m ON m.id = e.messageId LEFT JOIN operations o ON o.id = d.operationId " +
            "WHERE d.webhookId = :webhookId AND d.nextAttemptAt <= :time ORDER BY d.nextAttemptAt, d.id LIMIT 1",
    )
    suspend fun next(
        webhookId: String,
        time: Long,
    ): PendingDelivery?

    @Query("SELECT * FROM webhook_deliveries ORDER BY id DESC LIMIT :limit")
    fun list(limit: Int): Flow<List<DeliveryRecord>>

    @Query(
        "SELECT webhookId, SUM(nextAttemptAt IS NOT NULL) AS waiting, " +
            "SUM(nextAttemptAt IS NULL AND problem IS NOT NULL) AS failed, " +
            "MAX(CASE WHEN nextAttemptAt IS NULL AND problem IS NULL THEN updatedAt END) AS lastDelivery " +
            "FROM webhook_deliveries GROUP BY webhookId",
    )
    fun summaries(): Flow<List<WebhookSummary>>

    @Query("DELETE FROM webhook_deliveries WHERE createdAt < :time")
    suspend fun deleteBefore(time: Long)
}

/** The events that the systems of the user have to receive. They stay here until each one receives them. */
class WebhookOutbox
    @Inject
    internal constructor(
        private val dao: DeliveryDao,
        private val webhooks: WebhookDao,
    ) {
        /** How each webhook is doing, only with the deliveries that are still in the log. */
        val summaries: Flow<List<WebhookSummary>> get() = dao.summaries()

        /** @return the deliveries, from the newest to the oldest. */
        fun deliveries(limit: Int): Flow<List<DeliveryRecord>> = dao.list(limit)

        /**
         * Prepares the events of the changes of the messages until it is cancelled.
         *
         * @param newId for each event.
         */
        suspend fun collect(newId: () -> String) = dao.changes().conflate().collect { collectOnce(newId) }

        internal suspend fun collectOnce(newId: () -> String) {
            val all = webhooks.all().first()
            dao.collect { change, event ->
                // The one that the request asked for receives the events there, and not also in its own address.
                val chosen = change.callbackUrl?.let { all.covering(it) }
                val eventId = newId()
                all
                    .filter { it.enabled && event in it.chosen && it.createdAt <= change.createdAt }
                    .filter { it.always || it == chosen }
                    .map {
                        DeliveryRecord(
                            webhookId = it.id,
                            eventId = eventId,
                            event = event,
                            operationId = change.operationId,
                            changeId = change.id.takeIf { event != WebhookEvent.COMPLETED },
                            url = change.callbackUrl.takeIf { _ -> it == chosen },
                            createdAt = change.createdAt,
                        )
                    }
            }
        }

        /** It emits again after each change. It is `null` while there is nothing to send. */
        fun nextAttempt(webhookId: String): Flow<Long?> = dao.nextAttempt(webhookId).distinctUntilChanged()

        /** @return what this webhook has to receive now, if anything. */
        suspend fun next(
            webhookId: String,
            now: Long,
        ): PendingDelivery? = dao.next(webhookId, now)

        suspend fun update(delivery: DeliveryRecord) = dao.update(delivery)
    }
