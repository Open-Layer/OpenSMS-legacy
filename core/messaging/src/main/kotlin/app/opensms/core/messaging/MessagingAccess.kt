package app.opensms.core.messaging

import app.opensms.core.telephony.SmsRole
import app.opensms.core.telephony.SmsRoleStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

/** Whether OpenSMS is the default messaging app. Without it, nothing can send or read messages. */
class MessagingAccess
    @Inject
    constructor(
        private val role: SmsRole,
    ) {
        val allowed: Boolean get() = role.status == SmsRoleStatus.HELD

        /** Emits at the start, and each time that Android announces a change. */
        val changes: Flow<Boolean> = role.changes.map { allowed }.onStart { emit(allowed) }
    }
