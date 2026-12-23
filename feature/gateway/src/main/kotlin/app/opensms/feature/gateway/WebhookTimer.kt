package app.opensms.feature.gateway

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** Waits for the next attempt, although the phone sleeps. */
@Singleton
internal class WebhookTimer
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val clock: Clock,
    ) {
        private val alarms = context.getSystemService(AlarmManager::class.java)
        private val rings = MutableStateFlow(0)
        private val lock =
            context
                .getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "opensms:webhooks")
                // Each call replaces the time of the previous one.
                .apply { setReferenceCounted(false) }

        val now: Long get() = clock.millis()

        /** Keeps the phone awake while an event is sent. */
        @SuppressLint("WakelockTimeout") // It always has one, but lint does not recognize it.
        fun keepAwake(millis: Long = MARGIN) = lock.acquire(millis)

        /** @param id each one has its own alarm. A long wait can end some minutes late. */
        suspend fun waitUntil(
            time: Long,
            id: String,
        ) {
            val wait = time - now
            if (wait in 1..SHORT) keepAwake(wait + MARGIN)
            if (wait > SHORT) alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent(id))
            // The clock of the coroutines stops while the phone sleeps, so the alarm also has to end the wait.
            while (time > now) withTimeoutOrNull(time - now) { rings.first { time <= now } }
        }

        fun ring() {
            keepAwake()
            rings.update { it + 1 }
        }

        private fun intent(id: String): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                id.hashCode(),
                Intent(context, WebhookReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private companion object {
            /** The alarms can be several minutes late, so they are not for the short waits. */
            const val SHORT = 30_000L

            /** Time to start, and to send one event. */
            const val MARGIN = 30_000L
        }
    }

/** The alarm of the next attempt. */
@AndroidEntryPoint
internal class WebhookReceiver : BroadcastReceiver() {
    @Inject
    lateinit var timer: WebhookTimer

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) = timer.ring()
}
