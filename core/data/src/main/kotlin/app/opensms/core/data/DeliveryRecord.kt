package app.opensms.core.data

import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import app.opensms.core.model.DeliveryProblem
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.WebhookEvent

/**
 * An event for one webhook.
 *
 * @property eventId the same for all the webhooks, so that a system can recognize it.
 * @property changeId the change of a message, or `null` if the event is about the operation.
 * @property url the one that the request asked for, or `null` to use the one of the webhook.
 * @property createdAt when it happened.
 * @property nextAttemptAt when to send it, or `null` if there is nothing else to do.
 * @property answer the HTTP status of the last attempt, if there was an answer.
 * @property problem of the last attempt, or `null` if the system received it.
 * @property updatedAt when the last attempt ended.
 */
@Entity(
    tableName = "webhook_deliveries",
    foreignKeys = [
        ForeignKey(
            entity = WebhookRecord::class,
            parentColumns = ["id"],
            childColumns = ["webhookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("webhookId", "nextAttemptAt"), Index("operationId"), Index("createdAt")],
)
data class DeliveryRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val webhookId: String,
    val eventId: String,
    val event: WebhookEvent,
    val operationId: String,
    val changeId: Long? = null,
    val url: String? = null,
    val createdAt: Long,
    val attempts: Int = 0,
    val nextAttemptAt: Long? = createdAt,
    val answer: Int? = null,
    val problem: DeliveryProblem? = null,
    val updatedAt: Long = createdAt,
) {
    /** Without the address, because it can have a password in its query. */
    override fun toString(): String = "DeliveryRecord(id=$id, event=$event, attempts=$attempts, problem=$problem)"
}

/** The last event that was turned into deliveries. There is only one row. */
@Entity(tableName = "webhook_position")
internal data class PositionRecord(
    @PrimaryKey val id: Int = 0,
    val lastChange: Long,
)

/**
 * A delivery with what it has to say.
 *
 * @property messageId `null` if the event is about the operation, as the other properties of the message.
 * @property number `null` also if the user deleted the message.
 * @property reference what the client wrote to recognize the operation.
 */
data class PendingDelivery(
    @Embedded val record: DeliveryRecord,
    val messageId: String?,
    val status: MessageStatus?,
    val failure: FailureReason?,
    val slot: Int?,
    val number: String?,
    val reference: String?,
) {
    /** Without the number, so that an accidental log does not expose it. */
    override fun toString(): String = record.toString()
}

/** A change of a message that the webhooks do not know yet. */
internal data class Change(
    val id: Long,
    val status: MessageStatus,
    val createdAt: Long,
    val operationId: String,
    val callbackUrl: String?,
)

/** @property failed how many events the webhook did not receive. */
data class WebhookSummary(
    val webhookId: String,
    val waiting: Int,
    val failed: Int,
    val lastDelivery: Long?,
)
