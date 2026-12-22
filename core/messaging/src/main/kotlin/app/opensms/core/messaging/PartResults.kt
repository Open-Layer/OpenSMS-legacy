package app.opensms.core.messaging

import app.opensms.core.data.OutgoingPart
import app.opensms.core.model.FailureReason
import app.opensms.core.telephony.SendReport.Outcome

/** @return the result of the whole message, or `null` while some part has none. */
internal fun List<OutgoingPart>.result(total: Int): Outcome? {
    val finished = filter { it.sent || it.failure != null }
    return when {
        finished.size < total -> null
        finished.all { it.delivered } -> Outcome.Delivered
        finished.all { it.sent } -> Outcome.Sent
        finished.any { it.sent } -> Outcome.Failed(FailureReason.PARTIALLY_SENT)
        else -> Outcome.Failed(finished.mapNotNull { it.failure }.minBy { it.temporary })
    }
}
