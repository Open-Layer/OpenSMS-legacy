package app.opensms.core.model

/**
 * A message that is ready to be sent.
 *
 * It is not a data class on purpose: a generated `toString` would expose the text in logs.
 *
 * @property simSlot index of the SIM to use, or `null` for the default one.
 */
class OutgoingMessage(
    val id: String,
    val recipient: MessageAddress,
    val text: String,
    val simSlot: Int? = null,
) {
    override fun toString(): String = "OutgoingMessage(id=$id, recipient=$recipient, simSlot=$simSlot)"
}
