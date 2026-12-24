package app.opensms.feature.gateway

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import app.opensms.core.data.SimRecord

/** The permanent notification of the API. */
internal class GatewayNotifications(
    private val context: Context,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun create(
        status: GatewayStatus,
        firebase: FirebaseStatus,
    ): Notification {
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
            .setContentText(status.text(firebase))
            .setContentIntent(open())
            .addAction(0, context.getString(R.string.gateway_turn_off), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun update(current: Pair<GatewayStatus, FirebaseStatus>) {
        val (status, firebase) = current
        // When it is off, the service removes it.
        if (status != GatewayStatus.Off) manager.notify(ID, create(status, firebase))
    }

    /** @param sims the ones that OpenSMS stopped using because of their failures. */
    fun showPaused(sims: List<SimRecord>) {
        if (sims.isEmpty()) {
            manager.cancel(PAUSED_ID)
            return
        }
        val name = context.getString(R.string.gateway_paused_channel)
        manager.createNotificationChannel(
            NotificationChannel(PAUSED_CHANNEL, name, NotificationManager.IMPORTANCE_DEFAULT),
        )
        val names = sims.joinToString { context.getString(R.string.gateway_sim, it.slot + 1) }
        val detail = context.getString(R.string.gateway_sim_paused_detail)
        val notification =
            NotificationCompat
                .Builder(context, PAUSED_CHANNEL)
                .setSmallIcon(R.drawable.ic_gateway)
                .setContentTitle(context.getString(R.string.gateway_paused_title, names))
                .setContentText(detail)
                .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
                .setContentIntent(open())
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .build()
        manager.notify(PAUSED_ID, notification)
    }

    /** Without Wi-Fi, the requests of Firebase can still arrive. */
    @StringRes
    private fun noNetwork(firebase: FirebaseStatus): Int =
        if (firebase == FirebaseStatus.READY) R.string.gateway_firebase_only else R.string.gateway_no_network

    private fun GatewayStatus.text(firebase: FirebaseStatus): String =
        when (this) {
            GatewayStatus.Off, GatewayStatus.Starting -> context.getString(R.string.gateway_starting)
            GatewayStatus.NoNetwork -> context.getString(noNetwork(firebase))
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
        private const val PAUSED_ID = 2
        private const val PAUSED_CHANNEL = "gateway_paused"
    }
}

/** Whether the user touched the notification of the API. */
fun Intent.opensGateway(): Boolean = action == GatewayNotifications.OPEN
