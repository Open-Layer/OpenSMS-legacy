package app.opensms.navigation

import androidx.navigation3.runtime.NavKey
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
 */
@Serializable
data class Conversation(
    val id: Long,
    val text: String = "",
) : NavKey
