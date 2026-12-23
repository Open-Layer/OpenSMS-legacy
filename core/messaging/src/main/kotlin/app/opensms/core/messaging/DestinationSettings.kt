package app.opensms.core.messaging

import app.opensms.core.data.AuditLog
import app.opensms.core.data.SettingsStore
import app.opensms.core.model.AuditAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject

/** Where the clients of the API can send. Only the phone can change it. See docs/adr/0019-no-sending-limits.md. */
class DestinationSettings
    @Inject
    constructor(
        private val store: SettingsStore,
        private val audit: AuditLog,
        private val clock: Clock,
    ) {
        /** Whether they can write to short codes and to premium numbers. */
        val specialNumbers: Flow<Boolean> = store.all.map { it[SPECIAL_NUMBERS].toBoolean() }.distinctUntilChanged()

        suspend fun allowSpecialNumbers(allowed: Boolean) {
            store.save(SPECIAL_NUMBERS, allowed.toString())
            val action = if (allowed) AuditAction.SPECIAL_NUMBERS_ON else AuditAction.SPECIAL_NUMBERS_OFF
            audit.add(action, clock.millis())
        }

        private companion object {
            const val SPECIAL_NUMBERS = "special_numbers"
        }
    }
