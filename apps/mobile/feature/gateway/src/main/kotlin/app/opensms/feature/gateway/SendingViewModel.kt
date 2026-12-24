package app.opensms.feature.gateway

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.messaging.DestinationSettings
import app.opensms.core.messaging.SendingOptions
import app.opensms.core.messaging.SendingSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** How the phone sends the messages of the API. */
@HiltViewModel
internal class SendingViewModel
    @Inject
    constructor(
        private val settings: SendingSettings,
        private val destinations: DestinationSettings,
    ) : ViewModel() {
        val options: StateFlow<SendingOptions> =
            settings.options.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), SendingOptions())
        val specialNumbers: StateFlow<Boolean> =
            destinations.specialNumbers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

        fun setInterval(seconds: Int) {
            viewModelScope.launch { settings.setInterval(seconds) }
        }

        fun setAttempts(attempts: Int) {
            viewModelScope.launch { settings.setAttempts(attempts) }
        }

        fun allowSpecialNumbers(allowed: Boolean) {
            viewModelScope.launch { destinations.allowSpecialNumbers(allowed) }
        }
    }
