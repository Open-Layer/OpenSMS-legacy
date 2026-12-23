package app.opensms.core.telephony

import android.app.Activity
import android.telephony.SmsManager
import android.telephony.SmsMessage
import app.opensms.core.telephony.SendReport.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SendOutcomeTest {
    @Test
    fun `only the success code means sent`() {
        assertEquals(Outcome.Sent, sendOutcome(Activity.RESULT_OK))
        assertTrue((0..200).all { sendOutcome(it) is Outcome.Failed })
    }

    @Test
    fun `a message is retried only if Android did not try to send it`() {
        listOf(
            SmsManager.RESULT_ERROR_NO_SERVICE,
            SmsManager.RESULT_ERROR_RADIO_OFF,
            SmsManager.RESULT_RIL_SIM_ABSENT,
        ).forEach { assertTrue(isTemporary(it)) }
        listOf(
            SmsManager.RESULT_ERROR_GENERIC_FAILURE,
            SmsManager.RESULT_ERROR_LIMIT_EXCEEDED,
            SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
            SmsManager.RESULT_NETWORK_REJECT,
            SmsManager.RESULT_SMS_SEND_RETRY_FAILED,
        ).forEach { assertFalse(isTemporary(it)) }
    }

    @Test
    fun `a report of a pending or failed delivery does not mean delivered`() {
        assertEquals(Outcome.Delivered, deliveryOutcome(SmsMessage.FORMAT_3GPP, 0x00))
        assertNull(deliveryOutcome(SmsMessage.FORMAT_3GPP, 0x20))
        assertEquals(Outcome.Undelivered, deliveryOutcome(SmsMessage.FORMAT_3GPP, 0x40))
        assertEquals(Outcome.Delivered, deliveryOutcome(SmsMessage.FORMAT_3GPP2, 0x00020000))
        assertNull(deliveryOutcome(SmsMessage.FORMAT_3GPP2, 0x02000000))
        assertEquals(Outcome.Undelivered, deliveryOutcome(SmsMessage.FORMAT_3GPP2, 0x03000000))
    }

    private fun isTemporary(resultCode: Int) = (sendOutcome(resultCode) as Outcome.Failed).reason.temporary
}
