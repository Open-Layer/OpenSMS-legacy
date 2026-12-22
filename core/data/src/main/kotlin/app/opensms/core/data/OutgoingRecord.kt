package app.opensms.core.data

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageStatus

/**
 * Progress of an outgoing message. The text and the number are only in the message store.
 *
 * @property smsId identifier of the message in the message store.
 * @property simSlot SIM to use, or `null` for the default one.
 * @property failure reason of the last failure, also while the message waits for another attempt.
 * @property attempt number of attempts that have started.
 * @property nextAttemptAt when a queued message must be sent.
 * @property updatedAt when the status changed for the last time.
 * @property stored whether the message store has the current status.
 */
@Entity(tableName = "outgoing_message", indices = [Index("smsId", unique = true), Index("status")])
data class OutgoingRecord(
    @PrimaryKey val id: String,
    val smsId: Long,
    val simSlot: Int?,
    val status: MessageStatus,
    val failure: FailureReason?,
    val attempt: Int,
    val acceptedAt: Long,
    val nextAttemptAt: Long,
    val updatedAt: Long,
    val stored: Boolean,
)

/** Result of one part of a message in one attempt. */
@Entity(
    tableName = "outgoing_part",
    primaryKeys = ["messageId", "attempt", "part"],
    foreignKeys = [
        ForeignKey(
            entity = OutgoingRecord::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class OutgoingPart(
    val messageId: String,
    val attempt: Int,
    val part: Int,
    val sent: Boolean = false,
    val delivered: Boolean = false,
    val failure: FailureReason? = null,
)
