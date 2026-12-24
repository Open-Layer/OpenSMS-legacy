package app.opensms.core.model

/**
 * A message of the message store.
 *
 * @property text `null` if it is an MMS, which cannot be shown yet.
 * @property date when it was sent or received, in milliseconds.
 * @property status `null` if it is an incoming message.
 * @property failure why it was not sent, if OpenSMS knows it.
 * @property subscriptionId the Android identifier of the SIM that received or sent it, if known.
 */
data class Message(
    val id: MessageId,
    val text: String?,
    val date: Long,
    val status: MessageStatus? = null,
    val failure: FailureReason? = null,
    val subscriptionId: Int? = null,
) {
    val incoming: Boolean get() = status == null

    /** Without the text, so that an accidental log does not expose it. */
    override fun toString(): String = "Message(id=$id, status=$status, failure=$failure)"
}

/** SMS and MMS have separate identifiers in the message store. */
data class MessageId(
    val type: Type,
    val value: Long,
) {
    enum class Type { SMS, MMS }
}
