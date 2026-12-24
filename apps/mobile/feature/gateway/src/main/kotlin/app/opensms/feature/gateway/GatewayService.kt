package app.opensms.feature.gateway

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import app.opensms.core.data.SimRecord
import app.opensms.core.messaging.ApiMessages
import app.opensms.core.messaging.SimPool
import app.opensms.core.model.SimStatus
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Keeps the API running while the app is not visible. */
@AndroidEntryPoint
internal class GatewayService : Service() {
    @Inject
    lateinit var gateway: Gateway

    @Inject
    lateinit var messages: ApiMessages

    @Inject
    lateinit var sims: SimPool

    @Inject
    lateinit var webhooks: WebhookSender

    @Inject
    lateinit var firebase: FirebaseLink

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val notifications by lazy { GatewayNotifications(this) }
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // Android requires the notification even if the service stops immediately.
        val shown = show(notifications.create(gateway.status.value, firebase.status.value))
        when {
            !shown -> stopSelf()

            // It also stops this service, which cancels everything else.
            intent?.action == STOP -> scope.launch { withContext(NonCancellable) { gateway.turnOff() } }

            else -> job = job ?: scope.launch { run() }
        }
        return if (shown && intent?.action != STOP) START_STICKY else START_NOT_STICKY
    }

    private suspend fun run() =
        coroutineScope {
            if (gateway.wanted()) {
                val others =
                    listOf(
                        launch { combine(gateway.status, firebase.status, ::Pair).collect(notifications::update) },
                        launch { paused().collect(notifications::showPaused) },
                        // Also without a network, because the messages were already accepted.
                        launch(Dispatchers.Default) { messages.serve() },
                        launch(Dispatchers.Default) { webhooks.run() },
                    )
                withContext(Dispatchers.Default) { gateway.run() }
                others.forEach { it.cancel() }
            }
            // Or OpenSMS is not the default app anymore. The API continues if it is again.
            stopSelf()
        }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun paused(): Flow<List<SimRecord>> =
        sims.summaries
            .map { list -> list.map { it.sim }.filter { it.status == SimStatus.PAUSED } }
            .distinctUntilChangedBy { list -> list.map { it.slot } }

    /** @return `false` if Android does not allow it now, for example after it stopped the app. */
    private fun show(notification: Notification): Boolean =
        try {
            // The type exists since Android 14.
            val known = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            val type = if (known) FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            ServiceCompat.startForeground(this, GatewayNotifications.ID, notification, type)
            true
        } catch (e: IllegalStateException) {
            Log.w("OpenSMS", "The API could not continue: ${e.javaClass.simpleName}")
            false
        }

    companion object {
        private const val STOP = "app.opensms.STOP_GATEWAY"

        fun intent(context: Context) = Intent(context, GatewayService::class.java)

        fun stopIntent(context: Context): Intent = intent(context).setAction(STOP)
    }
}
