package app.opensms.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.AuditAction
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetentionTest {
    private val repositories = InMemoryRepositories(ApplicationProvider.getApplicationContext<Application>())
    private val retention = repositories.retention

    @Test
    fun `everything is deleted after 30 days, except what is waiting`() =
        runTest {
            add("old", createdAt = 0, MessageStatus.DELIVERED)
            add("waiting", createdAt = 0, MessageStatus.QUEUED)
            add("new", createdAt = 1, MessageStatus.DELIVERED)
            repositories.audit.add(AuditAction.API_ON, now = 0)
            repositories.audit.add(AuditAction.API_OFF, now = 30 * DAY)
            repositories.keys.save(ApiKeyRecord("valid", "Shop", "a", createdAt = 0))
            repositories.keys.save(ApiKeyRecord("revoked", "Old", "b", createdAt = 0, revokedAt = 0))

            retention.deleteOld(30 * DAY - 1)
            assertEquals(setOf("old", "waiting", "new"), operations())

            retention.deleteOld(30 * DAY)
            assertEquals(setOf("waiting", "new"), operations())

            retention.deleteOld(30 * DAY + 1)
            assertEquals(setOf("waiting"), operations())
            assertEquals(
                listOf("valid"),
                repositories.keys.all
                    .first()
                    .map { it.id },
            )
            assertEquals(
                listOf(AuditAction.API_OFF),
                repositories.audit
                    .events(9)
                    .first()
                    .map { it.action },
            )
        }

    @Test
    fun `the user can choose the days`() =
        runTest {
            add("old", createdAt = 0, MessageStatus.DELIVERED)
            assertEquals(30, retention.days.first())

            retention.setDays(2)

            assertEquals(2, retention.days.first())
            retention.deleteOld(2 * DAY - 1)
            assertEquals(setOf("old"), operations())
            retention.deleteOld(2 * DAY)
            assertEquals(emptySet<String>(), operations())
        }

    @Test
    fun `the days must be valid`() =
        runTest {
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { retention.setDays(0) }
            }
            assertEquals(30, retention.days.first())
        }

    @Test
    fun `a repeated request is a new one after one day`() =
        runTest {
            val operation = OperationRecord("op", "hello", client = "x", keyHash = "key", createdAt = 0)
            repositories.outgoing.add(operation, listOf(message("op", 0, MessageStatus.DELIVERED)))

            repositories.operations.forgetKeys(DAY - 1)
            assertEquals(
                "op",
                repositories.operations
                    .withKey("key")
                    ?.record
                    ?.id,
            )

            repositories.operations.forgetKeys(DAY + 1)
            assertEquals(null, repositories.operations.withKey("key"))
            assertEquals(setOf("op"), operations())
        }

    private suspend fun operations(): Set<String> =
        repositories.operations
            .list(OperationFilter(), after = null, limit = 9)
            .map { it.record.id }
            .toSet()

    private suspend fun add(
        id: String,
        createdAt: Long,
        status: MessageStatus,
    ) = repositories.outgoing.add(
        OperationRecord(id, "hello", client = "x", createdAt = createdAt),
        listOf(message(id, createdAt, status)),
    )

    private fun message(
        operation: String,
        createdAt: Long,
        status: MessageStatus,
    ) = MessageRecord(
        id = "msg_$operation",
        operationId = operation,
        number = "+15555550101",
        status = status,
        segments = 1,
        createdAt = createdAt,
    )

    private companion object {
        const val DAY = 86_400_000L
    }
}
