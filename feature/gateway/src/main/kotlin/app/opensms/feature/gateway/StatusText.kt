package app.opensms.feature.gateway

import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.OperationStatus

@StringRes
internal fun MessageStatus.title(): Int =
    when (this) {
        MessageStatus.SCHEDULED -> R.string.gateway_status_scheduled
        MessageStatus.QUEUED -> R.string.gateway_status_queued
        MessageStatus.PROCESSING -> R.string.gateway_status_processing
        MessageStatus.SUBMITTED -> R.string.gateway_status_submitted
        MessageStatus.SENT -> R.string.gateway_status_sent
        MessageStatus.DELIVERED -> R.string.gateway_status_delivered
        MessageStatus.UNDELIVERED -> R.string.gateway_status_undelivered
        MessageStatus.FAILED -> R.string.gateway_status_failed
        MessageStatus.UNKNOWN -> R.string.gateway_status_unknown
        MessageStatus.REJECTED -> R.string.gateway_status_rejected
        MessageStatus.CANCELED -> R.string.gateway_status_canceled
    }

/** Whether the user could have to do something. */
internal val MessageStatus.isProblem: Boolean
    get() = retryable || this == MessageStatus.UNKNOWN || this == MessageStatus.REJECTED

@StringRes
internal fun OperationStatus.title(): Int =
    when (this) {
        OperationStatus.SCHEDULED -> R.string.gateway_status_scheduled
        OperationStatus.QUEUED -> R.string.gateway_status_queued
        OperationStatus.PROCESSING -> R.string.gateway_operation_processing
        OperationStatus.COMPLETED -> R.string.gateway_operation_completed
        OperationStatus.PARTIALLY_COMPLETED -> R.string.gateway_operation_partial
        OperationStatus.FAILED -> R.string.gateway_status_failed
        OperationStatus.CANCELED -> R.string.gateway_status_canceled
    }

internal val OperationStatus.isProblem: Boolean
    get() = this == OperationStatus.FAILED || this == OperationStatus.PARTIALLY_COMPLETED

@StringRes
@Suppress("CyclomaticComplexMethod") // It is only a list.
internal fun FailureReason.explanation(): Int =
    when (this) {
        FailureReason.UNSPECIFIED -> R.string.gateway_failure_unspecified
        FailureReason.NO_SERVICE -> R.string.gateway_failure_no_service
        FailureReason.RADIO_OFF -> R.string.gateway_failure_radio_off
        FailureReason.SIM_UNAVAILABLE -> R.string.gateway_failure_sim
        FailureReason.BLOCKED_DESTINATION -> R.string.gateway_failure_destination
        FailureReason.LIMIT_EXCEEDED -> R.string.gateway_failure_limit
        FailureReason.INVALID_MESSAGE -> R.string.gateway_failure_invalid
        FailureReason.NOT_ALLOWED -> R.string.gateway_failure_not_allowed
        FailureReason.PARTIALLY_SENT -> R.string.gateway_failure_partial
        FailureReason.ROLE_LOST -> R.string.gateway_failure_role
        FailureReason.NOT_DELIVERED -> R.string.gateway_failure_not_delivered
        FailureReason.INVALID_NUMBER -> R.string.gateway_failure_number
        FailureReason.EMERGENCY_NUMBER -> R.string.gateway_failure_emergency
        FailureReason.SPECIAL_NUMBER -> R.string.gateway_failure_special
    }

@Composable
internal fun StatusLabel(
    @StringRes status: Int,
    problem: Boolean,
) {
    Text(
        text = stringResource(status),
        color = if (problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
internal fun dateOf(time: Long): String = LocalContext.current.dateOf(time)

private fun Context.dateOf(time: Long): String =
    DateUtils.formatDateTime(
        this,
        time,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME,
    )
