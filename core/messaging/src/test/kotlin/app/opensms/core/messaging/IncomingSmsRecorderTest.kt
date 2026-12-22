package app.opensms.core.messaging

import app.opensms.core.model.IncomingSms
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IncomingSmsRecorderTest {
    private val sms = IncomingSms(null, "hello", 1, 2, null)
    private var calls = 0

    @Test
    fun `it stores the message once`() =
        runTest {
            recorder { true }.onSms(sms)

            assertEquals(1, calls)
        }

    @Test
    fun `it tries again after an error or a rejection`() =
        runTest {
            recorder { call -> if (call == 1) error("full") else call == 3 }.onSms(sms)

            assertEquals(3, calls)
        }

    @Test
    fun `it stops after three attempts`() =
        runTest {
            recorder { false }.onSms(sms)

            assertEquals(3, calls)
        }

    private fun recorder(result: (Int) -> Boolean) = IncomingSmsRecorder { result(++calls) }
}
