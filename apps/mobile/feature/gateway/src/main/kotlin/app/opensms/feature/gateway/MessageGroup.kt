package app.opensms.feature.gateway

import androidx.annotation.StringRes
import app.opensms.core.model.MessageStats
import app.opensms.core.model.MessageStatus

/** The statuses of the messages, as the user sees them in the app. Each status is in only one group. */
enum class MessageGroup(
    @param:StringRes internal val title: Int,
    internal val statuses: Set<MessageStatus>,
) {
    /** They have no result yet. */
    WAITING(R.string.gateway_group_waiting, MessageStatus.entries.filter { it.waiting || it.inProgress }.toSet()),

    SENT(R.string.gateway_group_sent, setOf(MessageStatus.SENT, MessageStatus.DELIVERED)),

    /** The user could have to do something. */
    PROBLEM(R.string.gateway_group_problem, MessageStatus.entries.filter { it.isProblem }.toSet()),

    CANCELED(R.string.gateway_group_canceled, setOf(MessageStatus.CANCELED)),
}

internal fun MessageStats.count(group: MessageGroup): Int = group.statuses.sumOf { this[it] }
