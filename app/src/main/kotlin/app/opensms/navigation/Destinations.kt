package app.opensms.navigation

import android.content.Intent
import androidx.navigation3.runtime.NavKey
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

/** The settings of the API. */
@Serializable
data object Gateway : NavKey

/** Who sent messages through the API. */
@Serializable
data object GatewayActivity : NavKey

/** How much the clients of the API can send. */
@Serializable
data object GatewayLimits : NavKey

/** @return the screen that a notification or another app wants to open, if any. */
internal fun Intent.toDestination(): NavKey? {
    // From the recent apps, Android repeats the intent that opened the app the last time.
    if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    return Gateway.takeIf { opensGateway() }
        ?: toConversationId()?.let { Conversation(it) }
        ?: toMessageRequest()?.let { NewMessage(it.recipients, it.text) }
}
