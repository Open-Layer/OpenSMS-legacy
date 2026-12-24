package app.opensms.core.messaging

import android.util.Log
import app.opensms.core.data.MessageRecord
import app.opensms.core.data.OperationRecord
import app.opensms.core.data.OutgoingRepository
import app.opensms.core.data.PartRecord
import app.opensms.core.data.Prepared
import app.opensms.core.data.Senders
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends every message, one by one, and keeps their status after restarts.
 *
 * It never sends a message again by itself if the first attempt could have reached the network. See
 * docs/adr/0008-outbound-queue-and-delivery-status.md and docs/adr/0020-operations-and-bulk-sending.md.
 */
@Singleton
@Suppress("TooManyFunctions") // All of them need the same lock.
class SendQueue
    @Inject
    internal constructor(
        private val messages: OutgoingRepository,
        private val transport: MessageTransport,
        private val role: SmsRole,
        private val pool: SimPool,
        private val settings: SendingSettings,
        private val timer: QueueTimer,
    ) : SendReportHandler {
        private val mutex = Mutex()
        private val serving = Mutex()
        private val wakeUps = Channel<Unit>(Channel.CONFLATED)
        private var prepared = false

        /** The messages of the API wait while it is off. */
        @Volatile
        internal var apiOpen = false

        private val allowed: Boolean get() = role.status == SmsRoleStatus.HELD

        /** Continues the work of the previous run, and reacts when OpenSMS stops being the default app. */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun start(scope: CoroutineScope) {
            scope.launch { process() }
            scope.launch { role.changes.collect { process() } }
            scope.launch {
                // OpenSMS can read the SIMs only while it is the default app.
                role.changes
                    .map { }
                    .onStart { emit(Unit) }
                    .flatMapLatest { pool.changes }
                    .conflate()
                    .collect {
                        // Also while the API is off, because the user can see them.
                        pool.all()
                        process()
                    }
            }
        }

        /**
         * Stores a message that the user wrote and sends it.
         *
         * @return the identifier of the message, or `null` if OpenSMS is not the default app.
         */
        suspend fun enqueue(
            recipient: MessageAddress,
            text: String,
            sim: SimCard?,
        ): String? {
            val message =
                MessageRecord(
                    id = Identifier.MESSAGE.create(),
                    requestedSlot = sim?.slot,
                    segments = countSmsParts(text),
                    createdAt = timer.now,
                )
            val added =
                exclusively {
                    (allowed && messages.add(message, recipient, text, sim?.subscriptionId)).also { if (it) advance() }
                }
            return message.id.takeIf { added }
        }

        /**
         * Stores a request of the API. [serve] sends its messages.
         *
         * @return `false` if OpenSMS is not the default app.
         */
        internal suspend fun enqueue(
            operation: OperationRecord,
            messages: List<MessageRecord>,
        ): Boolean {
            if (!allowed) return false
            this.messages.add(operation, messages)
            wakeUp()
            return true
        }

        /** Sends the messages of the API until it is cancelled. If the API restarts, the previous call ends first. */
        internal suspend fun serve(): Unit =
            serving.withLock {
                apiOpen = true
                try {
                    while (true) {
                        val pause = step()?.also(timer::keepAwake)
                        // If the phone sleeps, the alarm covers the other waits.
                        val scheduled = messages.nextScheduled()?.minus(timer.now)
                        val wait = listOfNotNull(pause, scheduled).minOrNull()
                        if (wait == null) {
                            wakeUps.receive()
                        } else {
                            withTimeoutOrNull(wait.coerceAtLeast(SHORTEST_WAIT)) { wakeUps.receive() }
                        }
                    }
                } finally {
                    apiOpen = false
                }
            }

        /**
         * Sends what is due.
         *
         * @return how long the next message of a request with many people has to wait, or `null` if there is none.
         */
        internal suspend fun step(): Long? =
            exclusively {
                advance()
                val ready = pool.ready()
                val pending = messages.nextDue(timer.now, ready, free = ready) != null
                pool.turns
                    .shortestPause(ready)
                    .coerceAtLeast(SHORTEST_WAIT)
                    .takeIf { pending }
            }

        /** Sends what is due, and decides when to continue. */
        suspend fun process() {
            exclusively { advance() }
            wakeUps.trySend(Unit)
        }

        /** @return whether the message had not been sent yet. */
        internal suspend fun cancel(id: String): Boolean =
            cancelAll { listOfNotNull(messages.find(id)?.takeIf { it.status.waiting }) }

        /** @return whether some message of the operation had not been sent yet. */
        internal suspend fun cancelOperation(id: String): Boolean = cancelAll { messages.waiting(id) }

        private suspend fun cancelAll(find: suspend () -> List<MessageRecord>): Boolean =
            exclusively {
                val waiting = find()
                messages.cancel(waiting, timer.now)
                waiting.isNotEmpty()
            }

        /**
         * Sends a message of the API again, because the user or the client asked for it.
         *
         * @return `false` if it could have arrived, or if the user deleted it.
         */
        internal suspend fun retry(id: String): Boolean {
            val restarted =
                exclusively {
                    val record = messages.find(id)?.takeIf { it.status.retryable && it.number != null }
                    record?.let { messages.changeStatus(it.restarted(timer.now)) } != null
                }
            if (restarted) wakeUp()
            return restarted
        }

        private fun wakeUp() {
            // The phone could sleep before the message is sent.
            timer.keepAwake(0)
            wakeUps.trySend(Unit)
        }

        private suspend fun advance() {
            closeExpired()
            messages.queueScheduled(timer.now)
            if (allowed) {
                prepareOnce()
                messages.storePending(timer.now)
                do {
                    val ready = if (apiOpen) pool.ready() else Senders.NONE
                    val free = pool.turns.free(ready)
                    val next = messages.nextDue(timer.now, ready, free)
                    next?.let { send(it, pool.slotFor(it, if (it.bulk) free else ready)) }
                } while (next != null)
                if (apiOpen) closeOverdue()
            } else {
                messages.withStatus(MessageStatus.QUEUED).forEach {
                    messages.changeStatus(it.with(MessageStatus.FAILED, timer.now, FailureReason.ROLE_LOST))
                }
            }
            schedule()
        }

        private suspend fun prepareOnce() {
            if (prepared) return
            messages.completeOld()
            prepared = messages.closeAbandoned()
        }

        /** A SIM can be without signal, turned off or without credit for days. Its messages do not wait forever. */
        private suspend fun closeOverdue() {
            val limit = timer.now - settings.read().simWait * HOUR
            pool.stoppedSince(limit).flatMap { messages.overdue(limit, it) }.forEach {
                messages.changeStatus(it.with(MessageStatus.FAILED, timer.now, FailureReason.SIM_UNAVAILABLE))
            }
        }

        override suspend fun onReport(report: SendReport) =
            exclusively {
                val record = messages.find(report.messageId)
                if (record != null && record.attempt == report.attempt && record.status in WAITING_FOR_REPORTS) {
                    save(report, record)
                    when (val result = messages.parts(record).result(report.parts)) {
                        null -> Unit
                        Outcome.Sent -> finish(record, MessageStatus.SENT)
                        Outcome.Delivered -> finish(record, MessageStatus.DELIVERED)
                        Outcome.Undelivered -> finish(record, MessageStatus.UNDELIVERED, FailureReason.NOT_DELIVERED)
                        is Outcome.Failed -> onFailure(record, result.reason)
                    }
                    schedule()
                }
            }

        private suspend fun send(
            queued: MessageRecord,
            slot: Int?,
        ) {
            if (queued.bulk) pool.turns.pause(slot, queued.segments * settings.read().interval * SECOND)
            val ready = messages.prepare(queued.copy(simSlot = slot), pool.subscriptionId(slot), timer.now)
            if (ready == null) {
                // If the message is still there, the message store failed.
                val waiting = messages.find(queued.id)?.takeIf { it.status == MessageStatus.QUEUED }
                waiting?.let { messages.postpone(it, timer.now + MINUTE) }
            } else {
                send(ready)
            }
        }

        @Suppress("TooGenericExceptionCaught") // After an unexpected error, nobody knows if the message was sent.
        private suspend fun send(ready: Prepared) {
            // It is stored before sending. If the app stops here, the message is not sent again.
            val attempt = ready.record.attempt + 1
            val record = ready.record.copy(attempt = attempt).with(MessageStatus.PROCESSING, timer.now)
            messages.start(record, Identifier.ATTEMPT.create())
            try {
                when (val handover = transport.send(ready.message, attempt)) {
                    Handover.Accepted -> messages.update(record.with(MessageStatus.SUBMITTED, timer.now))
                    is Handover.Rejected -> onFailure(record, handover.reason)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                Log.e(TAG, "Unexpected error while sending: ${e.javaClass.simpleName}")
            }
        }

        private suspend fun save(
            report: SendReport,
            record: MessageRecord,
        ) {
            val part =
                messages.parts(record).find { it.part == report.part }
                    ?: PartRecord(record.id, record.attempt, report.part)
            messages.save(part.with(report.outcome))
        }

        /** A late failure of a message with an unknown result is not retried: the user could have sent it again. */
        private suspend fun onFailure(
            record: MessageRecord,
            reason: FailureReason,
        ) {
            val next = if (record.status.inProgress) record.nextAttempt(settings.read(), timer.now) else null
            if (reason.temporary && next != null) {
                messages.update(record.with(MessageStatus.QUEUED, timer.now, reason).copy(nextAttemptAt = next))
            } else {
                finish(record, MessageStatus.FAILED, reason)
            }
        }

        private suspend fun finish(
            record: MessageRecord,
            status: MessageStatus,
            failure: FailureReason? = null,
        ) {
            // Each part of a long message can confirm the same.
            if (record.status == status) return
            messages.update(record.with(status, timer.now, failure))
            val ofApi = record.operationId != null
            if (ofApi && failure == FailureReason.UNSPECIFIED &&
                pool.stopIfFailing(record.simSlot)
            ) {
                wakeUps.trySend(Unit)
            }
        }

        private suspend fun closeExpired() {
            messages
                .withStatus(MessageStatus.PROCESSING, MessageStatus.SUBMITTED)
                .filter { it.updatedAt + REPORT_TIMEOUT <= timer.now }
                .forEach { finish(it, MessageStatus.UNKNOWN) }
        }

        private suspend fun schedule() {
            val ready = if (apiOpen) pool.ready() else Senders.NONE
            val times =
                listOfNotNull(
                    messages.nextAttempt(ready),
                    messages.oldestInProgress()?.plus(REPORT_TIMEOUT),
                    // The phone says when a SIM is ready, but the time that they can wait also ends.
                    if (apiOpen && messages.hasWaiting()) timer.now + SIM_CHECK else null,
                )
            // A message can still be due if the store failed, so the alarm is never immediate.
            val next = times.minOrNull()?.coerceAtLeast(timer.now + MINUTE)
            val scheduled = messages.nextScheduled()
            if (scheduled != null && (next == null || scheduled <= next)) {
                timer.setAlarm(scheduled, exact = true)
            } else {
                timer.setAlarm(next)
            }
        }

        /** Closing a screen must not interrupt a message that is being sent. */
        private suspend fun <T> exclusively(block: suspend () -> T): T =
            withContext(NonCancellable) { mutex.withLock { block() } }

        internal companion object {
            private const val TAG = "OpenSMS"
            const val SECOND = 1_000L
            const val MINUTE = 60 * SECOND
            const val HOUR = 60 * MINUTE
            private const val SIM_CHECK = 15 * MINUTE
            private const val SHORTEST_WAIT = 100L

            /** Android reports the result in seconds, unless the phone restarts. */
            const val REPORT_TIMEOUT = 5 * MINUTE

            private val WAITING_FOR_REPORTS =
                setOf(MessageStatus.PROCESSING, MessageStatus.SUBMITTED, MessageStatus.SENT, MessageStatus.UNKNOWN)
        }
    }
