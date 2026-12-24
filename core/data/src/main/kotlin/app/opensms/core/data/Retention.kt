package app.opensms.core.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject

/**
 * Deletes the data of the API when it is too old. See docs/adr/0022-api-keys-and-retention.md.
 *
 * It never deletes the SMS of the phone, which belong to the user.
 */
class Retention
    @Inject
    internal constructor(
        private val settings: SettingsStore,
        private val operations: OperationDao,
        private val keys: ApiKeyDao,
        private val audit: AuditDao,
        private val deliveries: DeliveryDao,
    ) {
        /** For how many days OpenSMS keeps it. */
        val days: Flow<Int> =
            settings.all.map { it[DAYS]?.toIntOrNull()?.coerceIn(RANGE) ?: DEFAULT }.distinctUntilChanged()

        suspend fun setDays(days: Int) {
            require(days in RANGE) { "The number of days is not valid" }
            settings.save(DAYS, days.toString())
        }

        /** Works until it is cancelled, also while nobody uses the API. A change of the days applies immediately. */
        suspend fun run(clock: Clock) {
            days.collectLatest {
                while (true) {
                    deleteOld(clock.millis())
                    delay(PERIOD)
                }
            }
        }

        suspend fun deleteOld(now: Long) {
            val days = days.first()
            val limit = now - days * DAY
            // First, because an operation waits for its deliveries.
            deliveries.deleteBefore(now - minOf(days, DELIVERY_DAYS) * DAY)
            operations.deleteOperations(limit)
            operations.deleteWrittenMessages(limit)
            // An operation says which key it used, so the key goes after it.
            keys.deleteRevoked(limit)
            audit.deleteBefore(limit)
        }

        companion object {
            const val DEFAULT = 30
            val RANGE = 1..365
            private const val DAYS = "retention_days"

            /** The log of the webhooks only helps to find recent problems. */
            private const val DELIVERY_DAYS = 7
            private const val PERIOD = 3_600_000L
            private const val DAY = 24 * PERIOD
        }
    }
