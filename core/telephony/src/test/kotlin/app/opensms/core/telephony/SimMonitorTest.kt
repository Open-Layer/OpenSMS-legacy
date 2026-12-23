package app.opensms.core.telephony

import android.Manifest.permission.READ_PHONE_STATE
import android.app.Application
import android.telephony.ServiceState
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper.shadowMainLooper
import org.robolectric.shadows.ShadowSubscriptionManager.SubscriptionInfoBuilder

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SimMonitorTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val monitor = SimMonitor(application, SimCards(application))
    private val phone = application.getSystemService(TelephonyManager::class.java)
    private var changes = 0

    @Test
    fun `it knows when a SIM loses its signal and when it recovers`() =
        runTest {
            shadowOf(application).grantPermissions(READ_PHONE_STATE)
            shadowOf(phone).setTelephonyManagerForSubscriptionId(ID, phone)
            insert(sim())
            val job = launch(UnconfinedTestDispatcher(testScheduler)) { monitor.changes.collect { changes++ } }
            shadowMainLooper().idle()
            assertTrue(monitor.hasService(ID))

            changes = 0
            setState(ServiceState.STATE_POWER_OFF)
            assertFalse(monitor.hasService(ID))
            assertEquals(1, changes)
            // The same state again is not a change.
            setState(ServiceState.STATE_OUT_OF_SERVICE)
            assertEquals(1, changes)
            setState(ServiceState.STATE_IN_SERVICE)
            assertTrue(monitor.hasService(ID))
            assertEquals(2, changes)

            insert()
            assertEquals(3, changes)
            job.stop()
        }

    @Test
    fun `without the permission it does not listen`() =
        runTest {
            val job = launch(UnconfinedTestDispatcher(testScheduler)) { monitor.changes.collect { changes++ } }
            insert(sim())

            assertEquals(0, changes)
            assertTrue(monitor.hasService(ID))
            job.stop()
        }

    /** It stops listening in the main thread, which [runTest] keeps busy while it waits for the end. */
    private fun Job.stop() {
        cancel()
        shadowMainLooper().idle()
        assertTrue(isCompleted)
    }

    private fun setState(state: Int) {
        shadowOf(phone).setServiceState(ServiceState().apply { this.state = state })
        shadowMainLooper().idle()
    }

    private fun insert(vararg sims: SubscriptionInfo) {
        shadowOf(application.getSystemService(SubscriptionManager::class.java)).setActiveSubscriptionInfos(*sims)
        shadowMainLooper().idle()
    }

    private fun sim(): SubscriptionInfo =
        SubscriptionInfoBuilder
            .newBuilder()
            .setId(ID)
            .setSimSlotIndex(0)
            .setDisplayName("SIM")
            .buildSubscriptionInfo()

    private companion object {
        const val ID = 5
    }
}
