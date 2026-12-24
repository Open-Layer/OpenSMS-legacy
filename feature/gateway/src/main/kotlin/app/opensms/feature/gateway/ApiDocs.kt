package app.opensms.feature.gateway

import androidx.annotation.StringRes
import app.opensms.core.model.MessageStatus

/** What a client can ask for. A test compares it with docs/openapi.yaml. */
internal enum class Endpoint(
    val method: String,
    val path: String,
    @param:StringRes val summary: Int,
) {
    SEND("POST", "/v1/messages", R.string.gateway_docs_send),
    MESSAGES("GET", "/v1/messages", R.string.gateway_docs_messages),
    MESSAGE("GET", "/v1/messages/{id}", R.string.gateway_docs_message),
    CANCEL_MESSAGE("POST", "/v1/messages/{id}/cancel", R.string.gateway_docs_cancel_message),
    RETRY_MESSAGE("POST", "/v1/messages/{id}/retry", R.string.gateway_docs_retry_message),
    OPERATIONS("GET", "/v1/operations", R.string.gateway_docs_operations),
    OPERATION("GET", "/v1/operations/{id}", R.string.gateway_docs_operation),
    OPERATION_MESSAGES("GET", "/v1/operations/{id}/messages", R.string.gateway_docs_operation_messages),
    CANCEL_OPERATION("POST", "/v1/operations/{id}/cancel", R.string.gateway_docs_cancel_operation),
    CONVERSATIONS("GET", "/v1/conversations", R.string.gateway_docs_conversations),
    CONVERSATION("GET", "/v1/conversations/{id}/messages", R.string.gateway_docs_conversation),
    SIMS("GET", "/v1/sims", R.string.gateway_docs_sims),
    STATUS("GET", "/v1/status", R.string.gateway_docs_status),
    HEALTH("GET", "/v1/health", R.string.gateway_docs_health),
}

/** The fields of a request to send. A test compares them with docs/openapi.yaml. */
internal enum class SendField(
    val title: String,
    @param:StringRes val detail: Int,
) {
    TO("to", R.string.gateway_docs_field_to),
    MESSAGE("message", R.string.gateway_docs_field_message),
    SLOT("slot", R.string.gateway_docs_field_slot),
    REFERENCE("reference", R.string.gateway_docs_field_reference),
    SCHEDULED_AT("scheduledAt", R.string.gateway_docs_field_scheduled),
    CALLBACK_URL("callbackUrl", R.string.gateway_docs_field_callback),
}

@StringRes
internal fun MessageStatus.explanation(): Int =
    when (this) {
        MessageStatus.SCHEDULED -> R.string.gateway_docs_status_scheduled
        MessageStatus.QUEUED -> R.string.gateway_docs_status_queued
        MessageStatus.PROCESSING -> R.string.gateway_docs_status_processing
        MessageStatus.SUBMITTED -> R.string.gateway_docs_status_submitted
        MessageStatus.SENT -> R.string.gateway_docs_status_sent
        MessageStatus.DELIVERED -> R.string.gateway_docs_status_delivered
        MessageStatus.UNDELIVERED -> R.string.gateway_docs_status_undelivered
        MessageStatus.FAILED -> R.string.gateway_docs_status_failed
        MessageStatus.UNKNOWN -> R.string.gateway_docs_status_unknown
        MessageStatus.REJECTED -> R.string.gateway_docs_status_rejected
        MessageStatus.CANCELED -> R.string.gateway_docs_status_canceled
    }

/** @return a command that a computer of the same network can run, after writing the key in it. */
internal fun Endpoint.command(address: String): String =
    buildList {
        add("curl" + (if (method == "GET") "" else " -X $method") + " \"$address$path\"")
        if (this@command != Endpoint.HEALTH) add("-H \"Authorization: Bearer $KEY\"")
        if (this@command == Endpoint.SEND) {
            add("-H \"Content-Type: application/json\"")
            add("-H \"Idempotency-Key: notice-12\"")
            add("-d '$SEND_EXAMPLE'")
        }
    }.joinToString(" \\\n  ")

internal const val SEND_EXAMPLE = """{"to": ["+15555550100", "+15555550101"], "message": "Tomorrow we open at 9"}"""

/** The keys are shown only once, so the screen does not have them. */
private const val KEY = "YOUR_API_KEY"
