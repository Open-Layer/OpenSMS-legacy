package app.opensms.core.telephony

import org.junit.Assert.assertEquals
import org.junit.Test

class SmsRoleStatusTest {
    @Test
    fun `the role is held only when Android says so`() {
        assertEquals(SmsRoleStatus.HELD, smsRoleStatus(available = true, held = true))
        assertEquals(SmsRoleStatus.NOT_HELD, smsRoleStatus(available = true, held = false))
    }

    @Test
    fun `a role that is not available is never held`() {
        assertEquals(SmsRoleStatus.UNAVAILABLE, smsRoleStatus(available = false, held = true))
        assertEquals(SmsRoleStatus.UNAVAILABLE, smsRoleStatus(available = false, held = false))
    }
}
