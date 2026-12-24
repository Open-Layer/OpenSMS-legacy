package app.opensms.core.telephony

import android.content.Context
import android.telephony.TelephonyManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The emergency numbers that the phone knows: the ones of the country, the network and the SIMs. */
class EmergencyNumbers
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        operator fun contains(number: String): Boolean =
            try {
                context.getSystemService(TelephonyManager::class.java)?.isEmergencyNumber(number) == true
            } catch (_: IllegalStateException) {
                // The phone service of Android is not working now.
                false
            } catch (_: UnsupportedOperationException) {
                // The device cannot make calls.
                false
            }
    }
