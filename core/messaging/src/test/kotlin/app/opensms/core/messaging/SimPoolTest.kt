package app.opensms.core.messaging

import android.Manifest.permission.READ_PHONE_STATE
import android.app.AlarmManager
import android.app.Application
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.FakeMessageStore
import app.opensms.core.data.MessageFilter
import app.opensms.core.data.Operation
import app.opensms.core.data.SimRecord
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.SimCard
import app.opensms.core.model.SimStatus
import app.opensms.core.telephony.SendReport
import app.opensms.core.telephony.SendReport.Outcome
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSubscriptionManager.SubscriptionInfoBuilder
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class SimPoolTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private var now = Instant.parse("2026-01-01T00:00:00Z")
    private val clock =
        object : Clock() {
            override fun instant() = now

            override fun getZone(): ZoneId = ZoneOffset.UTC

            override fun withZone(zone: ZoneId) = this
        }
    private val messaging = FakeMessaging(application, clock = clock)
    private val api = messaging.api
    private val pool = messaging.pool
    private val operations = messaging.repositories.operations
    private val slots get() = messaging.sent.map { it.simSlot }

    @Before
    fun twoSims() {
        FakeMessageStore.register()
        shadowOf(application).grantPermissions(READ_PHONE_STATE)
        insert(FIRST, SECOND)
        messaging.queue.apiOpen = true
    }

    @Test
    fun `the SIMs take turns, and each one has its own pace`() =
        runTest {
            val operation = send(people(6))

            pass(0)
            assertEquals(listOf(0, 1), slots)
            pass(9_999)
            assertEquals(2, slots.size)
            pass(1)
            assertEquals(listOf(0, 1, 0, 1), slots)
            pass(10_000)

            assertEquals(listOf(0, 1, 0, 1, 0, 1), slots)
            val attempts = messages(operation).flatMap { operations.attempts(it.id) }
            assertEquals(listOf(0, 1, 0, 1, 0, 1), attempts.map { it.simSlot })
        }

    @Test
    fun `the requests with one message take turns too`() =
        runTest {
            repeat(4) {
                send(people(1))
                pass(1_000)
            }

            assertEquals(listOf(0, 1, 0, 1), slots)
        }

    @Test
    fun `a request can ask for a SIM`() =
        runTest {
            send(people(2), slot = 1)
            pass(10_000)

            assertEquals(listOf(1, 1), slots)
        }

    @Test
    fun `the API does not use the SIMs that the user turned off, but the user does`() =
        runTest {
            pool.enable(slot = 0, enabled = false)

            send(people(2))
            pass(10_000)
            assertEquals(listOf(1, 1), slots)
            assertEquals(SendResult.Rejected.SIM_DISABLED, api.send(request(people(1), slot = 0)))

            messaging.queue.enqueue(MessageAddress("+15555550150"), "hello", SimCard(0, FIRST.subscriptionId, "A"))
            assertEquals(listOf(1, 1, 0), slots)
        }

    @Test
    fun `it does not accept a request for a SIM that is not there`() =
        runTest {
            assertEquals(SendResult.Rejected.SIM_UNAVAILABLE, api.send(request(people(1), slot = 2)))

            insert(FIRST)

            assertEquals(SendResult.Rejected.SIM_UNAVAILABLE, api.send(request(people(1), slot = 1)))
            assertEquals(listOf(SimStatus.AVAILABLE, SimStatus.ABSENT), pool.all().map { it.status })
        }

    @Test
    fun `if a SIM disappears, the other one continues`() =
        runTest {
            send(people(4))
            pass(0)

            insert(SECOND)
            pass(30_000)

            assertEquals(listOf(0, 1, 1, 1), slots)
        }

    @Test
    fun `a message for a SIM waits for it, and another one does not replace it`() =
        runTest {
            val operation = send(people(1), slot = 0)
            insert(SECOND)

            pass(HOUR)
            assertEquals(emptyList<Int>(), slots)
            assertEquals(MessageStatus.QUEUED, messages(operation).single().status)
            assertEquals(Duration.ofMinutes(15), Duration.between(now, nextAlarm()))

            insert(FIRST, SECOND)
            pass(0)
            assertEquals(listOf(0), slots)
        }

    @Test
    fun `without any SIM, the messages wait one day and then fail`() =
        runTest {
            val operation = send(people(3))
            pool.all()
            insert()

            pass(23 * HOUR)
            assertEquals(List(3) { MessageStatus.QUEUED }, messages(operation).map { it.status })
            pass(HOUR)

            val expected = List(3) { MessageStatus.FAILED to FailureReason.SIM_UNAVAILABLE }
            assertEquals(expected, messages(operation).map { it.status to it.failure })
            assertEquals(emptyList<Int>(), slots)
            assertNull(nextAlarm())
        }

    @Test
    fun `they also fail if there has never been a SIM`() =
        runTest {
            insert()
            val operation = send(people(1))

            pass(24 * HOUR)

            assertEquals(MessageStatus.FAILED, messages(operation).single().status)
        }

    @Test
    fun `the user decides how long they wait`() =
        runTest {
            messaging.settings.setSimWait(1)
            val waiting = send(people(1), slot = 1)
            insert(FIRST)
            pass(0)

            pass(HOUR)

            assertEquals(MessageStatus.FAILED, messages(waiting).single().status)
            // A new message has all its time, although the SIM has been away for longer.
            insert()
            val recent = send(people(1))
            pass(HOUR / 2)
            assertEquals(MessageStatus.QUEUED, messages(recent).single().status)
        }

    @Test
    fun `a SIM stops after three failures in a row, until the user continues`() =
        runTest {
            val operation = send(people(5), slot = 0)
            repeat(3) {
                pass(if (it == 0) 0 else 10_000)
                report(messages(operation)[it].id, Outcome.Failed(FailureReason.UNSPECIFIED))
            }
            pass(HOUR)

            assertEquals(listOf(0, 0, 0), slots)
            assertEquals(SimStatus.PAUSED, pool.all().first().status)
            send(people(2))
            pass(10_000)
            assertEquals(listOf(0, 0, 0, 1, 1), slots)

            pool.resume(slot = 0)
            pass(0)
            assertEquals(SimStatus.AVAILABLE, pool.all().first().status)
            assertEquals(4, slots.count { it == 0 })
            // The old failures do not count again.
            report(messages(operation)[3].id, Outcome.Failed(FailureReason.UNSPECIFIED))
            assertEquals(SimStatus.AVAILABLE, pool.all().first().status)
        }

    @Test
    fun `other failures do not stop a SIM`() =
        runTest {
            val operation = send(people(4), slot = 0)
            val outcomes =
                listOf(
                    Outcome.Failed(FailureReason.UNSPECIFIED),
                    Outcome.Failed(FailureReason.UNSPECIFIED),
                    Outcome.Sent,
                    Outcome.Failed(FailureReason.UNSPECIFIED),
                )
            outcomes.forEachIndexed { index, outcome ->
                pass(10_000)
                report(messages(operation)[index].id, outcome)
            }

            assertEquals(SimStatus.AVAILABLE, pool.all().first().status)
        }

    @Test
    fun `another SIM in the same slot does not have the name of the previous one`() =
        runTest {
            pool.rename(slot = 0, name = " Work ")
            pool.enable(slot = 0, enabled = false)
            assertEquals("Work", pool.all().first().alias)

            insert(sim(id = 30, slot = 0, name = "New"), SECOND)

            val sim = pool.all().first()
            assertEquals(listOf(null, "New", false), listOf(sim.alias, sim.name, sim.enabled))
        }

    @Test
    fun `each SIM shows what it did`() =
        runTest {
            val operation = send(people(3))
            pass(0)
            val used = now
            report(messages(operation).first().id, Outcome.Sent)

            val (first, second) = pool.summaries.first()

            assertEquals(1, first.stats[MessageStatus.SENT])
            assertEquals(1, second.stats[MessageStatus.SUBMITTED])
            assertEquals(used.toEpochMilli(), first.lastUsedAt)
            assertEquals("Carrier" to "+15555550001", first.sim.operator to first.sim.number)
            assertFalse("5550001" in first.sim.toString())
        }

    @Test
    fun `if OpenSMS cannot read the SIMs, Android chooses`() =
        runTest {
            shadowOf(application).denyPermissions(READ_PHONE_STATE)
            send(people(2))

            pass(0)
            assertEquals(listOf<Int?>(null), slots)
            pass(10_000)

            assertEquals(listOf<Int?>(null, null), slots)
            assertEquals(emptyList<SimRecord>(), pool.all())
        }

    private suspend fun pass(millis: Long) {
        val end = now.plusMillis(millis)
        while (true) {
            val next = messaging.queue.step()?.let(now::plusMillis)
            if (next == null || next > end) break
            now = next
        }
        now = end
        messaging.queue.step()
    }

    private suspend fun send(
        to: List<String>,
        slot: Int? = null,
    ): Operation = (api.send(request(to, slot)) as SendResult.Accepted).operation

    private fun request(
        to: List<String>,
        slot: Int?,
    ) = SendRequest(to, "hello", slot, reference = null, ApiClient("192.168.1.20", "key_1"), key = null)

    private suspend fun messages(operation: Operation) =
        operations
            .messages(
                MessageFilter(operationId = operation.record.id),
                after = null,
                limit = 100,
            ).map { it.record }

    private suspend fun report(
        id: String,
        outcome: Outcome,
    ) = messaging.queue.onReport(SendReport(id, attempt = 1, part = 0, parts = 1, outcome))

    private fun people(count: Int) = List(count) { "+1555555010${it + 1}" }

    private fun insert(vararg sims: SubscriptionInfo) =
        shadowOf(application.getSystemService(SubscriptionManager::class.java)).setActiveSubscriptionInfos(*sims)

    private fun nextAlarm(): Instant? =
        shadowOf(application.getSystemService(AlarmManager::class.java))
            .peekNextScheduledAlarm()
            ?.let { Instant.ofEpochMilli(it.triggerAtMs) }

    private companion object {
        const val HOUR = 3_600_000L
        val FIRST = sim(id = 10, slot = 0, name = "A")
        val SECOND = sim(id = 20, slot = 1, name = "B")

        fun sim(
            id: Int,
            slot: Int,
            name: String,
        ): SubscriptionInfo =
            SubscriptionInfoBuilder
                .newBuilder()
                .setId(id)
                .setSimSlotIndex(slot)
                .setDisplayName(name)
                .setCarrierName("Carrier")
                .setNumber("+1555555000${slot + 1}")
                .buildSubscriptionInfo()
    }
}
