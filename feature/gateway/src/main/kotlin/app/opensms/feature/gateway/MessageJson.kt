package app.opensms.feature.gateway

import app.opensms.core.messaging.ApiMessage
import app.opensms.core.model.Conversation
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageStatus
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoUnit

internal fun ApiMessage.toJson() =
    buildJsonObject {
        put("id", id)
        put("conversation", conversationId.toString())
        put("direction", if (status == null) "incoming" else "outgoing")
        put("status", status?.code() ?: "received")
        put("from", address?.value.takeIf { status == null })
        put("to", address?.value.takeIf { status != null })
        put("text", text)
        put("sim", simSlot?.plus(1))
        put("parts", parts)
        put("failure", failure?.code())
        put("acceptedAt", acceptedAt.toText())
        put("updatedAt", updatedAt.toText())
    }

/** RFC 3339 in UTC, always with milliseconds. */
internal fun Instant.toText(): String = FORMAT.format(truncatedTo(ChronoUnit.MILLIS))

private val FORMAT = DateTimeFormatterBuilder().appendInstant(MILLISECOND_DIGITS).toFormatter()

/** The clients depend on these values, so they do not come from the names of the code. */
internal fun MessageStatus.code(): String =
    when (this) {
        MessageStatus.QUEUED -> "queued"
        MessageStatus.SENDING -> "sending"
        MessageStatus.SENT -> "sent"
        MessageStatus.DELIVERED -> "delivered"
        MessageStatus.FAILED -> "failed"
        MessageStatus.UNKNOWN -> "unknown"
    }

private fun FailureReason.code(): String =
    when (this) {
        FailureReason.UNSPECIFIED -> "unspecified"
        FailureReason.NO_SERVICE -> "no_service"
        FailureReason.RADIO_OFF -> "radio_off"
        FailureReason.SIM_UNAVAILABLE -> "sim_unavailable"
        FailureReason.BLOCKED_DESTINATION -> "blocked_destination"
        FailureReason.LIMIT_EXCEEDED -> "limit_exceeded"
        FailureReason.INVALID_MESSAGE -> "invalid_message"
        FailureReason.NOT_ALLOWED -> "not_allowed"
        FailureReason.PARTIALLY_SENT -> "partially_sent"
        FailureReason.ROLE_LOST -> "role_lost"
    }

internal fun Conversation.toJson() =
    buildJsonObject {
        put("id", id.toString())
        put("number", recipients.singleOrNull()?.value)
        put("unread", unread)
        put("lastMessageAt", Instant.ofEpochMilli(date).toText())
    }

private const val MILLISECOND_DIGITS = 3
