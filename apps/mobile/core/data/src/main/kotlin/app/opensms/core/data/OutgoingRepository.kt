package app.opensms.core.data

import android.util.Log
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.OutgoingMessage
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/**
 * The queue of outgoing messages, in the local database. The message store of Android has a copy of each one, for the
 * conversations.
 *
 * The local database is always written first. If the store cannot be written, [storePending] does it later.
 */
@Suppress("TooManyFunctions") // They are the steps of the same queue.
class OutgoingRepository
    @Inject
    internal constructor(
        private val dao: MessageDao,
        private val operations: OperationDao,
        private val store: SmsStore,
    ) {
        /**
         * Adds a message that the user wrote. Its conversation shows it immediately.
         *
         * @return whether the message is in the queue.
         */
        suspend fun add(
            message: MessageRecord,
            recipient: MessageAddress,
            text: String,
            subscriptionId: Int?,
        ): Boolean {
            val smsId = guarded { store.addOutgoing(recipient, text, subscriptionId, message.createdAt) }
            if (smsId != null) dao.add(listOf(message.copy(smsId = smsId)))
            return smsId != null
        }

        /** Adds a request of the API. All its messages are in the queue, or none. */
        suspend fun add(
            operation: OperationRecord,
            messages: List<MessageRecord>,
        ) = operations.add(operation, messages)

        /** @return the recipient and the text of a message of the store, or `null` if it cannot be read. */
        suspend fun read(smsId: Long): Pair<MessageAddress, String>? = guarded { store.readOutgoing(smsId) }

        suspend fun find(id: String): MessageRecord? = dao.find(id)

        suspend fun withStatus(vararg statuses: MessageStatus): List<MessageRecord> = dao.withStatus(statuses.asList())

        /** The messages of an operation that were not sent yet. */
        suspend fun waiting(operationId: String): List<MessageRecord> = dao.waiting(operationId)

        /**
         * The messages that the user wrote do not depend on these SIMs.
         *
         * @param ready the SIMs that can send the messages of the API.
         * @param free the ones that can send now the messages of a request with many people. They go after the others.
         */
        suspend fun nextDue(
            time: Long,
            ready: Senders,
            free: Senders,
        ): MessageRecord? = dao.nextDue(time, ready.any, ready.slots, free.any, free.slots)

        /** @return when the next queued message that these SIMs can send has to be sent, if any. */
        suspend fun nextAttempt(ready: Senders): Long? = dao.nextAttempt(ready.any, ready.slots)

        /** The scheduled messages whose date arrived can be sent. */
        suspend fun queueScheduled(time: Long) = dao.queueScheduled(time)

        /** @return the next date of the scheduled messages, if any. */
        suspend fun nextScheduled(): Long? = dao.nextScheduled()

        /** @return whether some message of the API can be sent, and has not been sent yet. */
        suspend fun hasWaiting(): Boolean = dao.hasWaiting()

        /**
         * @param slot the SIM that they ask for, or `null` for the ones that do not ask for any.
         * @return the messages of the API that wait since before that date.
         */
        suspend fun overdue(
            time: Long,
            slot: Int?,
        ): List<MessageRecord> = dao.overdue(time, slot)

        /** @return since when a message has no result, if any. */
        suspend fun oldestInProgress(): Long? = dao.oldestInProgress()

        /**
         * Prepares a message to be sent. The first time, a message of the API is also added to its conversation.
         *
         * @param subscriptionId the SIM that is going to send it, if known.
         * @return `null` if it is not possible now, or if the user deleted the message.
         */
        suspend fun prepare(
            record: MessageRecord,
            subscriptionId: Int?,
            time: Long,
        ): Prepared? {
            val smsId = record.smsId
            return when {
                smsId == null -> addToStore(record, subscriptionId, time)
                guarded { store.exists(smsId) } == false -> null.also { forget(listOf(smsId), time) }
                else -> read(smsId)?.let { (recipient, text) -> record.prepared(recipient, text) }
            }
        }

        private suspend fun addToStore(
            record: MessageRecord,
            subscriptionId: Int?,
            time: Long,
        ): Prepared? {
            val recipient = record.number?.let(::MessageAddress)
            val text = record.operationId?.let { operations.find(it) }?.text
            if (recipient == null || text == null) return null
            val smsId = guarded { store.addOutgoing(recipient, text, subscriptionId, time) }
            return smsId?.let { record.copy(smsId = it).prepared(recipient, text) }
        }

        private fun MessageRecord.prepared(
            recipient: MessageAddress,
            text: String,
        ) = Prepared(this, OutgoingMessage(id, recipient, text, simSlot))

        /** Writes the status before sending the message, so that it is not sent twice if the app stops. */
        suspend fun start(
            record: MessageRecord,
            attemptId: String,
        ) {
            val attempt =
                AttemptRecord(
                    id = attemptId,
                    messageId = record.id,
                    number = record.attempt,
                    simSlot = record.simSlot,
                    status = record.status,
                    startedAt = record.updatedAt,
                )
            dao.startAttempt(record.copy(stored = false), attempt)
            copyToStore(record)
        }

        /** Writes what happened with the last attempt. */
        suspend fun update(record: MessageRecord) {
            dao.updateAttempt(record.copy(stored = false))
            copyToStore(record)
        }

        /** Writes a change that has nothing to do with the last attempt. */
        suspend fun changeStatus(record: MessageRecord) {
            dao.changeStatus(record.copy(stored = false))
            copyToStore(record)
        }

        /** Tries later, without counting an attempt. */
        suspend fun postpone(
            record: MessageRecord,
            time: Long,
        ) = dao.update(record.copy(nextAttemptAt = time))

        suspend fun cancel(
            messages: List<MessageRecord>,
            time: Long,
        ) {
            dao.cancel(messages, time)
            storePending(time)
        }

        /** Writes the statuses that could not be written before. Call it only while OpenSMS is the default app. */
        suspend fun storePending(time: Long) =
            dao.notStored().forEach { record ->
                // Then, the user deleted the message. An app that is not the default one gets the same answer.
                if (copyToStore(record) == false) forget(listOfNotNull(record.smsId), time)
            }

        /** @return `false` if the message is not in the store, or `null` if the store failed. */
        private suspend fun copyToStore(record: MessageRecord): Boolean? {
            val smsId = record.smsId
            val written =
                smsId == null || guarded { store.updateStatus(smsId, record.status, record.failure) } ?: return null
            if (written) dao.setStored(record.id, record.status)
            return written
        }

        internal suspend fun forget(
            smsIds: List<Long>,
            time: Long,
        ) = smsIds.chunked(MAX_SQL_VARIABLES).forEach { dao.forget(it, time) }

        /**
         * Closes the messages of the store that nobody is going to send, for example those of another app.
         *
         * @return whether it finished.
         */
        suspend fun closeAbandoned(): Boolean {
            val known = dao.smsIds().toSet()
            return guarded {
                (store.unfinished() - known).forEach { (smsId, status) ->
                    if (status == MessageStatus.QUEUED) {
                        store.updateStatus(smsId, MessageStatus.FAILED, FailureReason.UNSPECIFIED)
                    } else {
                        store.updateStatus(smsId, MessageStatus.UNKNOWN, null)
                    }
                }
            } != null
        }

        /** The first versions only had the number and the text in the message store. */
        suspend fun completeOld() =
            dao.withoutNumber().forEach { record ->
                val (recipient, text) = record.smsId?.let { read(it) } ?: return@forEach
                dao.update(record.copy(number = recipient.value))
                operations.setText(checkNotNull(record.operationId), text)
            }

        suspend fun save(part: PartRecord) = dao.save(part)

        suspend fun parts(record: MessageRecord): List<PartRecord> = dao.parts(record.id, record.attempt)

        /** @return `null` if the store failed. */
        @Suppress("TooGenericExceptionCaught") // The store runs in another process and can fail in many ways.
        private suspend fun <T> guarded(block: suspend () -> T): T? =
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                // The message of the exception could contain data of the SMS.
                Log.w("OpenSMS", "The message store failed: ${e.javaClass.simpleName}")
                null
            }

        private companion object {
            /** SQLite accepts 999 in Android 10. */
            const val MAX_SQL_VARIABLES = 500
        }
    }

/**
 * The SIMs that can send messages of the API.
 *
 * @property any whether the messages that do not ask for a SIM can be sent.
 */
data class Senders(
    val slots: List<Int>,
    val any: Boolean = slots.isNotEmpty(),
) {
    companion object {
        val NONE = Senders(emptyList())
    }
}

/** A message that is in its conversation, with what Android needs to send it. */
class Prepared(
    val record: MessageRecord,
    val message: OutgoingMessage,
)
