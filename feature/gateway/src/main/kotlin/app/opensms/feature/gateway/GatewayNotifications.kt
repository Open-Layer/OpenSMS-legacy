package app.opensms.feature.gateway

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/** The permanent notification of the API. */
internal class GatewayNotifications(
    private val context: Context,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun create(status: GatewayStatus): Notification {
        val name = context.getString(R.string.gateway_channel)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_LOW))
        val stop =
            PendingIntent.getService(
                context,
                0,
                GatewayService.stopIntent(context),
                PendingIntent.FLAG_IMMUTABLE,
            )
        return NotificationCompat
            .Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_gateway)
            .setContentTitle(context.getString(R.string.gateway_notification))
            .setContentText(status.text())
            .setContentIntent(open())
            .addAction(0, context.getString(R.string.gateway_turn_off), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun update(status: GatewayStatus) {
        // When it is off, the service removes it.
        if (status != GatewayStatus.Off) manager.notify(ID, create(status))
    }

    private fun GatewayStatus.text(): String =
        when (this) {
            GatewayStatus.Off, GatewayStatus.Starting -> context.getString(R.string.gateway_starting)
            GatewayStatus.NoNetwork -> context.getString(R.string.gateway_no_network)
            is GatewayStatus.Running -> urls.joinToString()
            is GatewayStatus.PortInUse -> context.getString(R.string.gateway_port_in_use, port)
            GatewayStatus.Failed -> context.getString(R.string.gateway_failed)
        }

    private fun open(): PendingIntent {
        val app = checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        return PendingIntent.getActivity(context, 0, app.setAction(OPEN), PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val ID = 1
        const val OPEN = "app.opensms.OPEN_GATEWAY"
        private const val CHANNEL = "gateway"
    }
}

/** Whether the user touched the notification of the API. */
fun Intent.opensGateway(): Boolean = action == GatewayNotifications.OPEN
