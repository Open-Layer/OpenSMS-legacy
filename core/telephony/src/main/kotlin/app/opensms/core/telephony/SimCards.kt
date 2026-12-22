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
import javax.inject.Inject

/** The SIMs of the phone. Without the permission to read them, messages use the default one of Android. */
class SimCards
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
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

        /** The SIM that Android uses for messages, or the first one if the user did not choose any. */
        fun default(): SimCard? {
            val sims = active()
            return sims.find { it.subscriptionId == SubscriptionManager.getDefaultSmsSubscriptionId() }
                ?: sims.firstOrNull()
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
            if (context.checkSelfPermission(READ_PHONE_STATE) == PERMISSION_GRANTED) {
                context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty()
            } else {
                emptyList()
            }
    }
