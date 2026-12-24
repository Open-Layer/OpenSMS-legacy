package app.opensms.core.telephony

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

enum class SmsRoleStatus {
    /** OpenSMS is the default messaging app. */
    HELD,

    NOT_HELD,

    /** This phone or profile does not allow changing the messaging app. */
    UNAVAILABLE,
}

/**
 * The default messaging role of Android.
 *
 * The user can remove it at any time, so check [status] before reading, receiving or sending messages,
 * and collect [changes] in anything that keeps running.
 */
class SmsRole
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val roleManager = context.getSystemService(RoleManager::class.java)

        val status: SmsRoleStatus
            get() =
                smsRoleStatus(
                    available = roleManager.isRoleAvailable(RoleManager.ROLE_SMS),
                    held = roleManager.isRoleHeld(RoleManager.ROLE_SMS),
                )

        /** Emits the new status when Android announces that OpenSMS got or lost the role. */
        val changes: Flow<SmsRoleStatus> = SmsRoleChangeReceiver.changes.map { status }

        /** Opens the system dialog. It must be started for a result. */
        fun requestIntent(): Intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
    }

internal fun smsRoleStatus(
    available: Boolean,
    held: Boolean,
): SmsRoleStatus =
    when {
        !available -> SmsRoleStatus.UNAVAILABLE
        held -> SmsRoleStatus.HELD
        else -> SmsRoleStatus.NOT_HELD
    }
