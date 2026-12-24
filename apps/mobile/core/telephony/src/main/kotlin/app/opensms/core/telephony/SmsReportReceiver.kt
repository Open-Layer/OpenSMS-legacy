package app.opensms.core.telephony

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsManager
import android.telephony.SmsMessage
import app.opensms.core.model.FailureReason
import app.opensms.core.telephony.SendReport.Outcome
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Android starts it with the result of each part of a message, even if the app was closed after sending it. */
@AndroidEntryPoint
class SmsReportReceiver : BroadcastReceiver() {
    @Inject
    lateinit var handler: SendReportHandler

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val key = ReportKey.from(intent.data) ?: return
        val outcome =
            when (intent.action) {
                ACTION_SENT -> sendOutcome(resultCode)
                ACTION_DELIVERED -> intent.deliveryOutcome()
                else -> null
            } ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                handler.onReport(SendReport(key.messageId, key.attempt, key.part, key.parts, outcome))
            } finally {
                pending.finish()
            }
        }
    }

    internal companion object {
        const val ACTION_SENT = "app.opensms.action.SMS_SENT"
        const val ACTION_DELIVERED = "app.opensms.action.SMS_DELIVERED"

        fun intent(
            context: Context,
            action: String,
            key: ReportKey,
        ): Intent = Intent(action, key.toUri(), context, SmsReportReceiver::class.java)
    }
}

/** Links a report with its message. It is part of the address of the intent, so each part has its own one. */
internal data class ReportKey(
    val messageId: String,
    val attempt: Int,
    val part: Int,
    val parts: Int,
) {
    fun toUri(): Uri = Uri.fromParts(SCHEME, listOf(attempt, part, parts, messageId).joinToString("/"), null)

    companion object {
        private const val SCHEME = "opensms-report"
        private const val FIELDS = 4

        fun from(uri: Uri?): ReportKey? {
            val fields =
                uri?.schemeSpecificPart?.split("/", limit = FIELDS)?.takeIf { it.size == FIELDS } ?: return null
            val (attempt, part, parts) = fields.map { it.toIntOrNull() }
            return if (attempt == null || part == null || parts == null) {
                null
            } else {
                ReportKey(fields.last(), attempt, part, parts)
            }
        }
    }
}

/** Only the results that guarantee that nothing was sent are temporary. */
internal fun sendOutcome(resultCode: Int): Outcome =
    when (resultCode) {
        Activity.RESULT_OK -> {
            Outcome.Sent
        }

        SmsManager.RESULT_ERROR_NO_SERVICE, SmsManager.RESULT_RIL_NETWORK_NOT_READY -> {
            Outcome.Failed(FailureReason.NO_SERVICE)
        }

        SmsManager.RESULT_ERROR_RADIO_OFF,
        SmsManager.RESULT_RADIO_NOT_AVAILABLE,
        SmsManager.RESULT_RIL_RADIO_NOT_AVAILABLE,
        -> {
            Outcome.Failed(FailureReason.RADIO_OFF)
        }

        SmsManager.RESULT_RIL_SIM_ABSENT -> {
            Outcome.Failed(FailureReason.SIM_UNAVAILABLE)
        }

        SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE,
        SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
        SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED,
        -> {
            Outcome.Failed(FailureReason.BLOCKED_DESTINATION)
        }

        SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> {
            Outcome.Failed(FailureReason.LIMIT_EXCEEDED)
        }

        SmsManager.RESULT_ERROR_NULL_PDU,
        SmsManager.RESULT_INVALID_ARGUMENTS,
        SmsManager.RESULT_RIL_INVALID_ARGUMENTS,
        SmsManager.RESULT_INVALID_SMS_FORMAT,
        SmsManager.RESULT_RIL_INVALID_SMS_FORMAT,
        -> {
            Outcome.Failed(FailureReason.INVALID_MESSAGE)
        }

        else -> {
            Outcome.Failed(FailureReason.UNSPECIFIED)
        }
    }

/** @return `null` while the network is still trying, or if the report cannot be read. The message stays as sent. */
private fun Intent.deliveryOutcome(): Outcome? {
    val format = getStringExtra("format") ?: SmsMessage.FORMAT_3GPP
    val report = getByteArrayExtra("pdu")?.let { SmsMessage.createFromPdu(it, format) }
    return report?.let { deliveryOutcome(format, it.status) }
}

internal fun deliveryOutcome(
    format: String,
    status: Int,
): Outcome? =
    if (format == SmsMessage.FORMAT_3GPP2) {
        when (status shr CDMA_ERROR_CLASS) {
            0 -> Outcome.Delivered
            CDMA_PERMANENT -> Outcome.Undelivered
            else -> null
        }
    } else {
        when {
            status < GSM_FIRST_NOT_DELIVERED -> Outcome.Delivered
            status < GSM_FIRST_FINAL -> null
            else -> Outcome.Undelivered
        }
    }

/** The values below it mean that the transaction is complete, in 3GPP TS 23.040, section 9.2.3.15. */
private const val GSM_FIRST_NOT_DELIVERED = 0x20

/** From this one, the network does not try again. */
private const val GSM_FIRST_FINAL = 0x40

/** Position of the error class in the status of 3GPP2 C.S0015-B, section 4.5.21, as SmsMessage returns it. */
private const val CDMA_ERROR_CLASS = 24
private const val CDMA_PERMANENT = 3
