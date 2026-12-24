package app.opensms.core.data

import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import app.opensms.core.model.MessageStats
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * A request of the API, with one message for each person.
 *
 * @property text `null` if the user deleted its messages.
 * @property reference what the client wrote to recognize it.
 * @property simSlot `null` if any SIM can send it.
 * @property client address of the client of the API.
 * @property apiKeyId the key that it used. The first versions had only one.
 * @property keyHash hash of the `Idempotency-Key`, while it is valid.
 * @property contentHash what the client asked for, to know if another request with the same key is the same.
 * @property callbackUrl where the client wants to receive the events of its messages.
 * @property scheduledAt when the client wants to send its messages, if it is not immediately.
 * @property completedAt when all its messages had a result, if the webhooks already know it.
 */
@Entity(tableName = "operations", indices = [Index("keyHash", unique = true), Index("createdAt", "id")])
data class OperationRecord(
    @PrimaryKey val id: String,
    val text: String?,
    val reference: String? = null,
    val simSlot: Int? = null,
    val client: String,
    val apiKeyId: String? = null,
    val keyHash: String? = null,
    val contentHash: String? = null,
    val callbackUrl: String? = null,
    val scheduledAt: Long? = null,
    val completedAt: Long? = null,
    val createdAt: Long,
) {
    /** Without the text, so that an accidental log does not expose it. */
    override fun toString(): String = "OperationRecord(id=$id, createdAt=$createdAt)"
}

/** @property updatedAt when the status of one of its messages changed for the last time. */
class Operation(
    val record: OperationRecord,
    val stats: MessageStats,
    val updatedAt: Long,
)

/** A message of the API, with what its request says. */
data class ApiMessage(
    @Embedded val record: MessageRecord,
    val text: String?,
    val reference: String?,
) {
    /** Without the text, so that an accidental log does not expose it. */
    override fun toString(): String = record.toString()
}

/** A place in a list that is sorted by date. Two elements can have the same date. */
data class Position(
    val date: Long,
    val id: String,
)

/**
 * Which messages of the API to read. Without conditions, all of them.
 *
 * @property statuses the ones that a message can have.
 * @property number in the E.164 format.
 * @property sentSince the first date to include.
 * @property sentBefore the first date to exclude.
 */
data class MessageFilter(
    val operationId: String? = null,
    val reference: String? = null,
    val statuses: Set<MessageStatus> = MessageStatus.entries.toSet(),
    val number: String? = null,
    val slot: Int? = null,
    val sentSince: Long? = null,
    val sentBefore: Long? = null,
)

/**
 * Which operations to read. Without conditions, all of them.
 *
 * @property since the first date to include.
 * @property before the first date to exclude.
 */
data class OperationFilter(
    val reference: String? = null,
    val since: Long? = null,
    val before: Long? = null,
)

/** What the clients of the API sent, for the clients and for the screens. */
@Suppress("TooManyFunctions") // Each one is a different query.
class Operations
    @Inject
    internal constructor(
        private val dao: OperationDao,
        private val webhooks: WebhookStore,
    ) {
        /** It emits again after each change. */
        val changes: Flow<Unit> get() = dao.changes().map { }

        suspend fun find(id: String): Operation? = dao.find(id)?.let { listOf(it).withStats().single() }

        suspend fun withKey(keyHash: String): Operation? = dao.withKey(keyHash)?.let { listOf(it).withStats().single() }

        /** @return the operations after that position, from the newest to the oldest. */
        suspend fun list(
            filter: OperationFilter,
            after: Position?,
            limit: Int,
        ): List<Operation> =
            dao.list(filter.reference, filter.since, filter.before, after?.date, after?.id, limit).withStats()

        suspend fun count(filter: OperationFilter): Int = dao.count(filter.reference, filter.since, filter.before)

        suspend fun message(id: String): ApiMessage? = dao.message(id)

        /** @return the messages after that position, from the newest request to the oldest. */
        suspend fun messages(
            filter: MessageFilter,
            after: Position?,
            limit: Int,
        ): List<ApiMessage> =
            filter.run {
                dao.messages(
                    operationId,
                    reference,
                    statuses,
                    number,
                    slot,
                    sentSince,
                    sentBefore,
                    after?.date,
                    after?.id,
                    limit,
                )
            }

        suspend fun count(filter: MessageFilter): Int =
            filter.run { dao.countMessages(operationId, reference, statuses, number, slot, sentSince, sentBefore) }

        /** All the messages of the API. */
        suspend fun stats(): MessageStats = MessageStats(dao.stats().associate { it.status to it.count })

        /** @return what happened to the messages, from the newest to the oldest. */
        fun events(
            onlyErrors: Boolean,
            limit: Int,
        ): Flow<List<MessageEvent>> = dao.events(onlyErrors, limit)

        suspend fun attempts(messageId: String): List<AttemptRecord> = dao.attempts(messageId)

        /** @return whether the user authorized this address, so a request can receive its events there. */
        suspend fun allowsCallback(url: String): Boolean = webhooks.allows(url)

        /** After one day, a request with the same `Idempotency-Key` is a new one. */
        suspend fun forgetKeys(now: Long) = dao.forgetKeys(now - KEY_AGE)

        private suspend fun List<OperationRecord>.withStats(): List<Operation> {
            val counts =
                chunked(QUERY_SIZE)
                    .flatMap { page ->
                        dao.stats(page.map { it.id })
                    }.groupBy { it.operationId }
            return map { operation ->
                val own = counts[operation.id].orEmpty()
                Operation(
                    record = operation,
                    stats = MessageStats(own.associate { it.status to it.count }),
                    updatedAt = own.maxOfOrNull { it.updatedAt } ?: operation.createdAt,
                )
            }
        }

        companion object {
            const val DAY = 24 * 60 * 60 * 1_000L
            const val KEY_AGE = DAY

            /** SQLite limits how many values a query has. */
            private const val QUERY_SIZE = 500
        }
    }
