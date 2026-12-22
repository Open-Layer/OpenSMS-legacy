package app.opensms.core.telephony

import app.opensms.core.model.MessageAddress
import app.opensms.core.model.OutgoingMessage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class FakeMessageTransportTest {
    @Test
    fun `it records the message and reports it as sent`() =
        runTest {
            val transport = FakeMessageTransport()
            val message = OutgoingMessage("id-1", MessageAddress("+15555550100"), "hello")

            assertEquals(SendResult.Sent, transport.send(message))
            assertEquals(listOf(message), transport.messages)
        }
}
