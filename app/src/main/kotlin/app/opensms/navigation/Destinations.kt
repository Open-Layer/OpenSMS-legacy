package app.opensms.navigation

import android.content.Intent
import androidx.navigation3.runtime.NavKey
import app.opensms.feature.gateway.MessageGroup
import app.opensms.feature.gateway.opensGateway
import app.opensms.feature.messaging.toConversationId
import app.opensms.feature.messaging.toMessageRequest
import kotlinx.serialization.Serializable

/** The list of conversations. */
@Serializable
data object Conversations : NavKey

/**
 * To choose who to write to.
 *
 * @property recipients who another app wants to write to, if any.
 * @property text what another app wants to write, if anything.
 */
@Serializable
data class NewMessage(
    val recipients: List<String> = emptyList(),
    val text: String = "",
) : NavKey

/**
 * The messages of a conversation.
 *
 * @property text what another app wants to write, if anything.
 * @property foundSmsId the message that the user was looking for, if any.
 */
@Serializable
data class Conversation(
    val id: Long,
    val text: String = "",
    val foundSmsId: Long? = null,
) : NavKey

@Serializable
data object Search : NavKey

@Serializable
data object Settings : NavKey

/** The state of the API. */
@Serializable
data object Gateway : NavKey

/** Where the API is, and what keeps it there. */
@Serializable
data object GatewayConnection : NavKey

/** The requests that come from outside the network. */
@Serializable
data object GatewayFirebase : NavKey

/** Who can use the API, and what they can do. */
@Serializable
data object GatewayAccess : NavKey

/** How the phone sends the messages of the API, and with which SIMs. */
@Serializable
data object GatewaySending : NavKey

/** The requests that the API accepted. */
@Serializable
data object Operations : NavKey

@Serializable
data class Operation(
    val id: String,
) : NavKey

/** @property group the only ones to show at first, or `null` for all of them. */
@Serializable
data class ApiMessages(
    val group: MessageGroup? = null,
) : NavKey

@Serializable
data class ApiMessage(
    val id: String,
) : NavKey

@Serializable
data object SecurityLog : NavKey

/** The systems that know what happens to the messages. */
@Serializable
data object Webhooks : NavKey

/** @property id the one to change, or `null` for a new one. */
@Serializable
data class Webhook(
    val id: String? = null,
) : NavKey

/** What the systems of the user received. */
@Serializable
data object Deliveries : NavKey

/** How to use the API. */
@Serializable
data object ApiDocs : NavKey

/** What happened to the messages of the API. */
@Serializable
data object Events : NavKey

/** @return the screen that a notification or another app wants to open, if any. */
internal fun Intent.toDestination(): NavKey? {
    // From the recent apps, Android repeats the intent that opened the app the last time.
    if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    return Gateway.takeIf { opensGateway() }
        ?: toConversationId()?.let { Conversation(it) }
        ?: toMessageRequest()?.let { NewMessage(it.recipients, it.text) }
}
