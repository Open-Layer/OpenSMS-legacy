package app.opensms.core.messaging

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * How much the clients of the API can send. The parts of a long message count separately.
 *
 * @property sim for each SIM in 30 minutes.
 * @property simDay for each SIM in 24 hours.
 * @property recipient for each person in 10 minutes.
 * @property specialNumbers whether they can write to short codes and to premium numbers.
 */
data class SendLimits(
    val sim: Int = 25,
    val simDay: Int = 200,
    val recipient: Int = 5,
    val specialNumbers: Boolean = false,
) {
    init {
        require(sim in RANGE && simDay in RANGE && recipient in RANGE) { "The limit is not valid" }
    }

    companion object {
        /** There is always a limit, because a stolen token could spend the money of the user. */
        val RANGE = 1..1_000
    }
}

/** Only the phone can change them, never the API. See docs/adr/0012-abuse-prevention-and-rate-limiting.md. */
@Singleton
class SendLimitSettings
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val file = context.getSharedPreferences("send_limits", Context.MODE_PRIVATE)
        private val _limits = MutableStateFlow(read())
        val limits: StateFlow<SendLimits> = _limits

        @Synchronized
        fun update(change: (SendLimits) -> SendLimits) {
            val limits = change(_limits.value)
            file.edit {
                putInt(SIM, limits.sim)
                putInt(SIM_DAY, limits.simDay)
                putInt(RECIPIENT, limits.recipient)
                putBoolean(SPECIAL_NUMBERS, limits.specialNumbers)
            }
            _limits.value = limits
        }

        private fun read(): SendLimits {
            val default = SendLimits()
            return SendLimits(
                sim = file.getInt(SIM, default.sim),
                simDay = file.getInt(SIM_DAY, default.simDay),
                recipient = file.getInt(RECIPIENT, default.recipient),
                specialNumbers = file.getBoolean(SPECIAL_NUMBERS, default.specialNumbers),
            )
        }

        private companion object {
            const val SIM = "sim"
            const val SIM_DAY = "sim_day"
            const val RECIPIENT = "recipient"
            const val SPECIAL_NUMBERS = "special_numbers"
        }
    }
