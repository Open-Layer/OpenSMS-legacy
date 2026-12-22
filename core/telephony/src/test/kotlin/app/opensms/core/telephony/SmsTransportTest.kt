package app.opensms.core.telephony

import android.Manifest.permission.READ_PHONE_STATE
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.OutgoingMessage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSmsManager
import org.robolectric.shadows.ShadowSubscriptionManager
import org.robolectric.shadows.ShadowSubscriptionManager.SubscriptionInfoBuilder

/** Robolectric records the calls to Android. Nothing is sent. */
@RunWith(RobolectricTestRunner::class)
class SmsTransportTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val sims = SimCards(application)
    private val transport = SmsTransport(application, sims)

    @Before
    fun twoSims() {
        shadowOf(application).grantPermissions(READ_PHONE_STATE)
        shadowOf(application.getSystemService(SubscriptionManager::class.java))
            .setActiveSubscriptionInfos(sim(slot = 1, id = 8), sim(slot = 0, id = 5))
        ShadowSubscriptionManager.setDefaultSmsSubscriptionId(8)
    }

    @Test
    fun `it sends through the SIM of the selected slot`() =
        runTest {
            assertEquals(Handover.Accepted, transport.send(message(simSlot = 0), attempt = 1))

            val sent = sentThrough(5)
            assertEquals("+15555550100", sent.destinationAddress)
            assertEquals(listOf("hello"), sent.parts)
            assertNull(sentThroughOrNull(8))
        }

    @Test
    fun `without a selected SIM it uses the default one`() =
        runTest {
            transport.send(message(simSlot = null), attempt = 1)

            assertEquals(listOf("hello"), sentThrough(8).parts)
        }

    @Test
    fun `it does not use another SIM if the selected one is missing`() =
        runTest {
            val result = transport.send(message(simSlot = 3), attempt = 1)

            assertEquals(Handover.Rejected(FailureReason.SIM_UNAVAILABLE), result)
        }

    @Test
    fun `each part has its own reports, linked to the message and the attempt`() =
        runTest {
            transport.send(message(text = "a".repeat(161), simSlot = 0), attempt = 2)

            val sent = sentThrough(5)
            val expected = listOf(ReportKey("id-1", 2, 0, 2), ReportKey("id-1", 2, 1, 2))
            assertEquals(expected, sent.sentIntents.map { ReportKey.from(it.saved().data) })
            assertEquals(expected, sent.deliveryIntents.map { ReportKey.from(it.saved().data) })
            assertEquals(4, (sent.sentIntents + sent.deliveryIntents).distinct().size)
        }

    @Test
    fun `the SIMs are listed by slot`() {
        assertEquals(listOf(0 to 5, 1 to 8), sims.active().map { it.slot to it.subscriptionId })
        assertEquals(1, sims.default()?.slot)
    }

    @Test
    fun `without permission the SIMs are not listed and the default one still works`() =
        runTest {
            shadowOf(application).denyPermissions(READ_PHONE_STATE)

            assertEquals(emptyList<Any>(), sims.active())
            assertEquals(Handover.Accepted, transport.send(message(simSlot = null), attempt = 1))
        }

    private fun message(
        text: String = "hello",
        simSlot: Int?,
    ) = OutgoingMessage("id-1", MessageAddress("+15555550100"), text, simSlot)

    private fun sim(
        slot: Int,
        id: Int,
    ) = SubscriptionInfoBuilder
        .newBuilder()
        .setId(
            id,
        ).setSimSlotIndex(slot)
        .setDisplayName("SIM $slot")
        .buildSubscriptionInfo()

    private fun sentThrough(subscriptionId: Int): ShadowSmsManager.TextMultipartParams =
        sentThroughOrNull(subscriptionId)!!

    private fun sentThroughOrNull(subscriptionId: Int): ShadowSmsManager.TextMultipartParams? =
        shadowOf(application.getSystemService(SmsManager::class.java).createForSubscriptionId(subscriptionId))
            .lastSentMultipartTextMessageParams

    private fun PendingIntent.saved(): Intent = shadowOf(this).savedIntent
}
