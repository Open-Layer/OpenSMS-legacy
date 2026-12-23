package app.opensms.core.telephony

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton

/** Knows when the SIMs of the phone change, or lose the signal. */
@Singleton
class SimMonitor
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val sims: SimCards,
    ) {
        private val withoutService: MutableSet<Int> = ConcurrentHashMap.newKeySet()

        /**
         * @return whether the SIM has signal. If the phone did not say it, it is `true`: a message that fails can be
         *   sent again, but one that waits without a reason would never be sent.
         */
        fun hasService(subscriptionId: Int): Boolean = subscriptionId !in withoutService

        /**
         * Emits when something changes, while someone collects it. Only one collector is expected.
         *
         * It needs the permission to read the SIMs. Without it, it never emits.
         */
        @SuppressLint("MissingPermission") // [SimCards.known] checks it.
        val changes: Flow<Unit> =
            callbackFlow {
                val manager = context.getSystemService(SubscriptionManager::class.java)
                if (manager == null || !sims.known) {
                    awaitClose()
                    return@callbackFlow
                }
                val listeners = mutableMapOf<Int, () -> Unit>()
                val listener =
                    object : SubscriptionManager.OnSubscriptionsChangedListener() {
                        override fun onSubscriptionsChanged() {
                            val current = sims.active().map { it.subscriptionId }.toSet()
                            (listeners.keys - current).forEach {
                                listeners.remove(it)?.invoke()
                                withoutService -= it
                            }
                            (current - listeners.keys).forEach { id ->
                                listeners[id] = listen(id) { if (setService(id, it)) trySend(Unit) }
                            }
                            trySend(Unit)
                        }
                    }
                manager.register(listener, context.mainExecutor)
                awaitClose {
                    manager.removeOnSubscriptionsChangedListener(listener)
                    listeners.values.forEach { it() }
                    withoutService.clear()
                }
                // Before Android 11, the listener can only be created in this thread. The map does not need a lock.
            }.flowOn(context.mainExecutor.asCoroutineDispatcher())

        /** @return whether it changed. */
        private fun setService(
            subscriptionId: Int,
            state: ServiceState,
        ): Boolean = if (state.canSend()) withoutService.remove(subscriptionId) else withoutService.add(subscriptionId)

        /** @return how to stop listening. */
        private fun listen(
            subscriptionId: Int,
            onChange: (ServiceState) -> Unit,
        ): () -> Unit {
            val phone =
                context.getSystemService(TelephonyManager::class.java)?.createForSubscriptionId(subscriptionId)
                    ?: return {}
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val callback = ServiceCallback(onChange)
                phone.registerTelephonyCallback(context.mainExecutor, callback)
                val stop = { phone.unregisterTelephonyCallback(callback) }
                stop
            } else {
                phone.listenOld(onChange)
            }
        }

        @Suppress("DEPRECATION") // The new one exists since Android 12.
        private fun TelephonyManager.listenOld(onChange: (ServiceState) -> Unit): () -> Unit {
            val listener =
                object : PhoneStateListener(context.mainExecutor) {
                    override fun onServiceStateChanged(state: ServiceState?) {
                        state?.let(onChange)
                    }
                }
            listen(listener, PhoneStateListener.LISTEN_SERVICE_STATE)
            return { listen(listener, PhoneStateListener.LISTEN_NONE) }
        }

        @SuppressLint("MissingPermission")
        private fun SubscriptionManager.register(
            listener: SubscriptionManager.OnSubscriptionsChangedListener,
            executor: Executor,
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                addOnSubscriptionsChangedListener(executor, listener)
            } else {
                @Suppress("DEPRECATION")
                addOnSubscriptionsChangedListener(listener)
            }
        }
    }

@RequiresApi(Build.VERSION_CODES.S)
private class ServiceCallback(
    private val onChange: (ServiceState) -> Unit,
) : TelephonyCallback(),
    TelephonyCallback.ServiceStateListener {
    override fun onServiceStateChanged(state: ServiceState) = onChange(state)
}

/** Some networks only have data, and their messages use it. */
internal fun ServiceState.canSend(): Boolean =
    state == ServiceState.STATE_IN_SERVICE ||
        (
            state != ServiceState.STATE_POWER_OFF && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                networkRegistrationInfoList.any { it.isRegistered }
        )
