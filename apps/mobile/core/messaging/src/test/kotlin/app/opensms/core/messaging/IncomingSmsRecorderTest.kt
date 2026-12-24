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
    private val announced = mutableListOf<Long>()
    private var calls = 0

    @Test
    fun `it stores the message once and announces it`() =
        runTest {
            recorder { 7 }.onSms(sms)

            assertEquals(1, calls)
            assertEquals(listOf(7L), announced)
        }

    @Test
    fun `it tries again after an error or a rejection`() =
        runTest {
            recorder { call -> if (call == 1) error("full") else 7L.takeIf { call == 3 } }.onSms(sms)

            assertEquals(3, calls)
            assertEquals(listOf(7L), announced)
        }

    @Test
    fun `it stops after three attempts, and does not announce a message that is not stored`() =
        runTest {
            recorder { null }.onSms(sms)

            assertEquals(3, calls)
            assertEquals(emptyList<Long>(), announced)
        }

    private fun recorder(result: (Int) -> Long?) =
        IncomingSmsRecorder(
            save = { result(++calls) },
            listener =
                object : IncomingMessageListener {
                    override suspend fun onStored(smsId: Long) {
                        announced += smsId
                    }
                },
        )
}
