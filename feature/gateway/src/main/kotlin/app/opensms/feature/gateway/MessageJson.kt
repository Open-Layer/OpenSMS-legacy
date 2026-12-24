package app.opensms.feature.gateway

import app.opensms.core.data.ApiMessage
import app.opensms.core.data.Operation
import app.opensms.core.data.PendingDelivery
import app.opensms.core.messaging.ConversationMessage
import app.opensms.core.model.Conversation
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageStats
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.WebhookEvent
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoUnit

/** What a client receives when it sends messages. */
internal fun Operation.toReceipt() =
    buildJsonObject {
        val rejected = stats[MessageStatus.REJECTED]
        put("operationId", record.id)
        put("status", stats.toStatus().name)
        put("total", stats.total)
        put("accepted", stats.total - rejected)
        put("rejected", rejected)
        put("createdAt", record.createdAt.toText())
    }

internal fun Operation.toJson() =
    buildJsonObject {
        put("operationId", record.id)
        put("status", stats.toStatus().name)
        put("reference", record.reference)
        put("stats", stats.toJson())
        put("scheduledAt", record.scheduledAt?.toText())
        put("createdAt", record.createdAt.toText())
        put("updatedAt", updatedAt.toText())
    }

internal fun MessageStats.toJson() =
    buildJsonObject {
        put("total", total)
        MessageStatus.entries.forEach { put(it.name.lowercase(), get(it)) }
    }

internal fun ApiMessage.toJson() =
    buildJsonObject {
        put("messageId", record.id)
        put("operationId", record.operationId)
        put("to", record.number)
        put("message", text)
        put("slot", slot)
        put("status", record.status.name)
        put("segments", record.segments)
        put("attempts", record.attempt)
        put("errorCode", record.failure?.code())
        put("errorMessage", record.failure?.detail())
        put("createdAt", record.createdAt.toText())
        put("sentAt", record.sentAt?.toText())
        put("deliveredAt", record.deliveredAt?.toText())
    }

/** In the list of an operation, where all the messages have the same text. */
internal fun ApiMessage.toShortJson() =
    buildJsonObject {
        put("messageId", record.id)
        put("to", record.number)
        put("slot", slot)
        put("status", record.status.name)
    }

/**
 * What a webhook receives.
 *
 * @param operation as it is now, which can be newer than the event.
 */
internal fun PendingDelivery.toJson(operation: Operation?) =
    buildJsonObject {
        put("event", record.event.code)
        put("eventId", record.eventId)
        put("operationId", record.operationId)
        if (record.event == WebhookEvent.COMPLETED) {
            val stats = operation?.stats ?: MessageStats(emptyMap())
            put("status", stats.toStatus().name)
            put("stats", stats.toJson())
        } else {
            put("messageId", messageId)
            put("to", number)
            put("slot", slot)
            put("status", status?.name)
            put("errorCode", failure?.code())
        }
        put("reference", reference)
        put("timestamp", record.createdAt.toText())
    }

/** The SIM that sent it, or the one that has to send it. */
private val ApiMessage.slot: Int? get() = record.simSlot ?: record.requestedSlot

internal fun ConversationMessage.toJson() =
    buildJsonObject {
        put("messageId", id)
        put("conversationId", conversationId.toString())
        put("direction", if (status == null) "incoming" else "outgoing")
        put("status", status?.name ?: "RECEIVED")
        put("from", address?.value.takeIf { status == null })
        put("to", address?.value.takeIf { status != null })
        put("message", text)
        put("slot", simSlot)
        put("segments", segments)
        put("errorCode", failure?.code())
        put("date", date.toEpochMilli().toText())
    }

internal fun Conversation.toJson() =
    buildJsonObject {
        put("conversationId", id.toString())
        put("number", recipients.singleOrNull()?.value)
        put("unread", unread)
        put("lastMessageAt", date.toText())
    }

/** RFC 3339 in UTC, always with milliseconds. */
internal fun Long.toText(): String = FORMAT.format(Instant.ofEpochMilli(this).truncatedTo(ChronoUnit.MILLIS))

private val FORMAT = DateTimeFormatterBuilder().appendInstant(MILLISECOND_DIGITS).toFormatter()

internal fun FailureReason.code(): String = name.lowercase()

/** For people. The clients must use the code. */
@Suppress("CyclomaticComplexMethod") // It is only a list.
private fun FailureReason.detail(): String =
    when (this) {
        FailureReason.UNSPECIFIED -> "Android or the carrier did not say why. The SIM may have no credit"
        FailureReason.NO_SERVICE -> "The phone had no service"
        FailureReason.RADIO_OFF -> "The radio was off, for example in airplane mode"
        FailureReason.SIM_UNAVAILABLE -> "The SIM was not ready"
        FailureReason.BLOCKED_DESTINATION -> "The SIM or the user does not allow this number"
        FailureReason.LIMIT_EXCEEDED -> "Android did not allow more messages in so little time"
        FailureReason.INVALID_MESSAGE -> "Android did not accept the number or the text"
        FailureReason.NOT_ALLOWED -> "OpenSMS has no permission to send SMS"
        FailureReason.PARTIALLY_SENT -> "Only some parts of the message were sent"
        FailureReason.ROLE_LOST -> "OpenSMS was not the default messaging app anymore"
        FailureReason.NOT_DELIVERED -> "The network could not deliver it"
        FailureReason.INVALID_NUMBER -> "It is not a valid phone number"
        FailureReason.EMERGENCY_NUMBER -> "The API never sends to emergency numbers"
        FailureReason.SPECIAL_NUMBER -> "The user has to allow short codes and premium numbers on the phone"
    }

private const val MILLISECOND_DIGITS = 3
