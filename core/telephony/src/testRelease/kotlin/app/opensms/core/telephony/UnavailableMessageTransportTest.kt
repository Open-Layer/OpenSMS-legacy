package app.opensms.core.telephony

import app.opensms.core.model.MessageAddress
import app.opensms.core.model.OutgoingMessage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class UnavailableMessageTransportTest {
    @Test
    fun `it never reports a message as sent`() =
        runTest {
            val message = OutgoingMessage("id-1", MessageAddress("+15555550100"), "hello")

            assertEquals(
                SendResult.Failed(FailureReason.TRANSPORT_UNAVAILABLE),
                UnavailableMessageTransport().send(message),
            )
        }
}
