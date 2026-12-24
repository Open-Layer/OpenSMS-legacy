package app.opensms.core.messaging

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** Makes the queue continue at its time, although the phone is idle. */
@Singleton
internal class QueueTimer
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val clock: Clock,
    ) {
        private val alarms = context.getSystemService(AlarmManager::class.java)
        private val lock =
            context
                .getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "opensms:queue")
                // Each call replaces the time of the previous one.
                .apply { setReferenceCounted(false) }

        val now: Long get() = clock.millis()

        /**
         * Wakes the app up. Android can delay it up to one hour, and more if the phone is idle.
         *
         * @param time in milliseconds, or `null` if there is nothing to wait for.
         * @param exact without that delay, if the user turned off the battery optimization for OpenSMS.
         */
        fun setAlarm(
            time: Long?,
            exact: Boolean = false,
        ) {
            val intent =
                PendingIntent.getBroadcast(
                    context,
                    0,
                    Intent(context, QueueReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            if (time == null) {
                alarms.cancel(intent)
            } else if (exact && canBeExact()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent)
            }
        }

        /** Since Android 12, it needs a permission, except for the apps without battery optimization. */
        private fun canBeExact(): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

        /** For the short waits between two messages, because the alarms can be several minutes late. */
        @SuppressLint("WakelockTimeout") // It always has one, but lint does not recognize it.
        fun keepAwake(millis: Long) = lock.acquire(millis + MARGIN)

        private companion object {
            /** Time to send a message after the wait. Without another one, the phone can sleep again. */
            const val MARGIN = 10_000L
        }
    }
