package app.opensms.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageAddressTest {
    @Test
    fun `phone numbers and short codes are numbers`() {
        listOf("+15555550100", "(555) 555-0100", "555.555.0100", "12345").forEach {
            assertTrue(it, MessageAddress(it).isNumber)
        }
    }

    @Test
    fun `senders with letters or symbols are not numbers`() {
        listOf("BANK", "Unknown", "555CALL", "+", "()", "*123#", "ana@example.com").forEach {
            assertFalse(it, MessageAddress(it).isNumber)
        }
    }
}
