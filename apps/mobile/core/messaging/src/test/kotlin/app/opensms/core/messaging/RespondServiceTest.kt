package app.opensms.core.messaging

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RespondServiceTest {
    @Test
    fun `it reads who called`() {
        assertEquals("+15555550100", recipient("smsto:%2B15555550100"))
        assertEquals("+15555550100", recipient("sms:+15555550100?body=ignored"))
    }

    @Test
    fun `a hidden or invalid caller has no recipient`() {
        listOf("smsto:", "smsto:BANK").forEach { assertNull(it, recipient(it)) }
        assertNull(Intent().recipient())
    }

    private fun recipient(link: String) = Intent(Intent.ACTION_SENDTO, Uri.parse(link)).recipient()?.value
}
