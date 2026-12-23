package app.opensms.feature.gateway

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.AuditAction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.InetAddress
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class ApiKeysTest {
    private val clock = TestClock()
    private val gateway = TestGateway(ApplicationProvider.getApplicationContext<Application>(), clock)
    private val keys = gateway.keys

    @Test
    fun `there are no keys until the user creates one`() =
        runTest {
            assertFalse(keys.exist())
            assertNull(keys.matching(""))
        }

    @Test
    fun `a key has 256 random bits, and the phone does not keep it`() =
        runTest {
            val value = keys.create("Shop")

            // 32 bytes in base 64.
            assertTrue(value.matches(Regex("[A-Za-z0-9_-]{43}")))
            assertNotEquals(value, keys.create("Shop"))
            val stored = keys.all.first().first()
            assertEquals(listOf("Shop", value.takeLast(4)), listOf(stored.name, stored.hint))
            assertFalse(value in listOf(stored.id, stored.hash, stored.toString()))
        }

    @Test
    fun `each key works until the user revokes it`() =
        runTest {
            val first = keys.create(null)
            val second = keys.create("Shop")
            val id = checkNotNull(keys.matching(first)).id
            assertNull(keys.matching(first.dropLast(1)))

            keys.revoke(id)

            assertNull(keys.matching(first))
            assertEquals("Shop", keys.matching(second)?.name)
            assertNull("A revoked key cannot come back", keys.replace(id))
            assertEquals(listOf(clock.millis(), null), keys.all.first().map { it.revokedAt })
        }

    @Test
    fun `a replaced key keeps its name, and its previous value stops working`() =
        runTest {
            val old = keys.create("Shop")
            val id = checkNotNull(keys.matching(old)).id
            keys.create("Other")
            clock.now += Duration.ofDays(1)

            val new = checkNotNull(keys.replace(id))

            assertNull(keys.matching(old))
            assertEquals(id to "Shop", keys.matching(new)?.run { this.id to name })
            assertEquals(listOf("Shop", "Other"), keys.all.first().map { it.name })
        }

    @Test
    fun `the last use has a precision of one minute`() =
        runTest {
            val value = keys.create("Shop")
            val start = clock.millis()
            assertNull(lastUse())

            keys.matching(value)
            clock.now += Duration.ofSeconds(59)
            keys.matching(value)
            assertEquals(start, lastUse())

            clock.now += Duration.ofSeconds(1)
            keys.matching(value)
            assertEquals(start + 60_000, lastUse())
        }

    @Test
    fun `the security log says what happened, without the keys`() =
        runTest {
            keys.create("Shop")
            val id =
                keys.all
                    .first()
                    .single()
                    .id
            keys.replace(id)
            keys.revoke(id)
            gateway.settings.update { it.copy(history = true, vpn = true) }
            gateway.settings.update { it.copy(port = 9000) }

            val log =
                gateway.repositories.audit
                    .events(10)
                    .first()
                    .reversed()

            assertEquals(
                listOf(
                    AuditAction.KEY_CREATED to "Shop",
                    AuditAction.KEY_REPLACED to "Shop",
                    AuditAction.KEY_REVOKED to "Shop",
                    AuditAction.VPN_ON to null,
                    AuditAction.HISTORY_ON to null,
                ),
                log.map { it.action to it.detail },
            )
        }

    @Test
    fun `old attempts are forgotten`() {
        val attempts = FailedAttempts(clock)

        repeat(9) { assertFalse(attempts.add(ADDRESS)) }
        clock.now += FailedAttempts.BLOCK
        attempts.add(ADDRESS)

        assertNull(attempts.blockOf(ADDRESS))
    }

    @Test
    fun `the block is only for one address`() {
        val attempts = FailedAttempts(clock)

        val blocked = List(FailedAttempts.MAX_ATTEMPTS) { attempts.add(ADDRESS) }

        assertEquals(listOf(true), blocked.filter { it })
        assertTrue(blocked.last())
        assertEquals(Duration.ofMinutes(15), attempts.blockOf(ADDRESS))
        assertNull(attempts.blockOf(OTHER))
    }

    @Test
    fun `each address can send 300 requests in one minute`() {
        val limit = RequestLimit(clock)

        repeat(300) { assertNull(limit.add(ADDRESS)) }
        clock.now += Duration.ofSeconds(20)
        assertEquals(Duration.ofSeconds(40), limit.add(ADDRESS))
        assertNull(limit.add(OTHER))

        clock.now += Duration.ofSeconds(40)
        assertNull(limit.add(ADDRESS))
    }

    private suspend fun lastUse(): Long? =
        keys.all
            .first()
            .single()
            .lastUsedAt

    private companion object {
        val ADDRESS: InetAddress = InetAddress.getByName("192.168.1.20")
        val OTHER: InetAddress = InetAddress.getByName("192.168.1.21")
    }
}
