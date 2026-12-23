package app.opensms.core.data

import android.content.ContentValues
import android.database.Cursor
import android.provider.Telephony.Sms
import app.opensms.core.model.FailureReason
import app.opensms.core.model.Message
import app.opensms.core.model.MessageId
import app.opensms.core.model.MessageStatus

/**
 * How the status of an outgoing message is written in the message store.
 *
 * Other apps understand the type and the status. The error code has a meaning only for OpenSMS.
 */
internal data class StoredStatus(
    val type: Int,
    val status: Int,
    val errorCode: Int,
) {
    fun toContentValues() =
        ContentValues().apply {
            put(Sms.TYPE, type)
            put(Sms.STATUS, status)
            put(Sms.ERROR_CODE, errorCode)
        }

    /** @return the status of an outgoing message. Another app could have written it. */
    fun toStatus(): Pair<MessageStatus, FailureReason?> =
        when (type) {
            Sms.MESSAGE_TYPE_QUEUED -> {
                MessageStatus.QUEUED to failure
            }

            Sms.MESSAGE_TYPE_OUTBOX -> {
                MessageStatus.SUBMITTED to null
            }

            Sms.MESSAGE_TYPE_FAILED -> {
                when (errorCode) {
                    UNKNOWN_CODE -> MessageStatus.UNKNOWN to null
                    CANCELED_CODE -> MessageStatus.CANCELED to null
                    else -> MessageStatus.FAILED to failure
                }
            }

            else -> {
                when {
                    status == Sms.STATUS_COMPLETE -> MessageStatus.DELIVERED to null
                    status >= Sms.STATUS_FAILED -> MessageStatus.UNDELIVERED to FailureReason.NOT_DELIVERED
                    else -> MessageStatus.SENT to null
                }
            }
        }

    private val failure: FailureReason? get() = FailureReason.entries.find { FIRST_CODE + it.code == errorCode }

    companion object {
        /** @return the condition that finds the outgoing messages for which [toStatus] returns the status. */
        fun selection(status: MessageStatus): String {
            val delivered = "${Sms.STATUS} = ${Sms.STATUS_COMPLETE}"
            val undelivered = "${Sms.STATUS} >= ${Sms.STATUS_FAILED}"
            val (type, condition) =
                when (status) {
                    MessageStatus.QUEUED -> Sms.MESSAGE_TYPE_QUEUED to null

                    MessageStatus.SUBMITTED -> Sms.MESSAGE_TYPE_OUTBOX to null

                    MessageStatus.SENT -> Sms.MESSAGE_TYPE_SENT to "NOT ($delivered OR $undelivered)"

                    MessageStatus.DELIVERED -> Sms.MESSAGE_TYPE_SENT to delivered

                    MessageStatus.UNDELIVERED -> Sms.MESSAGE_TYPE_SENT to undelivered

                    MessageStatus.FAILED -> Sms.MESSAGE_TYPE_FAILED to OTHER_CODE

                    MessageStatus.UNKNOWN -> Sms.MESSAGE_TYPE_FAILED to "${Sms.ERROR_CODE} = $UNKNOWN_CODE"

                    MessageStatus.CANCELED -> Sms.MESSAGE_TYPE_FAILED to "${Sms.ERROR_CODE} = $CANCELED_CODE"

                    // The store never has them.
                    MessageStatus.SCHEDULED, MessageStatus.PROCESSING, MessageStatus.REJECTED -> return "0"
                }
            return listOfNotNull("${Sms.TYPE} = $type", condition).joinToString(" AND ")
        }

        /** Far from the codes that other apps and modems use. */
        private const val FIRST_CODE = 71_000
        private const val UNKNOWN_CODE = 70_999
        private const val CANCELED_CODE = 70_998
        private const val OTHER_CODE = "${Sms.ERROR_CODE} NOT IN ($UNKNOWN_CODE, $CANCELED_CODE)"

        fun of(
            status: MessageStatus,
            failure: FailureReason?,
        ): StoredStatus {
            val errorCode = failure?.let { FIRST_CODE + it.code } ?: 0
            return when (status) {
                MessageStatus.SCHEDULED, MessageStatus.QUEUED -> {
                    StoredStatus(Sms.MESSAGE_TYPE_QUEUED, Sms.STATUS_PENDING, errorCode)
                }

                MessageStatus.PROCESSING, MessageStatus.SUBMITTED -> {
                    StoredStatus(Sms.MESSAGE_TYPE_OUTBOX, Sms.STATUS_PENDING, 0)
                }

                MessageStatus.SENT -> {
                    StoredStatus(Sms.MESSAGE_TYPE_SENT, Sms.STATUS_PENDING, 0)
                }

                MessageStatus.DELIVERED -> {
                    StoredStatus(Sms.MESSAGE_TYPE_SENT, Sms.STATUS_COMPLETE, 0)
                }

                MessageStatus.UNDELIVERED -> {
                    StoredStatus(Sms.MESSAGE_TYPE_SENT, Sms.STATUS_FAILED, 0)
                }

                MessageStatus.FAILED, MessageStatus.REJECTED -> {
                    StoredStatus(Sms.MESSAGE_TYPE_FAILED, Sms.STATUS_FAILED, errorCode)
                }

                // Other apps have no equivalent for these. They must not show them as sent.
                MessageStatus.UNKNOWN -> {
                    StoredStatus(Sms.MESSAGE_TYPE_FAILED, Sms.STATUS_NONE, UNKNOWN_CODE)
                }

                MessageStatus.CANCELED -> {
                    StoredStatus(Sms.MESSAGE_TYPE_FAILED, Sms.STATUS_NONE, CANCELED_CODE)
                }
            }
        }
    }
}

internal val SMS_COLUMNS =
    arrayOf(
        Sms._ID,
        Sms.THREAD_ID,
        Sms.ADDRESS,
        Sms.BODY,
        Sms.DATE,
        Sms.TYPE,
        Sms.STATUS,
        Sms.ERROR_CODE,
        Sms.SUBSCRIPTION_ID,
    )

/** Reads the current row, which has the [SMS_COLUMNS]. */
internal fun Cursor.sms(): Message {
    val stored = StoredStatus(int(Sms.TYPE), int(Sms.STATUS), int(Sms.ERROR_CODE))
    val status = if (stored.type == Sms.MESSAGE_TYPE_INBOX) null else stored.toStatus()
    return Message(
        id = MessageId(MessageId.Type.SMS, long(Sms._ID)),
        text = string(Sms.BODY).orEmpty(),
        date = long(Sms.DATE),
        status = status?.first,
        failure = status?.second,
        subscriptionId = int(Sms.SUBSCRIPTION_ID).takeIf { it >= 0 },
    )
}

internal const val NOT_DRAFT = "${Sms.TYPE} != ${Sms.MESSAGE_TYPE_DRAFT}"
