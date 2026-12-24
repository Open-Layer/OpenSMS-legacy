package app.opensms.feature.messaging

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.provider.Telephony.Sms
import android.telephony.SubscriptionManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.MessagingStyle
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.ContactNames
import app.opensms.core.data.FakeContacts
import app.opensms.core.data.FakeMessageStore
import app.opensms.core.messaging.FakeMessaging
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSubscriptionManager

@RunWith(RobolectricTestRunner::class)
class MessageNotificationsTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val manager = application.getSystemService(NotificationManager::class.java)
    private val provider = FakeMessageStore.register()
    private val contacts = FakeContacts.register(application)
    private val messaging = FakeMessaging(application)
    private val messages = messaging.repositories.messages
    private val notifications =
        MessageNotifications(application, messages, ContactNames(application), messaging.sender)

    @Before
    fun addContact() {
        contacts[ANA] = "Ana"
    }

    /** The screen that the notifications open is in another module. */
    @Before
    fun addLauncher() {
        val launcher = ComponentName(application, "Launcher")
        shadowOf(application.packageManager).apply {
            addActivityIfNotPresent(launcher)
            addIntentFilterForActivity(
                launcher,
                IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
            )
        }
    }

    @Test
    fun `the messages of a conversation share a notification`() =
        runTest {
            receive(ANA, "hello")
            receive(LUIS, "hi")
            receive(ANA, "are you there?")

            val (ana, luis) =
                manager.activeNotifications
                    .map { it.notification }
                    .sortedBy { it.texts().size }
                    .reversed()
            assertEquals(listOf("hello", "are you there?"), ana.texts())
            assertEquals("Ana", ana.senders().first())
            assertEquals(listOf("hi"), luis.texts())
            assertEquals(LUIS, luis.senders().single())
            assertEquals(2, manager.activeNotifications.size)
        }

    @Test
    fun `the lock screen can hide who writes and what`() =
        runTest {
            receive(ANA, "secret")

            val notification = current()
            assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
            val public = notification.publicVersion.extras
            assertEquals(
                application.getString(R.string.notification_hidden),
                public.getString(Notification.EXTRA_TITLE),
            )
            assertNull(public.getCharSequence(Notification.EXTRA_TEXT))
        }

    @Test
    fun `the conversation that the user is reading is not notified`() =
        runTest {
            notifications.setVisible(1, true)
            receive(ANA, "hello")
            assertEquals(0, manager.activeNotifications.size)

            receive(LUIS, "hi")
            assertEquals(listOf("hi"), current().texts())

            notifications.setVisible(1, false)
            receive(ANA, "bye")
            assertEquals(2, manager.activeNotifications.size)
        }

    @Test
    fun `the messages of a dismissed notification are not repeated, but are still unread`() =
        runTest {
            receive(ANA, "hello")

            perform(current().deleteIntent)
            assertTrue(requireNotNull(messages.conversation(1).first()).unread)

            receive(ANA, "are you there?")
            assertEquals(listOf("are you there?"), current().texts())
        }

    @Test
    fun `marking as read removes the notification`() =
        runTest {
            receive(ANA, "hello")

            perform(action(R.string.notification_mark_read).actionIntent)

            assertEquals(0, manager.activeNotifications.size)
            assertFalse(requireNotNull(messages.conversation(1).first()).unread)
        }

    @Test
    fun `an answer goes through the queue and appears in the notification`() =
        runTest {
            receive(ANA, "hello")

            reply("on my way")

            assertEquals(listOf(ANA to "on my way"), messaging.sent.map { it.recipient.value to it.text })
            assertEquals(listOf("hello", "on my way"), current().texts())
            assertNull(current().senders().last())
            assertFalse(requireNotNull(messages.conversation(1).first()).unread)

            reply("wait for me")
            assertEquals(listOf("hello", "on my way", "wait for me"), current().texts())
            assertEquals(2, messaging.sent.size)

            receive(ANA, "ok")
            assertEquals(listOf("ok"), current().texts())
        }

    @Test
    fun `an answer uses the SIM that received the message`() =
        runTest {
            shadowOf(application).grantPermissions(Manifest.permission.READ_PHONE_STATE)
            val sims = shadowOf(application.getSystemService(SubscriptionManager::class.java))
            sims.setActiveSubscriptionInfos(sim(id = 1, slot = 0), sim(id = 2, slot = 1))

            receive(ANA, "to the second one", subscriptionId = 2)
            reply("hello")
            receive(ANA, "to one that is not in the phone anymore", subscriptionId = 3)
            reply("hello again")

            assertEquals(listOf(1, 0), messaging.sent.map { it.simSlot })
        }

    @Test
    fun `a test version says that the answers are not really sent`() =
        runTest {
            receive(ANA, "hello")

            val hint = action(R.string.notification_reply).remoteInputs.single().label
            assertEquals(application.getString(R.string.send_simulated), hint)
        }

    @Test
    fun `an answer that is not accepted keeps its text`() =
        runTest {
            receive(ANA, "hello")
            messaging.loseRole()

            reply("on my way")

            assertEquals(0, messaging.sent.size)
            val extras = current().extras
            assertEquals(
                application.getString(R.string.notification_not_sent),
                extras.getString(Notification.EXTRA_TITLE),
            )
            assertEquals("on my way", extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        }

    @Test
    fun `it is not possible to answer to a sender with letters`() =
        runTest {
            receive("BANK", "your code")

            val titles = current().actions.map { it.title }
            assertEquals(listOf(application.getString(R.string.notification_mark_read)), titles)
        }

    @Test
    fun `an error in the store does not close the app`() =
        runTest {
            val id = insert(ANA, "hello")
            provider.failQueries = true

            notifications.onStored(id)

            assertEquals(0, manager.activeNotifications.size)
        }

    private suspend fun receive(
        sender: String,
        text: String,
        subscriptionId: Int = -1,
    ) = notifications.onStored(insert(sender, text, subscriptionId))

    private fun sim(
        id: Int,
        slot: Int,
    ) = ShadowSubscriptionManager.SubscriptionInfoBuilder
        .newBuilder()
        .setId(id)
        .setSimSlotIndex(slot)
        .buildSubscriptionInfo()

    private suspend fun reply(text: String) {
        val action = action(R.string.notification_reply)
        assertTrue(action.isAuthenticationRequired)
        val intent = shadowOf(action.actionIntent).savedIntent
        val results = Bundle().apply { putCharSequence(NotificationActions.REPLY, text) }
        val input = RemoteInput.Builder(NotificationActions.REPLY).build()
        RemoteInput.addResultsToIntent(arrayOf(input), intent, results)
        notifications.perform(intent)
    }

    private suspend fun perform(pending: PendingIntent) {
        val intent: Intent = shadowOf(pending).savedIntent
        notifications.perform(intent)
    }

    private fun current(): Notification = manager.activeNotifications.single().notification

    private fun action(title: Int) = current().actions.single { it.title == application.getString(title) }

    private fun Notification.style(): MessagingStyle =
        requireNotNull(NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(this))

    private fun Notification.texts() = style().messages.map { it.text.toString() }

    private fun Notification.senders() = style().messages.map { it.person?.name?.toString() }

    private var date = 0L

    private fun insert(
        address: String,
        text: String,
        subscriptionId: Int = -1,
    ): Long {
        val values =
            ContentValues().apply {
                put(Sms.ADDRESS, address)
                put(Sms.BODY, text)
                put(Sms.DATE, ++date)
                put(Sms.SUBSCRIPTION_ID, subscriptionId)
            }
        return ContentUris.parseId(requireNotNull(application.contentResolver.insert(Sms.CONTENT_URI, values)))
    }

    private companion object {
        const val ANA = "+15555550100"
        const val LUIS = "+15555550101"
    }
}
