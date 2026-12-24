package app.opensms.core.model

/**
 * A SIM that can send messages.
 *
 * @property slot position in the phone, starting at 0. It identifies the SIM, because [subscriptionId] can change.
 */
data class SimCard(
    val slot: Int,
    val subscriptionId: Int,
    val name: String,
)
