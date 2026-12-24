package app.opensms.core.data

import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.provider.Telephony.Sms
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MessageHistoryTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val provider = FakeMessageStore.register()
    private val repositories = InMemoryRepositories(application)
    private val history = repositories.history

    @Test
    fun `the pages have every message once, although some have the same date`() =
        runTest {
            val ids = List(7) { insert(ANA, "message $it", date = it / 3L) }
            insert(ANA, "draft", date = 9, type = Sms.MESSAGE_TYPE_DRAFT)

            val pages = mutableListOf<List<Long>>()
            var after: Position? = null
            do {
                val page = history.messages(HistoryFilter(conversationId = 1), after, limit = 2)
                pages += page.map { it.message.id.value }
                after = page.lastOrNull()?.message?.let { Position(it.date, it.id.value.toString()) }
            } while (page.isNotEmpty())

            assertEquals(ids.reversed(), pages.flatten())
        }

    @Test
    fun `each status finds only its messages`() =
        runTest {
            val all =
                STORED.associateWith { status ->
                    val failure = FailureReason.NO_SERVICE.takeIf { status == MessageStatus.FAILED }
                    insert(ANA, "text", date = 1, values = StoredStatus.of(status, failure).toContentValues())
                }
            insert(ANA, "text", date = 1)

            all.forEach { (status, id) ->
                val found =
                    history.messages(
                        HistoryFilter(conversationId = 1, status = status),
                        after = null,
                        limit = 10,
                    )
                assertEquals(listOf(id to status), found.map { it.message.id.value to it.message.status })
            }
        }

    @Test
    fun `the conditions work together`() =
        runTest {
            insert(ANA, "old", date = 1)
            insert(ANA, "received", date = 2)
            insert(ANA, "sent", date = 3, type = Sms.MESSAGE_TYPE_SENT)
            insert(LUIS, "other", date = 3)
            insert(ANA, "new", date = 4)

            suspend fun texts(filter: HistoryFilter) =
                history.messages(filter, after = null, limit = 10).map { it.message.text }

            assertEquals(listOf("sent", "received"), texts(HistoryFilter(conversationId = 1, since = 2, before = 4)))
            assertEquals(listOf("sent"), texts(HistoryFilter(conversationId = 1, incoming = false)))
            assertEquals(listOf("new", "received", "old"), texts(HistoryFilter(conversationId = 1, incoming = true)))
            assertEquals(listOf("other"), texts(HistoryFilter(conversationId = 2)))
            assertEquals(4, history.count(HistoryFilter(conversationId = 1)))
        }

    @Test
    fun `it says which messages were sent by OpenSMS`() =
        runTest {
            val other = insert(ANA, "another app", date = 1, type = Sms.MESSAGE_TYPE_SENT)
            val message = MessageRecord("a", segments = 1, createdAt = 2)
            repositories.outgoing.add(message, MessageAddress(ANA), "ours", subscriptionId = null)

            val (ours, theirs) = history.messages(HistoryFilter(conversationId = 1), after = null, limit = 10)

            assertEquals("a", ours.record?.id)
            assertNull(theirs.record)
            assertEquals(other, theirs.message.id.value)
        }

    @Test
    fun `the conversations have pages and leave out the groups`() =
        runTest {
            insert(ANA, "a", date = 1)
            insert(LUIS, "b", date = 2)
            insert("+15555550102", "c", date = 2)
            provider.addGroup(ANA, LUIS, date = 3)

            val first = history.conversations(after = null, limit = 2)
            val rest = history.conversations(first.last().let { Position(it.date, it.id.toString()) }, limit = 2)

            assertEquals(listOf(3L, 2L), first.map { it.id })
            assertEquals(listOf(1L), rest.map { it.id })
            assertEquals(3, history.countConversations())
            assertTrue(history.hasConversation(1))
            assertFalse(history.hasConversation(GROUP))
            assertFalse(history.hasConversation(99))
        }

    private fun insert(
        address: String,
        text: String,
        date: Long,
        type: Int = Sms.MESSAGE_TYPE_INBOX,
        values: ContentValues = ContentValues().apply { put(Sms.TYPE, type) },
    ): Long {
        values.put(Sms.ADDRESS, address)
        values.put(Sms.BODY, text)
        values.put(Sms.DATE, date)
        return ContentUris.parseId(application.contentResolver.insert(Sms.CONTENT_URI, values)!!)
    }

    private companion object {
        /** The others are only in the queue. */
        val STORED =
            MessageStatus.entries - setOf(MessageStatus.SCHEDULED, MessageStatus.PROCESSING, MessageStatus.REJECTED)
        const val ANA = "+15555550100"
        const val LUIS = "+15555550101"
        const val GROUP = FakeMessageStore.GROUP_ID
    }
}
