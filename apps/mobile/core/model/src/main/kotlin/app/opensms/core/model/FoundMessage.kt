package app.opensms.core.model

/** A message that contains what the user looks for. */
data class FoundMessage(
    val conversationId: Long,
    val message: Message,
)
