package app.opensms.core.messaging

import app.opensms.core.data.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * How to send the messages. Only the phone can change it.
 *
 * @property interval seconds between two SMS of a request with many people.
 * @property attempts how many times to try, if the phone could not send the message.
 * @property simWait hours that a message of the API waits for a SIM that can send it.
 */
data class SendingOptions(
    val interval: Int = 10,
    val attempts: Int = 5,
    val simWait: Int = 24,
) {
    companion object {
        val INTERVALS = 1..3_600
        val ATTEMPTS = 1..10
        val SIM_WAITS = 1..168
    }
}

class SendingSettings
    @Inject
    constructor(
        private val store: SettingsStore,
    ) {
        /** It emits again after each change. */
        val options: Flow<SendingOptions> =
            store.all.map { all ->
                val default = SendingOptions()
                SendingOptions(
                    interval = all[INTERVAL]?.toIntOrNull() ?: default.interval,
                    attempts = all[ATTEMPTS]?.toIntOrNull() ?: default.attempts,
                    simWait = all[SIM_WAIT]?.toIntOrNull() ?: default.simWait,
                )
            }

        suspend fun read(): SendingOptions = options.first()

        suspend fun setInterval(seconds: Int) {
            require(seconds in SendingOptions.INTERVALS) { "The interval is not valid" }
            store.save(INTERVAL, seconds.toString())
        }

        suspend fun setAttempts(attempts: Int) {
            require(attempts in SendingOptions.ATTEMPTS) { "The number of attempts is not valid" }
            store.save(ATTEMPTS, attempts.toString())
        }

        suspend fun setSimWait(hours: Int) {
            require(hours in SendingOptions.SIM_WAITS) { "The number of hours is not valid" }
            store.save(SIM_WAIT, hours.toString())
        }

        private companion object {
            const val INTERVAL = "bulk_interval"
            const val ATTEMPTS = "max_attempts"
            const val SIM_WAIT = "sim_wait_hours"
        }
    }
