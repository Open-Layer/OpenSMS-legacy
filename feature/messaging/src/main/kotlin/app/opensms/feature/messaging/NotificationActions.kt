package app.opensms.feature.messaging

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput

/** What the user can do with the notification of a conversation. */
internal class NotificationActions(
    private val context: Context,
) {
    fun open(conversationId: Long): PendingIntent {
        val app = checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        return PendingIntent.getActivity(
            context,
            0,
            app.setData(link(conversationId)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun dismiss(conversationId: Long): PendingIntent = broadcast(DISMISS, conversationId, PendingIntent.FLAG_IMMUTABLE)

    fun markRead(conversationId: Long): NotificationCompat.Action =
        NotificationCompat.Action
            .Builder(
                R.drawable.ic_check,
                context.getString(R.string.notification_mark_read),
                broadcast(MARK_READ, conversationId, PendingIntent.FLAG_IMMUTABLE),
            ).setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()

    /** @param simulated the user must know that this build does not really send. */
    fun reply(
        conversationId: Long,
        simulated: Boolean,
    ): NotificationCompat.Action {
        val hint = if (simulated) R.string.send_simulated else R.string.send_placeholder
        return NotificationCompat.Action
            .Builder(
                R.drawable.ic_send,
                context.getString(R.string.notification_reply),
                // Android adds the text of the user to this intent, which only this app receives.
                broadcast(REPLY, conversationId, PendingIntent.FLAG_MUTABLE),
            ).addRemoteInput(RemoteInput.Builder(REPLY).setLabel(context.getString(hint)).build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            // Nobody else can send messages from a locked phone.
            .setAuthenticationRequired(true)
            .build()
    }

    private fun broadcast(
        action: String,
        conversationId: Long,
        flags: Int,
    ): PendingIntent {
        val intent = Intent(context, NotificationReceiver::class.java).setAction(action).setData(link(conversationId))
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or flags)
    }

    companion object {
        const val REPLY = "app.opensms.REPLY"
        const val MARK_READ = "app.opensms.MARK_READ"
        const val DISMISS = "app.opensms.DISMISS"
    }
}

/** Does what the user chose in a notification. */
internal suspend fun MessageNotifications.perform(intent: Intent) {
    val conversationId = intent.toConversationId() ?: return
    when (intent.action) {
        NotificationActions.REPLY -> {
            val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(NotificationActions.REPLY)
            reply(conversationId, text?.toString().orEmpty())
        }

        NotificationActions.MARK_READ -> {
            markRead(conversationId)
        }

        NotificationActions.DISMISS -> {
            dismiss(conversationId)
        }
    }
}

/** @return the conversation that the user opened from a notification, if any. */
fun Intent.toConversationId(): Long? = data?.takeIf { it.scheme == SCHEME }?.schemeSpecificPart?.toLongOrNull()

/** Android uses it to distinguish the intents of each conversation. */
private fun link(conversationId: Long): Uri = Uri.fromParts(SCHEME, conversationId.toString(), null)

private const val SCHEME = "conversation"
