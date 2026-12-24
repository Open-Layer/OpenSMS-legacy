package app.opensms.core.model

/**
 * An SMS that has just arrived, with all its parts joined.
 *
 * It is not a data class on purpose: a generated `toString` would expose the text in logs.
 *
 * @property sender `null` if the network did not identify the sender.
 * @property sentAt when the message center received it, in milliseconds.
 * @property receivedAt when the phone received it, in milliseconds.
 * @property subscriptionId the Android identifier of the SIM that received it, if known.
 */
class IncomingSms(
    val sender: MessageAddress?,
    val text: String,
    val sentAt: Long,
    val receivedAt: Long,
    val subscriptionId: Int?,
) {
    override fun toString(): String = "IncomingSms(sender=$sender, subscriptionId=$subscriptionId)"
}
