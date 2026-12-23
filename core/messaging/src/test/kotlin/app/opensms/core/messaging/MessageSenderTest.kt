package app.opensms.core.messaging

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.FakeMessageStore
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageId
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.SimCard
import app.opensms.core.telephony.Handover
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MessageSenderTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val messaging = FakeMessaging(application)
    private val sender = messaging.sender

    @Before
    fun registerStore() {
        FakeMessageStore.register()
    }

    @Test
    fun `it sends the message with the chosen SIM`() =
        runTest {
            assertTrue(sender.send(RECIPIENT, "hello", SECOND_SIM))

            assertEquals(
                1,
                messaging.transport.sent
                    .single()
                    .simSlot,
            )
            assertEquals(listOf(MessageStatus.SUBMITTED), statuses())
        }

    @Test
    fun `sending again replaces the failed message`() =
        runTest {
            messaging.transport.handover = Handover.Rejected(FailureReason.INVALID_MESSAGE)
            sender.send(RECIPIENT, "hello", sim = null)
            assertEquals(listOf(MessageStatus.FAILED), statuses())

            messaging.transport.handover = Handover.Accepted
            assertTrue(sender.sendAgain(messages().single().id, SECOND_SIM))

            assertEquals(listOf("hello", "hello"), messaging.transport.sent.map { it.text })
            assertEquals(
                1,
                messaging.transport.sent
                    .last()
                    .simSlot,
            )
            assertEquals(listOf(MessageStatus.SUBMITTED), statuses())
        }

    @Test
    fun `the failed message stays if it cannot be sent again`() =
        runTest {
            messaging.transport.handover = Handover.Rejected(FailureReason.INVALID_MESSAGE)
            sender.send(RECIPIENT, "hello", sim = null)

            messaging.loseRole()

            assertFalse(sender.sendAgain(messages().single().id, sim = null))
            assertEquals(listOf(MessageStatus.FAILED), statuses())
        }

    @Test
    fun `an MMS or a deleted message cannot be sent again`() =
        runTest {
            assertFalse(sender.sendAgain(MessageId(MessageId.Type.MMS, 1), sim = null))
            assertFalse(sender.sendAgain(MessageId(MessageId.Type.SMS, 1), sim = null))
        }

    private suspend fun messages() =
        messaging.repositories.messages
            .messages(1, limit = 10)
            .first()

    private suspend fun statuses() = messages().map { it.status }

    private companion object {
        val RECIPIENT = MessageAddress("+15555550100")
        val SECOND_SIM = SimCard(slot = 1, subscriptionId = 2, name = "Work")
    }
}
