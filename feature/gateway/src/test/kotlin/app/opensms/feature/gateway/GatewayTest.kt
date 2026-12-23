package app.opensms.feature.gateway

import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.messaging.FakeMessaging
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GatewayTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val messaging = FakeMessaging(application)
    private val settings = GatewaySettings(application)
    private val token = GatewayToken(application, TestClock())
    private val api =
        GatewayApi(
            GatewayAccess(token, FailedAttempts(TestClock())),
            PhoneApi(application, messaging.api, messaging.repositories.operations),
            MessagesApi(messaging.api, messaging.repositories.operations),
            HistoryApi(messaging.history, GatewaySettings(application)),
        )
    private val gateway =
        Gateway(application, settings, LocalNetworks(application), messaging.access, token, api)

    @Test
    fun `it is off by default`() {
        assertEquals(GatewayOptions(false, 8080, vpn = false, startOnBoot = false), settings.options.value)
        gateway.resume()
        assertNull(shadowOf(application).nextStartedService)
    }

    @Test
    fun `it cannot be on without a token`() {
        assertThrows(IllegalStateException::class.java) { gateway.turnOn() }
        assertFalse(gateway.wanted)
    }

    @Test
    fun `the user turns it on, and it is remembered`() {
        token.create()
        gateway.turnOn()

        assertEquals(GatewayService::class.java.name, shadowOf(application).nextStartedService.component?.className)
        assertTrue(GatewaySettings(application).options.value.enabled)
    }

    @Test
    fun `after a reboot it continues only if the user wants it`() {
        token.create()
        gateway.turnOn()
        reboot()
        assertFalse(GatewaySettings(application).options.value.enabled)

        gateway.turnOn()
        settings.update { it.copy(startOnBoot = true) }
        reboot()
        assertTrue(GatewaySettings(application).options.value.enabled)
    }

    @Test
    fun `it does not start if OpenSMS is not the default app`() {
        token.create()
        messaging.loseRole()

        gateway.turnOn()

        assertFalse(gateway.wanted)
        assertNull(shadowOf(application).nextStartedService)
    }

    @Test
    fun `without a network it waits`() =
        runTest {
            val running = launch(UnconfinedTestDispatcher(testScheduler)) { gateway.run() }

            assertEquals(GatewayStatus.NoNetwork, gateway.status.first { it != GatewayStatus.Starting })

            running.cancel()
            running.join()
            assertEquals(GatewayStatus.Off, gateway.status.value)
        }

    @Test
    fun `it ends when OpenSMS is not the default app anymore`() =
        runTest {
            messaging.loseRole()

            gateway.run()

            assertEquals(GatewayStatus.Off, gateway.status.value)
        }

    @Test
    fun `the port must be one that Android allows`() {
        assertThrows(IllegalArgumentException::class.java) { settings.update { it.copy(port = 80) } }
        assertEquals(GatewayOptions.DEFAULT_PORT, settings.options.value.port)
    }

    private fun reboot() {
        val resolver = application.contentResolver
        val boots = Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT, 0)
        Settings.Global.putInt(resolver, Settings.Global.BOOT_COUNT, boots + 1)
    }
}
