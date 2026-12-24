package app.opensms.core.messaging

import app.opensms.core.data.MessageRecord
import app.opensms.core.data.PartRecord
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageStatus
import app.opensms.core.telephony.SendReport.Outcome

internal fun MessageRecord.with(
    status: MessageStatus,
    time: Long,
    failure: FailureReason? = null,
): MessageRecord =
    copy(
        status = status,
        failure = failure,
        updatedAt = time,
        // The carriers can confirm the delivery before Android confirms the send.
        sentAt = if (status == MessageStatus.SENT || status == MessageStatus.DELIVERED) sentAt ?: time else sentAt,
        deliveredAt = if (status == MessageStatus.DELIVERED) time else deliveredAt,
    )

/** It has all its attempts again, and does not wait for the ones of other requests. */
internal fun MessageRecord.restarted(time: Long): MessageRecord =
    copy(
        status = MessageStatus.QUEUED,
        failure = null,
        oldAttempts = attempt,
        bulk = false,
        nextAttemptAt = time,
        updatedAt = time,
        sentAt = null,
        deliveredAt = null,
    )

/** @return when to try again, or `null` if there were enough attempts. */
internal fun MessageRecord.nextAttempt(
    options: SendingOptions,
    now: Long,
): Long? {
    val attempts = attempt - oldAttempts
    val next = now + (RETRY_MINUTES.getOrNull(attempts - 1) ?: RETRY_MINUTES.last()) * SendQueue.MINUTE
    // The user does not expect that a message of the phone is sent hours later.
    val inTime = operationId != null || next <= createdAt + MAX_AGE
    return next.takeIf { attempts < options.attempts && inTime }
}

internal fun PartRecord.with(outcome: Outcome): PartRecord =
    when (outcome) {
        Outcome.Sent -> copy(sent = true, failure = null)
        Outcome.Delivered -> copy(sent = true, delivered = true, failure = null)
        Outcome.Undelivered -> copy(sent = true, undelivered = true, failure = null)
        is Outcome.Failed -> copy(failure = outcome.reason)
    }

/** @return the result of the whole message, or `null` while some part has none. */
internal fun List<PartRecord>.result(total: Int): Outcome? {
    val finished = filter { it.sent || it.failure != null }
    return when {
        finished.size < total -> null
        finished.all { it.delivered } -> Outcome.Delivered
        finished.all { it.sent } -> if (finished.any { it.undelivered }) Outcome.Undelivered else Outcome.Sent
        finished.any { it.sent } -> Outcome.Failed(FailureReason.PARTIALLY_SENT)
        else -> Outcome.Failed(finished.mapNotNull { it.failure }.minBy { it.temporary })
    }
}

/** Time between the attempts. The last one repeats. */
@Suppress("MagicNumber")
private val RETRY_MINUTES = listOf(1, 5, 15, 30, 60)

/** For the messages that the user wrote on the phone. */
private const val MAX_AGE = 60 * SendQueue.MINUTE
