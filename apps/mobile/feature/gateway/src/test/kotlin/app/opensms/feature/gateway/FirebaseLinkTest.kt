package app.opensms.feature.gateway

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.AuditAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** Google is simulated. */
@RunWith(RobolectricTestRunner::class)
class FirebaseLinkTest {
    private val gateway = TestGateway(ApplicationProvider.getApplicationContext<Application>())
    private val settings = gateway.firebase
    private val registry = TestRegistry()
    private val link = FirebaseLink(settings, gateway.settings, registry)

    @Test
    fun `it does nothing until the user turns it on`() =
        run {
            gateway.settings.update { it.copy(enabled = true) }
            settings.update { it.copy(project = PROJECT) }
            link.status.first { it == FirebaseStatus.OFF }

            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { settings.update { FirebaseSetup(enabled = true) } }
            }
            assertTrue(registry.calls.isEmpty())
        }

    @Test
    fun `the phone has an address while it is on, and the security log says it`() =
        run {
            turnOn()
            assertEquals("address of my-sms", settings.setup.first { it.address != null }.address)
            link.status.first { it == FirebaseStatus.READY }

            settings.update { it.copy(enabled = false) }
            settings.setup.first { it.address == null }

            assertEquals(FirebaseStatus.OFF, link.status.value)
            assertEquals(listOf("register my-sms", "unregister my-sms"), registry.calls)
            val events =
                gateway.repositories.audit
                    .events(limit = 10)
                    .first()
            val actions = events.map { it.action to it.detail }.filter { it.second != null }
            assertEquals(
                listOf(AuditAction.FIREBASE_OFF to "my-sms", AuditAction.FIREBASE_ON to "my-sms"),
                actions,
            )
        }

    @Test
    fun `nothing arrives while the API is off`() =
        run {
            turnOn()
            link.status.first { it == FirebaseStatus.READY }

            gateway.settings.update { it.copy(enabled = false) }
            settings.setup.first { it.address == null }
            assertEquals(FirebaseStatus.OFF, link.status.value)

            gateway.settings.update { it.copy(enabled = true) }
            link.status.first { it == FirebaseStatus.READY }
            assertEquals("address of my-sms", settings.read().address)
        }

    @Test
    fun `it says that the phone does not have the services of Google`() =
        run {
            registry.available = false

            turnOn()
            link.status.first { it == FirebaseStatus.NOT_AVAILABLE }

            assertTrue(registry.calls.isEmpty())
        }

    @Test
    fun `without internet it says it, and it can be turned off`() =
        run {
            turnOn()
            link.status.first { it == FirebaseStatus.READY }
            registry.online = false

            settings.update { it.copy(enabled = false) }
            link.status.first { it == FirebaseStatus.OFF }
            settings.update { it.copy(enabled = true) }
            link.status.first { it == FirebaseStatus.FAILED }

            // It is still registered, so it has to try to turn it off the next time.
            assertEquals("address of my-sms", settings.read().address)
        }

    @Test
    fun `the app forgets the project`() =
        run {
            turnOn()
            link.status.first { it == FirebaseStatus.READY }

            link.forget()

            assertEquals(FirebaseSetup(), settings.read())
            assertNull(settings.read().project)
            assertEquals("unregister my-sms", registry.calls.last())
        }

    private suspend fun turnOn() {
        gateway.settings.update { it.copy(enabled = true) }
        settings.update { it.copy(enabled = true, project = PROJECT) }
    }

    /** With the link working, as in the app. */
    private fun run(block: suspend () -> Unit) =
        runBlocking {
            val working = CoroutineScope(Dispatchers.Default).launch { link.run() }
            withTimeout(TIMEOUT) { block() }
            working.cancelAndJoin()
        }

    private class TestRegistry : FirebaseRegistry {
        val calls = CopyOnWriteArrayList<String>()

        @Volatile var available = true

        @Volatile var online = true

        override fun available() = available

        override suspend fun register(project: FirebaseProject): String {
            if (!online) throw IOException("SERVICE_NOT_AVAILABLE")
            calls += "register ${project.id}"
            return "address of ${project.id}"
        }

        override suspend fun unregister(project: FirebaseProject) {
            if (!online) throw IOException("SERVICE_NOT_AVAILABLE")
            calls += "unregister ${project.id}"
        }
    }

    private companion object {
        val PROJECT = FirebaseProject("my-sms", "123456789012", "1:123456789012:android:b", "key-b")
        const val TIMEOUT = 20_000L
    }
}
