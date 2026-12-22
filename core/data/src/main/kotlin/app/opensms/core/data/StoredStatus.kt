package app.opensms.core.data

import android.content.ContentValues
import android.provider.Telephony.Sms
import app.opensms.core.model.FailureReason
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

    companion object {
        /** Far from the codes that other apps and modems use. */
        private const val FIRST_CODE = 71_000
        private const val UNKNOWN_CODE = 70_999

        fun of(
            status: MessageStatus,
            failure: FailureReason?,
        ): StoredStatus {
            val errorCode = failure?.let { FIRST_CODE + it.code } ?: 0
            return when (status) {
                MessageStatus.QUEUED -> StoredStatus(Sms.MESSAGE_TYPE_QUEUED, Sms.STATUS_PENDING, errorCode)

                MessageStatus.SENDING -> StoredStatus(Sms.MESSAGE_TYPE_OUTBOX, Sms.STATUS_PENDING, 0)

                MessageStatus.SENT -> StoredStatus(Sms.MESSAGE_TYPE_SENT, Sms.STATUS_PENDING, 0)

                MessageStatus.DELIVERED -> StoredStatus(Sms.MESSAGE_TYPE_SENT, Sms.STATUS_COMPLETE, 0)

                MessageStatus.FAILED -> StoredStatus(Sms.MESSAGE_TYPE_FAILED, Sms.STATUS_FAILED, errorCode)

                // Other apps have no equivalent. They must not show it as sent.
                MessageStatus.UNKNOWN -> StoredStatus(Sms.MESSAGE_TYPE_FAILED, Sms.STATUS_NONE, UNKNOWN_CODE)
            }
        }
    }
}
