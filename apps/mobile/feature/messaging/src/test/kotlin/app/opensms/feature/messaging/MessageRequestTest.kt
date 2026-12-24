package app.opensms.feature.messaging

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MessageRequestTest {
    @Test
    fun `it reads the number and the text of a link`() {
        assertRequest("sms:+15555550100", listOf("+15555550100"), "")
        assertRequest(
            "smsto:%2B15555550100?body=see%20you%20at%205%20%26%20bye",
            listOf("+15555550100"),
            "see you at 5 & bye",
        )
        assertRequest("SMS://+15555550100/?body=hello", listOf("+15555550100"), "hello")
        assertRequest("sms:?body=hello", emptyList(), "hello")
        assertRequest("sms:+15555550100,+15555550101;+15555550102", List(3) { "+1555555010$it" }, "")
    }

    @Test
    fun `it reads the text that other apps add to the request`() {
        val request = intent("smsto:+15555550100").putExtra("sms_body", "hello").toMessageRequest()

        assertEquals("hello", request?.text)
    }

    @Test
    fun `other requests are ignored`() {
        assertNull(Intent(Intent.ACTION_MAIN).toMessageRequest())
        assertNull(intent("https://example.com/?body=hello").toMessageRequest())
    }

    @Test
    fun `only numbers can receive a message`() {
        assertEquals("+15555550100", " +15555550100 ".toRecipient()?.number?.value)
        listOf("", " ", "Ana", "ana@example.com").forEach { assertNull(it, it.toRecipient()) }
    }

    private fun assertRequest(
        link: String,
        recipients: List<String>,
        text: String,
    ) {
        val request = intent(link).toMessageRequest()!!
        assertEquals(link, recipients to text, request.recipients to request.text)
    }

    private fun intent(link: String) = Intent(Intent.ACTION_SENDTO, Uri.parse(link))
}
