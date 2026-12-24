package app.opensms.core.data

import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageId
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MessageRepositoryTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val provider = FakeMessageStore.register()
    private val repositories = InMemoryRepositories(application)
    private val messages = repositories.messages

    @Test
    fun `conversations are sorted by their last message`() =
        runTest {
            insertSms(ANA, "old", date = 1)
            insertSms(LUIS, "hello", date = 2, read = true)
            insertSms(ANA, "new", date = 3)

            val (first, second) = messages.conversations().first()

            assertEquals(listOf(MessageAddress(ANA)), first.recipients)
            assertEquals("new", first.snippet)
            assertEquals(3, first.date)
            assertTrue(first.unread)
            assertEquals(listOf(MessageAddress(LUIS)), second.recipients)
            assertFalse(second.unread)
        }

    @Test
    fun `a conversation without messages is not in the list`() =
        runTest {
            val id = insertSms(ANA, "hello", date = 1)
            messages.delete(id)

            assertEquals(emptyList<Any>(), messages.conversations().first())
            assertNotNull(messages.conversation(1).first())
            assertNull(messages.conversation(2).first())
        }

    @Test
    fun `it reads the last messages, both SMS and MMS`() =
        runTest {
            insertSms(ANA, "first", date = 1_000)
            insertSms(LUIS, "another conversation", date = 2_000)
            insertSms(ANA, "answer", date = 3_000, type = Sms.MESSAGE_TYPE_SENT)
            insertMms(conversation = 1, date = 4, type = 132)
            insertMms(conversation = 1, date = 5, type = 134)
            insertSms(ANA, "last", date = 6_000)
            insertSms(ANA, "draft", date = 7_000, type = Sms.MESSAGE_TYPE_DRAFT)

            val all = messages.messages(1, limit = 10).first()

            assertEquals(listOf("last", null, "answer", "first"), all.map { it.text })
            assertEquals(listOf(null, null, MessageStatus.SENT, null), all.map { it.status })
            assertEquals(4_000, all[1].date)
            assertEquals(all.take(2), messages.messages(1, limit = 2).first())
        }

    @Test
    fun `it reads again when a message arrives`() =
        runTest {
            insertSms(ANA, "first", date = 1)
            val updated = async { messages.messages(1, limit = 10).first { it.size == 2 } }
            messages.messages(1, limit = 10).first()

            insertSms(ANA, "second", date = 2)

            assertEquals("second", updated.await().first().text)
        }

    @Test
    fun `only the open conversation is marked as read`() =
        runTest {
            insertSms(ANA, "hello", date = 1)
            insertSms(LUIS, "hello", date = 2)

            messages.markRead(1)

            assertEquals(
                mapOf(1L to false, 2L to true),
                messages.conversations().first().associate { it.id to it.unread },
            )
        }

    @Test
    fun `deleting a message also deletes its gateway record`() =
        runTest {
            val deleted = addOutgoing("a", ANA)
            addOutgoing("b", ANA)

            messages.delete(deleted)

            assertEquals(1, messages.messages(1, limit = 10).first().size)
            assertNull(repositories.outgoing.find("a"))
            assertNotNull(repositories.outgoing.find("b"))
        }

    @Test
    fun `the API forgets the number and the text of a deleted message, and keeps the others of its request`() =
        runTest {
            val (deleted, other) = sendWithApi(ANA, LUIS)

            messages.delete(deleted)

            val (first, second) = listOf("a", "b").map { repositories.operations.message(it)!! }
            assertEquals(listOf(null, null), listOf(first.record.number, first.text))
            assertEquals(listOf(LUIS, "hello"), listOf(second.record.number, second.text))
            val list = repositories.operations.messages(MessageFilter(), after = null, limit = 10)
            assertEquals(mapOf("a" to null, "b" to "hello"), list.associate { it.record.id to it.text })

            messages.delete(other)

            assertNull(
                repositories.operations
                    .find("op")!!
                    .record.text,
            )
        }

    @Test
    fun `the messages of the API can be filtered by one or several statuses`() =
        runTest {
            sendWithApi(ANA, LUIS)
            val operations = repositories.operations
            val sent = operations.message("a")!!.record.status
            val others = MessageStatus.entries.toSet() - sent

            assertEquals(2, operations.count(MessageFilter()))
            assertEquals(2, operations.count(MessageFilter(statuses = setOf(sent))))
            assertEquals(2, operations.messages(MessageFilter(statuses = setOf(sent, others.first())), null, 10).size)
            assertEquals(0, operations.count(MessageFilter(statuses = others)))
            assertEquals(emptyList<Any>(), operations.messages(MessageFilter(statuses = others), null, 10))
        }

    @Test
    fun `an MMS with the same identifier as an SMS is not confused with it`() =
        runTest {
            val sms = addOutgoing("a", ANA)
            val mms = insertMms(conversation = 1, date = 1, type = 132)
            assertEquals(sms.value, mms.value)

            messages.delete(mms)

            assertEquals(listOf(sms), messages.messages(1, limit = 10).first().map { it.id })
            assertNotNull(repositories.outgoing.find("a"))
        }

    @Test
    fun `deleting a conversation keeps the others`() =
        runTest {
            addOutgoing("a", ANA)
            addOutgoing("b", LUIS)
            insertMms(conversation = 1, date = 1, type = 132)

            messages.deleteConversation(1)

            assertEquals(listOf(2L), messages.conversations().first().map { it.id })
            assertEquals(emptyList<Any>(), messages.messages(1, limit = 10).first())
            assertNull(repositories.outgoing.find("a"))
            assertNotNull(repositories.outgoing.find("b"))
        }

    @Test
    fun `an error of the store is not confused with an empty list`() {
        provider.failQueries = true

        assertThrows(IllegalStateException::class.java) { runTest { messages.conversations().first() } }
    }

    private suspend fun sendWithApi(vararg numbers: String): List<MessageId> {
        val list =
            numbers.mapIndexed { index, number ->
                MessageRecord("${'a' + index}", "op", number, segments = 1, createdAt = 1)
            }
        repositories.outgoing.add(OperationRecord("op", "hello", client = "x", createdAt = 1), list)
        return list.map {
            val sent = repositories.outgoing.prepare(it, subscriptionId = null, time = 2)!!.record
            repositories.outgoing.start(sent.copy(status = MessageStatus.SUBMITTED, attempt = 1), "attempt-${it.id}")
            MessageId(MessageId.Type.SMS, sent.smsId!!)
        }
    }

    private suspend fun addOutgoing(
        id: String,
        recipient: String,
    ): MessageId {
        repositories.outgoing.add(
            MessageRecord(id, segments = 1, createdAt = 1),
            MessageAddress(recipient),
            "hello",
            subscriptionId = null,
        )
        return MessageId(MessageId.Type.SMS, repositories.outgoing.find(id)!!.smsId!!)
    }

    private fun insertSms(
        address: String,
        text: String,
        date: Long,
        type: Int = Sms.MESSAGE_TYPE_INBOX,
        read: Boolean = false,
    ): MessageId {
        val values =
            ContentValues().apply {
                put(Sms.ADDRESS, address)
                put(Sms.BODY, text)
                put(Sms.DATE, date)
                put(Sms.TYPE, type)
                put(Sms.READ, read)
            }
        return MessageId(MessageId.Type.SMS, insert(Sms.CONTENT_URI, values))
    }

    private fun insertMms(
        conversation: Long,
        date: Long,
        type: Int,
    ): MessageId {
        val values =
            ContentValues().apply {
                put(Mms.THREAD_ID, conversation)
                put(Mms.DATE, date)
                put(Mms.MESSAGE_TYPE, type)
                put(Mms.MESSAGE_BOX, Mms.MESSAGE_BOX_INBOX)
            }
        return MessageId(MessageId.Type.MMS, insert(Mms.CONTENT_URI, values))
    }

    private fun insert(
        uri: android.net.Uri,
        values: ContentValues,
    ) = ContentUris.parseId(application.contentResolver.insert(uri, values)!!)

    private companion object {
        const val ANA = "+15555550100"
        const val LUIS = "+15555550101"
    }
}
