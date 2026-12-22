package app.opensms.core.messaging

import android.util.Log
import app.opensms.core.data.AcceptedMessage
import app.opensms.core.data.OutgoingPart
import app.opensms.core.data.OutgoingRecord
import app.opensms.core.data.OutgoingRepository
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.SimCard
import app.opensms.core.telephony.Handover
import app.opensms.core.telephony.MessageTransport
import app.opensms.core.telephony.SendReport
import app.opensms.core.telephony.SendReport.Outcome
import app.opensms.core.telephony.SendReportHandler
import app.opensms.core.telephony.SmsRole
import app.opensms.core.telephony.SmsRoleStatus
import app.opensms.core.telephony.countSmsParts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends every message, one by one, and keeps their status after restarts.
 *
 * It never sends a message again if the first attempt could have reached the network. See
 * docs/adr/0008-outbound-queue-and-delivery-status.md.
 */
@Singleton
class SendQueue
    @Inject
    internal constructor(
        private val messages: OutgoingRepository,
        private val transport: MessageTransport,
        private val role: SmsRole,
        private val alarm: QueueAlarm,
        private val clock: Clock,
    ) : SendReportHandler {
        private val mutex = Mutex()
        private var abandonedClosed = false

        /** Continues the work of the previous run, and reacts when OpenSMS stops being the default app. */
        fun start(scope: CoroutineScope) {
            scope.launch { process() }
            scope.launch { role.changes.collect { process() } }
        }

        /**
         * Stores the message and sends it.
         *
         * @param origin the request of the API, or `null` if the user wrote the message on the phone.
         * @return the identifier of the message, or `null` if OpenSMS is not the default app.
         */
        suspend fun enqueue(
            recipient: MessageAddress,
            text: String,
            sim: SimCard?,
            origin: ApiOrigin? = null,
        ): String? {
            val accepted =
                AcceptedMessage(
                    id = UUID.randomUUID().toString(),
                    simSlot = sim?.slot,
                    parts = countSmsParts(text),
                    acceptedAt = clock.millis(),
                    client = origin?.client,
                    keyHash = origin?.keyHash,
                    contentHash = origin?.contentHash,
                )
            val added =
                exclusively {
                    val held = role.status == SmsRoleStatus.HELD
                    (held && messages.add(accepted, recipient, text, sim)).also { if (it) advance() }
                }
            return accepted.id.takeIf { added }
        }

        /** Sends what is due, and decides when to continue. */
        suspend fun process() = exclusively { advance() }

        private suspend fun advance() {
            closeExpired()
            if (role.status == SmsRoleStatus.HELD) {
                abandonedClosed = abandonedClosed || messages.closeAbandoned()
                val queued = messages.withStatus(MessageStatus.QUEUED)
                queued.filter { it.nextAttemptAt <= clock.millis() }.forEach { send(it) }
                messages.storePending()
            } else {
                messages.withStatus(MessageStatus.QUEUED).forEach { fail(it, FailureReason.ROLE_LOST) }
            }
            schedule()
        }

        override suspend fun onReport(report: SendReport) =
            exclusively {
                val record = messages.find(report.messageId)
                if (record != null && record.attempt == report.attempt && record.status in WAITING_FOR_REPORTS) {
                    save(report, record)
                    when (val result = messages.parts(record).result(report.parts)) {
                        null -> Unit
                        Outcome.Sent -> update(record, MessageStatus.SENT)
                        Outcome.Delivered -> update(record, MessageStatus.DELIVERED)
                        is Outcome.Failed -> onFailure(record, result.reason)
                    }
                    schedule()
                }
            }

        @Suppress("TooGenericExceptionCaught") // After an unexpected error, nobody knows if the message was sent.
        private suspend fun send(queued: OutgoingRecord) {
            val message = messages.message(queued) ?: return
            // It is stored before sending. If the app stops here, the message is not sent again.
            val record = queued.copy(attempt = queued.attempt + 1)
            update(record, MessageStatus.SENDING)
            try {
                val handover = transport.send(message, record.attempt)
                if (handover is Handover.Rejected) {
                    onFailure(
                        record.copy(status = MessageStatus.SENDING),
                        handover.reason,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                Log.e(TAG, "Unexpected error while sending: ${e.javaClass.simpleName}")
            }
        }

        private suspend fun save(
            report: SendReport,
            record: OutgoingRecord,
        ) {
            val part =
                messages.parts(record).find { it.part == report.part }
                    ?: OutgoingPart(record.id, record.attempt, report.part)
            messages.save(
                when (val outcome = report.outcome) {
                    Outcome.Sent -> part.copy(sent = true, failure = null)
                    Outcome.Delivered -> part.copy(sent = true, delivered = true, failure = null)
                    is Outcome.Failed -> part.copy(failure = outcome.reason)
                },
            )
        }

        /** A late failure of a message with an unknown result is not retried: the user could have sent it again. */
        private suspend fun onFailure(
            record: OutgoingRecord,
            reason: FailureReason,
        ) {
            val next = RETRY_MINUTES.getOrNull(record.attempt - 1)?.let { clock.millis() + it * MINUTE }
            val inTime = next != null && next <= record.acceptedAt + MAX_AGE
            if (reason.temporary && inTime && record.status == MessageStatus.SENDING) {
                update(record.copy(nextAttemptAt = next), MessageStatus.QUEUED, reason)
            } else {
                fail(record, reason)
            }
        }

        private suspend fun fail(
            record: OutgoingRecord,
            reason: FailureReason,
        ) = update(record, MessageStatus.FAILED, reason)

        private suspend fun update(
            record: OutgoingRecord,
            status: MessageStatus,
            failure: FailureReason? = null,
        ) = messages.update(record.copy(status = status, failure = failure, updatedAt = clock.millis()))

        private suspend fun closeExpired() {
            messages
                .withStatus(MessageStatus.SENDING)
                .filter { it.updatedAt + REPORT_TIMEOUT <= clock.millis() }
                .forEach { update(it, MessageStatus.UNKNOWN) }
        }

        private suspend fun schedule() {
            val retries = messages.withStatus(MessageStatus.QUEUED).map { it.nextAttemptAt }
            val timeouts = messages.withStatus(MessageStatus.SENDING).map { it.updatedAt + REPORT_TIMEOUT }
            // A message can still be due if the store failed, so the alarm is never immediate.
            alarm.set((retries + timeouts).minOrNull()?.coerceAtLeast(clock.millis() + MINUTE))
        }

        /** Closing a screen must not interrupt a message that is being sent. */
        private suspend fun <T> exclusively(block: suspend () -> T): T =
            withContext(NonCancellable) { mutex.withLock { block() } }

        internal companion object {
            private const val TAG = "OpenSMS"
            const val MINUTE = 60_000L

            /** Time between the 5 attempts. */
            val RETRY_MINUTES = listOf(1, 5, 15, 30)
            const val MAX_AGE = 60 * MINUTE

            /** Android reports the result in seconds, unless the phone restarts. */
            const val REPORT_TIMEOUT = 5 * MINUTE

            private val WAITING_FOR_REPORTS =
                setOf(MessageStatus.SENDING, MessageStatus.SENT, MessageStatus.UNKNOWN)
        }
    }
