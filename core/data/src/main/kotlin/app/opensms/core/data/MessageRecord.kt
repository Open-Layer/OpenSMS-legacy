package app.opensms.core.data

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageStatus

/**
 * An outgoing message and its progress.
 *
 * @property operationId the request of the API, or `null` if the user wrote the message on the phone.
 * @property number `null` if the user wrote the message on the phone, because the message store has it, or if the user
 *   deleted it.
 * @property smsId identifier of the message in the message store, or `null` until OpenSMS starts to send it.
 * @property requestedSlot the SIM that has to send it, or `null` if any of them can do it.
 * @property simSlot the SIM of the last attempt.
 * @property failure reason of the last failure, also while the message waits for another attempt.
 * @property segments how many SMS it uses.
 * @property attempt number of attempts that have started.
 * @property oldAttempts how many of them are from before the user asked to try again.
 * @property bulk whether it waits for its turn after the others, because its request has many messages.
 * @property nextAttemptAt when a queued message must be sent.
 * @property updatedAt when the status changed for the last time.
 * @property stored whether the message store has the current status.
 */
@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = OperationRecord::class,
            parentColumns = ["id"],
            childColumns = ["operationId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("smsId", unique = true),
        Index("operationId"),
        Index("status", "nextAttemptAt"),
        Index("createdAt", "id"),
    ],
)
data class MessageRecord(
    @PrimaryKey val id: String,
    val operationId: String? = null,
    val number: String? = null,
    val smsId: Long? = null,
    val requestedSlot: Int? = null,
    val simSlot: Int? = null,
    val status: MessageStatus = MessageStatus.QUEUED,
    val failure: FailureReason? = null,
    val segments: Int,
    val attempt: Int = 0,
    val oldAttempts: Int = 0,
    val bulk: Boolean = false,
    val createdAt: Long,
    val nextAttemptAt: Long = createdAt,
    val updatedAt: Long = createdAt,
    val sentAt: Long? = null,
    val deliveredAt: Long? = null,
    val stored: Boolean = true,
) {
    /** Without the number, so that an accidental log does not expose it. */
    override fun toString(): String = "MessageRecord(id=$id, status=$status, failure=$failure, attempt=$attempt)"
}

/** One attempt to send a message, with the SIM that it really used. */
@Entity(
    tableName = "message_attempts",
    foreignKeys = [
        ForeignKey(
            entity = MessageRecord::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("messageId", "number", unique = true)],
)
data class AttemptRecord(
    @PrimaryKey val id: String,
    val messageId: String,
    val number: Int,
    val simSlot: Int?,
    val status: MessageStatus,
    val failure: FailureReason? = null,
    val startedAt: Long,
    val updatedAt: Long = startedAt,
)

/** Result of one part of a message in one attempt. */
@Entity(
    tableName = "message_parts",
    primaryKeys = ["messageId", "attempt", "part"],
    foreignKeys = [
        ForeignKey(
            entity = MessageRecord::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PartRecord(
    val messageId: String,
    val attempt: Int,
    val part: Int,
    val sent: Boolean = false,
    val delivered: Boolean = false,
    val undelivered: Boolean = false,
    val failure: FailureReason? = null,
)

/** A change in the status of a message. */
@Entity(
    tableName = "message_events",
    foreignKeys = [
        ForeignKey(
            entity = MessageRecord::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("messageId")],
)
data class EventRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: String,
    val status: MessageStatus,
    val failure: FailureReason? = null,
    val simSlot: Int? = null,
    val createdAt: Long,
)
