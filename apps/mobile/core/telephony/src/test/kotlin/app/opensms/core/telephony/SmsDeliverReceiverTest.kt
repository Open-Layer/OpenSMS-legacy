package app.opensms.core.telephony

import android.content.Intent
import android.provider.Telephony.Sms.Intents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SmsDeliverReceiverTest {
    @Test
    fun `it joins the parts of a long message in order`() {
        val sms = intent(pdu("¡Hola, ", 1, 2), pdu("mañana! 👋", 2, 2)).putExtra("subscription", 2).toIncomingSms(9)!!

        assertEquals("¡Hola, mañana! 👋", sms.text)
        assertEquals("+15555550100", sms.sender?.value)
        assertEquals(2, sms.subscriptionId)
        assertEquals(1_798_113_600_000, sms.sentAt)
        assertEquals(9, sms.receivedAt)
    }

    @Test
    fun `it accepts a message without SIM`() {
        assertNull(intent(pdu("hello", 1, 1)).toIncomingSms(9)!!.subscriptionId)
    }

    @Test
    fun `it ignores an intent without messages`() {
        assertNull(Intent(Intents.SMS_DELIVER_ACTION).toIncomingSms(9))
    }

    private fun intent(vararg pdus: ByteArray) =
        Intent(Intents.SMS_DELIVER_ACTION).putExtra("pdus", pdus).putExtra("format", "3gpp")

    /** An SMS-DELIVER of 3GPP TS 23.040 from +15555550100, sent on 2026-12-24 at 12:00 UTC, in UCS-2. */
    private fun pdu(
        text: String,
        part: Int,
        total: Int,
    ): ByteArray {
        val header = byteArrayOf(0x05, 0x00, 0x03, 0x2A, total.toByte(), part.toByte())
        val body = header + text.toByteArray(Charsets.UTF_16BE)
        val prefix = "00" + "44" + "0B91" + "5155550501F0" + "00" + "08" + "62214221000000"
        return prefix.chunked(2).map { it.toInt(16).toByte() }.toByteArray() + body.size.toByte() + body
    }
}
