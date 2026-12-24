package app.opensms.feature.messaging

import app.opensms.core.messaging.MessageSender
import app.opensms.core.model.SimCard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * @property selected the SIM that sends the next message, or `null` if there is none.
 * @property multiple whether the phone can have more than one SIM, so that the user wants to know which one it is.
 */
internal data class SimChoice(
    val sims: List<SimCard> = emptyList(),
    val selected: SimCard? = null,
    val multiple: Boolean = false,
)

/** Keeps the SIM that the user chose while they write. */
internal class SimSelection(
    private val sender: MessageSender,
) {
    private val _choice = MutableStateFlow(SimChoice())
    val choice: StateFlow<SimChoice> = _choice

    /** The SIMs can change while the app is not visible. Keeps the choice of the user if it is still possible. */
    fun check() {
        val sims = sender.sims()
        _choice.update { choice ->
            SimChoice(
                sims = sims,
                selected = sims.find { it.slot == choice.selected?.slot } ?: sender.defaultSim(),
                multiple = sender.simsByIdentifier().isNotEmpty(),
            )
        }
    }

    fun select(sim: SimCard) = _choice.update { it.copy(selected = sim) }
}
