package app.opensms.core.telephony

import android.Manifest.permission.READ_PHONE_STATE
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import app.opensms.core.model.SimCard
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject

/** The SIMs of the phone. Without the permission to read them, messages use the default one of Android. */
class SimCards
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        /** Whether OpenSMS can read the SIMs. */
        val known: Boolean get() = context.checkSelfPermission(READ_PHONE_STATE) == PERMISSION_GRANTED

        /** Whether the phone can have more than one SIM, even if it has only one now. */
        val multiple: Boolean
            get() {
                val phone = context.getSystemService(TelephonyManager::class.java) ?: return false
                return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    phone.supportedModemCount > 1
                } else {
                    @Suppress("DEPRECATION")
                    phone.phoneCount > 1
                }
            }

        /** The SIMs that are ready, in the order of their slots. */
        fun active(): List<SimCard> =
            subscriptions()
                .map { SimCard(it.simSlotIndex, it.subscriptionId, it.displayName?.toString().orEmpty()) }
                .sortedBy { it.slot }

        /** As [active], with what each SIM says about itself. */
        fun details(): List<SimDetails> =
            subscriptions()
                .map {
                    SimDetails(
                        slot = it.simSlotIndex,
                        subscriptionId = it.subscriptionId,
                        name = it.displayName?.toString().orEmpty(),
                        operator = it.carrierName?.toString()?.ifBlank { null },
                        number = numberOf(it),
                    )
                }.sortedBy { it.slot }

        /** Many carriers do not write it in the SIM. The default messaging app does not need another permission. */
        @Suppress("DEPRECATION")
        private fun numberOf(sim: SubscriptionInfo): String? =
            try {
                sim.number?.ifBlank { null }
            } catch (_: SecurityException) {
                null
            }

        /** The SIM that Android uses for messages, or the first one if the user did not choose any. */
        fun default(): SimCard? {
            val sims = active()
            return sims.find { it.subscriptionId == SubscriptionManager.getDefaultSmsSubscriptionId() }
                ?: sims.firstOrNull()
        }

        /**
         * To complete the numbers that do not have the code of the country.
         *
         * @param slot `null` for the default SIM.
         * @return the ISO code of the country of the SIM, such as `HN`, or `null` if it is unknown.
         */
        fun country(slot: Int?): String? {
            val phone = context.getSystemService(TelephonyManager::class.java) ?: return null
            val sim = subscriptionId(slot)?.let(phone::createForSubscriptionId) ?: phone
            val country = sim.simCountryIso.orEmpty().ifEmpty { sim.networkCountryIso.orEmpty() }
            return country.uppercase(Locale.ROOT).ifEmpty { null }
        }

        /** @return `null` if there is no SIM ready in that slot. */
        internal fun subscriptionId(slot: Int?): Int? =
            if (slot == null) {
                default()?.subscriptionId
                    ?: SubscriptionManager
                        .getDefaultSmsSubscriptionId()
                        .takeIf(SubscriptionManager::isValidSubscriptionId)
            } else {
                active().find { it.slot == slot }?.subscriptionId
            }

        @SuppressLint("MissingPermission") // Checked in the first line, in a way that lint does not recognize.
        private fun subscriptions(): List<SubscriptionInfo> =
            if (known) {
                context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty()
            } else {
                emptyList()
            }
    }

/**
 * A SIM that is in the phone.
 *
 * It is not a data class on purpose: a generated `toString` would expose the number in logs.
 *
 * @property name the one that the user sees in Android.
 * @property number `null` if the SIM does not have it.
 */
class SimDetails(
    val slot: Int,
    val subscriptionId: Int,
    val name: String,
    val operator: String?,
    val number: String?,
)
