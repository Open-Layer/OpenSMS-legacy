package app.opensms.core.messaging

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Wakes the app up to continue with the queue, even if the phone is idle. The time is approximate. */
internal class QueueAlarm
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        private val alarms = context.getSystemService(AlarmManager::class.java)

        /** @param time in milliseconds, or `null` if there is nothing to wait for. */
        fun set(time: Long?) {
            val intent =
                PendingIntent.getBroadcast(
                    context,
                    0,
                    Intent(context, QueueReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            if (time == null) {
                alarms.cancel(intent)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent)
            }
        }
    }
