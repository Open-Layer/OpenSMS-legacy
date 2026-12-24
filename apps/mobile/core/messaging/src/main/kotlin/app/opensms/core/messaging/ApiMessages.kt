package app.opensms.core.messaging

import app.opensms.core.data.ApiMessage
import app.opensms.core.data.MessageFilter
import app.opensms.core.data.MessageRecord
import app.opensms.core.data.Operation
import app.opensms.core.data.OperationRecord
import app.opensms.core.data.Operations
import app.opensms.core.data.SimRecord
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.SimStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** @property keyId the key of the API that it used. */
class ApiClient(
    val address: String,
    val keyId: String?,
)

/**
 * What a client can choose, or not, when it sends messages.
 *
 * @property simSlot `null` so that OpenSMS chooses the SIM.
 * @property reference what the client uses to recognize the request.
 * @property callbackUrl where the client wants to receive the events of its messages.
 * @property scheduledAt when to send them, or `null` to do it now.
 */
class SendOptions(
    val simSlot: Int? = null,
    val reference: String? = null,
    val callbackUrl: String? = null,
    val scheduledAt: Long? = null,
)

/**
 * What a client of the API wants to send.
 *
 * It is not a data class on purpose: a generated `toString` would expose the text in logs.
 *
 * @property recipients the numbers, as the client wrote them.
 * @property key two requests with the same one are the same request.
 */
class SendRequest(
    val recipients: List<String>,
    val text: String,
    val options: SendOptions,
    val client: ApiClient,
    val key: String? = null,
)

sealed interface SendResult {
    /** @property repeated whether the client had already asked for it, so it was not sent again. */
    class Accepted(
        val operation: Operation,
        val repeated: Boolean = false,
    ) : SendResult

    enum class Rejected : SendResult {
        /** The same key was used with another content. */
        KEY_REUSED,

        SIM_UNAVAILABLE,

        /** The user does not let the API use that SIM. */
        SIM_DISABLED,

        /** The user did not authorize the address for the events. */
        CALLBACK_NOT_ALLOWED,

        /** The date already passed, or is too far. */
        INVALID_DATE,

        /** The text does not fit in one message. */
        TOO_MANY_PARTS,

        /** There is only one number, and it is not valid. */
        INVALID_NUMBER,

        EMERGENCY_NUMBER,

        /** Short codes and premium numbers need that the user allows them. */
        SPECIAL_NUMBER,

        /** There are several numbers, and the API cannot send to any of them. */
        NO_VALID_NUMBER,

        /** OpenSMS is not the default app. The client can repeat the request, with the same key. */
        UNAVAILABLE,
    }
}

/** What happened when a client asked to change a message or an operation. */
enum class ChangeResult { DONE, NOT_FOUND, NOT_POSSIBLE }

/**
 * Receives the messages of the API. The user reads and changes them on the phone too.
 *
 * See docs/adr/0020-operations-and-bulk-sending.md.
 */
