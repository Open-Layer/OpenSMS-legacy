package app.opensms.core.data

import android.util.Log
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.OutgoingMessage
import app.opensms.core.model.SimCard
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/**
 * Outgoing messages. The text is in the message store, and their progress is in the local database.
 *
 * The local database is always written first. If the store cannot be written, [storePending] does it later.
 */
class OutgoingRepository
    @Inject
    internal constructor(
        private val dao: OutgoingDao,
        private val store: SmsStore,
    ) {
        /** @return whether the message is in the queue. */
        suspend fun add(
            accepted: AcceptedMessage,
            recipient: MessageAddress,
            text: String,
            sim: SimCard?,
        ): Boolean {
            val now = accepted.acceptedAt
            val smsId = guarded { store.addOutgoing(recipient, text, sim?.subscriptionId, now) } ?: return false
            dao.insert(
                OutgoingRecord(
                    id = accepted.id,
                    smsId = smsId,
                    simSlot = accepted.simSlot,
                    status = MessageStatus.QUEUED,
                    failure = null,
                    attempt = 0,
                    acceptedAt = now,
                    nextAttemptAt = now,
                    updatedAt = now,
                    stored = true,
                ),
                accepted,
            )
            return true
        }

        /** @return the recipient and the text of a message of the store, or `null` if it cannot be read. */
        suspend fun read(smsId: Long): Pair<MessageAddress, String>? = guarded { store.readOutgoing(smsId) }

        suspend fun find(id: String): OutgoingRecord? = dao.find(id)

        suspend fun withStatus(status: MessageStatus): List<OutgoingRecord> = dao.withStatus(status)

        /** @return the message to send, or `null` if it cannot be read. If the user deleted it, its record goes too. */
        suspend fun message(record: OutgoingRecord): OutgoingMessage? {
            val exists = guarded { store.exists(record.smsId) }
            if (exists == false) dao.delete(listOf(record.smsId))
            val stored = if (exists == true) guarded { store.readOutgoing(record.smsId) } else null
            return stored?.let { (recipient, text) -> OutgoingMessage(record.id, recipient, text, record.simSlot) }
        }

        suspend fun update(record: OutgoingRecord) {
            dao.update(record.copy(stored = false))
            if (tryStore(record) == true) dao.update(record.copy(stored = true))
        }

        /** Writes the statuses that could not be written before. Call it only while OpenSMS is the default app. */
        suspend fun storePending() {
            dao.notStored().forEach { record ->
                when (tryStore(record)) {
                    true -> dao.update(record.copy(stored = true))

                    // The user deleted the message.
                    false -> dao.delete(listOf(record.smsId))

                    null -> Unit
                }
            }
        }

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

        suspend fun save(part: OutgoingPart) = dao.save(part)

        suspend fun parts(record: OutgoingRecord): List<OutgoingPart> = dao.parts(record.id, record.attempt)

        /** @return `false` if the message is not in the store, or `null` if the store failed. */
        private suspend fun tryStore(record: OutgoingRecord): Boolean? =
            guarded { store.updateStatus(record.smsId, record.status, record.failure) }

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
    }
