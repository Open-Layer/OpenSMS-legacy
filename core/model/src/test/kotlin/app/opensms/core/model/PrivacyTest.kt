package app.opensms.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class PrivacyTest {
    @Test
    fun `the text of an address hides the number`() {
        assertEquals("***00", MessageAddress("+15555550100").toString())
    }

    @Test
    fun `the text of a short address shows nothing`() {
        assertEquals("***", MessageAddress("5550").toString())
    }

    @Test
    fun `a blank address is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { MessageAddress(" ") }
    }

    @Test
    fun `the text of a message hides the content and the number`() {
        val message = OutgoingMessage("id-1", MessageAddress("+15555550100"), "secret content")

        assertFalse(message.toString().contains("secret"))
        assertFalse(message.toString().contains("5555550100"))
    }

    @Test
    fun `the text of an incoming message hides the content and the number`() {
        val message = IncomingSms(MessageAddress("+15555550100"), "secret content", 1, 2, 1)

        assertFalse(message.toString().contains("secret"))
        assertFalse(message.toString().contains("5555550100"))
    }
}
