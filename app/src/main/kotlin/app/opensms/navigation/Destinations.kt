package app.opensms.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The list of conversations. */
@Serializable
data object Conversations : NavKey

/** The messages of a conversation. */
@Serializable
data class Conversation(
    val id: Long,
) : NavKey
