package app.opensms.feature.gateway

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.net.InetAddress
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class GatewayTokenTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val clock = TestClock()
    private val token = GatewayToken(application, clock)

    @Test
    fun `there is no token until the user creates it`() {
        assertNull(token.createdAt.value)
        assertFalse(token.matches(""))
    }

    @Test
    fun `it has 256 random bits`() {
        val first = token.create()

        // 32 bytes in base 64.
        assertTrue(first.matches(Regex("[A-Za-z0-9_-]{43}")))
        assertNotEquals(first, token.create())
    }

    @Test
    fun `it is still valid when the app starts again`() {
        val value = token.create()

        val restarted = GatewayToken(application, clock)

        assertTrue(restarted.matches(value))
        assertFalse(restarted.matches(value.dropLast(1)))
        assertEquals(clock.now, restarted.createdAt.value)
    }

    @Test
    fun `the phone does not keep it`() {
        val value = token.create()

        val files = File(application.applicationInfo.dataDir).walk().filter { it.isFile }.map { it.readText() }

        assertTrue(files.any { "created_at" in it })
        assertFalse(files.any { value in it })
    }

    @Test
    fun `old attempts are forgotten`() {
        val attempts = FailedAttempts(clock)
        val address = InetAddress.getByName("192.168.1.20")

        repeat(9) { attempts.add(address) }
        clock.now += FailedAttempts.BLOCK
        attempts.add(address)

        assertNull(attempts.blockOf(address))
    }

    @Test
    fun `the block is only for one address`() {
        val attempts = FailedAttempts(clock)
        val address = InetAddress.getByName("192.168.1.20")

        repeat(FailedAttempts.MAX_ATTEMPTS) { attempts.add(address) }

        assertEquals(Duration.ofMinutes(15), attempts.blockOf(address))
        assertNull(attempts.blockOf(InetAddress.getByName("192.168.1.21")))
    }
}
