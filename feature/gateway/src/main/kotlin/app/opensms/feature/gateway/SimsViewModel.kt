package app.opensms.feature.gateway

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.data.SimSummary
import app.opensms.core.messaging.SendingOptions
import app.opensms.core.messaging.SendingSettings
import app.opensms.core.messaging.SimPool
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the user can change of the SIMs. */
internal interface SimActions {
    fun enable(
        slot: Int,
        enabled: Boolean,
    )

    fun rename(
        slot: Int,
        name: String,
    )

    fun resume(slot: Int)

    /** @param hours that a message waits for a SIM. */
    fun setWait(hours: Int)
}

@HiltViewModel
internal class SimsViewModel
    @Inject
    constructor(
        private val pool: SimPool,
        private val settings: SendingSettings,
    ) : ViewModel(),
        SimActions {
        /** It reads the phone first, because the API may have been off until now. */
        val sims: StateFlow<List<SimSummary>?> = pool.summaries.onStart { pool.all() }.whileVisible(this)

        val wait: StateFlow<Int> =
            settings.options
                .map { it.simWait }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), SendingOptions().simWait)

        override fun enable(
            slot: Int,
            enabled: Boolean,
        ) {
            viewModelScope.launch { pool.enable(slot, enabled) }
        }

        override fun rename(
            slot: Int,
            name: String,
        ) {
            viewModelScope.launch { pool.rename(slot, name) }
        }

        override fun resume(slot: Int) {
            viewModelScope.launch { pool.resume(slot) }
        }

        override fun setWait(hours: Int) {
            viewModelScope.launch { settings.setSimWait(hours) }
        }
    }
