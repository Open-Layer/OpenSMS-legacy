package app.opensms.core.model

/**
 * A conversation of the message store.
 *
 * @property recipients the other ends. It is empty if the store does not know them.
 * @property snippet text of the last message, or `null` if it is an MMS.
 * @property date when the last message was sent or received, in milliseconds.
 */
data class Conversation(
    val id: Long,
    val recipients: List<MessageAddress>,
    val snippet: String?,
    val date: Long,
    val unread: Boolean,
) {
    /** Without the text, so that an accidental log does not expose it. */
    override fun toString(): String = "Conversation(id=$id, recipients=$recipients)"
}
