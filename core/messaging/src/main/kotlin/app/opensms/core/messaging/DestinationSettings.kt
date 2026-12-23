package app.opensms.core.messaging

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Where the clients of the API can send. Only the phone can change it. See docs/adr/0019-no-sending-limits.md. */
@Singleton
class DestinationSettings
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        // The first versions also had limits here. With the same name, the user does not have to choose again.
        private val file = context.getSharedPreferences("send_limits", Context.MODE_PRIVATE)
        private val _specialNumbers = MutableStateFlow(file.getBoolean(SPECIAL_NUMBERS, false))

        /** Whether they can write to short codes and to premium numbers. */
        val specialNumbers: StateFlow<Boolean> = _specialNumbers

        @Synchronized
        fun allowSpecialNumbers(allowed: Boolean) {
            file.edit { putBoolean(SPECIAL_NUMBERS, allowed) }
            _specialNumbers.value = allowed
        }

        private companion object {
            const val SPECIAL_NUMBERS = "special_numbers"
        }
    }
