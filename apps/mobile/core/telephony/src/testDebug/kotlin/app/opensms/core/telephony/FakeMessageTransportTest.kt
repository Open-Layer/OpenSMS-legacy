package app.opensms.core.telephony

import app.opensms.core.model.MessageAddress
import app.opensms.core.model.OutgoingMessage
import app.opensms.core.telephony.SendReport.Outcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class FakeMessageTransportTest {
    @Test
    fun `debug builds do not send real messages by default`() {
        assertFalse(BuildConfig.REAL_TRANSPORT)
    }

    @Test
    fun `it records the message and reports every part as sent and delivered`() =
        runTest {
            val reports = mutableListOf<SendReport>()
            val transport = FakeMessageTransport({ SendReportHandler { reports += it } }, this)
            val message = OutgoingMessage("id-1", MessageAddress("+15555550100"), "a".repeat(161))

            assertEquals(Handover.Accepted, transport.send(message, attempt = 1))
            advanceUntilIdle()

            assertEquals(listOf(message), transport.messages)
            assertEquals(
                listOf(0 to Outcome.Sent, 1 to Outcome.Sent, 0 to Outcome.Delivered, 1 to Outcome.Delivered),
                reports.map { it.part to it.outcome },
            )
        }
}