@Singleton
class ApiMessages
    @Inject
    internal constructor(
        private val queue: SendQueue,
        private val operations: Operations,
        private val sender: MessageSender,
        private val numbers: PhoneNumbers,
        private val pool: SimPool,
        private val clock: Clock,
    ) {
        /** Two simultaneous requests with the same key must not send two messages. */
        private val mutex = Mutex()

        /** The SIMs that the phone has or had. */
        suspend fun sims(): List<SimRecord> = pool.all()

        /** Sends the messages until it is cancelled. The ones that were not sent wait for the next time. */
        suspend fun serve() = queue.serve()

        suspend fun send(request: SendRequest): SendResult =
            mutex.withLock {
                operations.forgetKeys(clock.millis())
                val previous = request.keyHash()?.let { operations.withKey(it) }
                when {
                    previous == null -> accept(request)
                    previous.record.contentHash != request.contentHash() -> SendResult.Rejected.KEY_REUSED
                    else -> SendResult.Accepted(previous, repeated = true)
                }
            }

        /** @return the conditions, with the number in the format of the stored ones. */
        fun withNumber(
            filter: MessageFilter,
            number: String,
        ): MessageFilter = filter.copy(number = numbers.normalize(number, sender.country(filter.slot)) ?: number)

        suspend fun cancel(id: String): ChangeResult =
            change(operations.message(id)) { queue.cancel(id) || it.record.status == MessageStatus.CANCELED }

        suspend fun retry(id: String): ChangeResult = change(operations.message(id)) { queue.retry(id) }

        suspend fun cancelOperation(id: String): ChangeResult =
            change(operations.find(id)) {
                queue.cancelOperation(id) || it.stats[MessageStatus.CANCELED] > 0
            }

        private suspend fun <T : Any> change(
            found: T?,
            action: suspend (T) -> Boolean,
        ): ChangeResult =
            when {
                found == null -> ChangeResult.NOT_FOUND
                action(found) -> ChangeResult.DONE
                else -> ChangeResult.NOT_POSSIBLE
            }

        private suspend fun accept(request: SendRequest): SendResult {
            val segments = sender.countParts(request.text)
            val country = sender.country(request.options.simSlot)
            val recipients = request.recipients.map { numbers.check(it, country) }.distinctBy { it.number }
            val simProblem = request.options.simSlot?.let { slot -> problem(sims().find { it.slot == slot }) }
            return when {
                simProblem != null -> {
                    simProblem
                }

                request.options.callbackUrl?.let { operations.allowsCallback(it) } == false -> {
                    SendResult.Rejected.CALLBACK_NOT_ALLOWED
                }

                request.options.scheduledAt?.let { it in dates() } == false -> {
                    SendResult.Rejected.INVALID_DATE
                }

                segments > MAX_PARTS -> {
                    SendResult.Rejected.TOO_MANY_PARTS
                }

                recipients.all { it.problem != null } -> {
                    recipients.singleOrNull()?.rejection() ?: SendResult.Rejected.NO_VALID_NUMBER
                }

                else -> {
                    store(request, recipients, segments)
                }
            }
        }

        /**
         * A date of the past is almost always a mistake, for example with the time zone, and the message cannot be
         * unsent. The clock of the client can be a bit slow.
         */
        private fun dates(): LongRange = clock.millis().let { it - CLOCK_MARGIN..it + LAST_DATE }

        /** A SIM without signal can send later, so its messages wait. */
        private fun problem(sim: SimRecord?): SendResult.Rejected? =
            when {
                sim == null || sim.status == SimStatus.ABSENT -> SendResult.Rejected.SIM_UNAVAILABLE
                !sim.enabled -> SendResult.Rejected.SIM_DISABLED
                else -> null
            }

        private suspend fun store(
            request: SendRequest,
            recipients: List<Recipient>,
            segments: Int,
        ): SendResult {
            val operation =
                OperationRecord(
                    id = Identifier.OPERATION.create(),
                    text = request.text,
                    reference = request.options.reference,
                    simSlot = request.options.simSlot,
                    client = request.client.address,
                    apiKeyId = request.client.keyId,
                    keyHash = request.keyHash(),
                    contentHash = request.contentHash(),
                    callbackUrl = request.options.callbackUrl,
                    scheduledAt = request.options.scheduledAt,
                    createdAt = clock.millis(),
                )
            val bulk = recipients.count { it.problem == null } > 1
            val accepted = if (operation.scheduledAt == null) MessageStatus.QUEUED else MessageStatus.SCHEDULED
            val messages =
                recipients.map {
                    MessageRecord(
                        id = Identifier.MESSAGE.create(),
                        operationId = operation.id,
                        number = it.number,
                        requestedSlot = request.options.simSlot,
                        status = if (it.problem == null) accepted else MessageStatus.REJECTED,
                        failure = it.problem,
                        segments = segments,
                        bulk = bulk,
                        createdAt = operation.createdAt,
                        nextAttemptAt = operation.scheduledAt ?: operation.createdAt,
                    )
                }
            val stored = if (queue.enqueue(operation, messages)) operations.find(operation.id) else null
            return stored?.let(SendResult::Accepted) ?: SendResult.Rejected.UNAVAILABLE
        }

        private fun Recipient.rejection(): SendResult.Rejected =
            when (problem) {
                FailureReason.EMERGENCY_NUMBER -> SendResult.Rejected.EMERGENCY_NUMBER
                FailureReason.SPECIAL_NUMBER -> SendResult.Rejected.SPECIAL_NUMBER
                else -> SendResult.Rejected.INVALID_NUMBER
            }

        private companion object {
            /** Each part has its number in one byte, in 3GPP TS 23.040, section 9.2.3.24.1. */
            const val MAX_PARTS = 255
            const val CLOCK_MARGIN = SendQueue.MINUTE
            const val LAST_DATE = 366 * 24 * SendQueue.HOUR
        }
    }
