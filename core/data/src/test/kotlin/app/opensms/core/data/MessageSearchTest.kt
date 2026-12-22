package app.opensms.core.data

import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.provider.Telephony.Sms
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.Conversation
import app.opensms.core.model.MessageAddress
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MessageSearchTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val provider = FakeMessageStore.register()
    private val contacts = FakeContacts.register(application)
    private val search = MessageSearch(application, ContactNames(application))
    private val messages = InMemoryRepositories(application).messages

    @Test
    fun `it finds the text without distinguishing accents, the most recent first`() =
        runTest {
            insertSms("La reunión es hoy", date = 1)
            insertSms("Otra cosa", date = 2)
            insertSms("REUNION mañana", date = 3)

            assertEquals(listOf("REUNION mañana", "La reunión es hoy"), find("reunion"))
        }

    @Test
    fun `the results have a limit`() =
        runTest {
            repeat(5) { insertSms("hello $it", date = it.toLong()) }

            assertEquals(listOf("hello 4", "hello 3"), find("hello", limit = 2))
        }

    @Test
    fun `symbols are only symbols`() =
        runTest {
            insertSms("50% off", date = 1)
            insertSms("500 people", date = 2)
            insertSms("it's here", date = 3)

            assertEquals(listOf("50% off"), find("50%"))
            assertEquals(listOf("it's here"), find("it's"))
        }

    @Test
    fun `drafts are not messages`() =
        runTest {
            insertSms("hello", date = 1, type = Sms.MESSAGE_TYPE_DRAFT)

            assertEquals(emptyList<String>(), find("hello"))
        }

    @Test
    fun `it finds conversations by name and by number`() =
        runTest {
            contacts[ANA] = "Ana"
            val ana = conversation(1, ANA)
            val luis = conversation(2, "+1 555-555-0101")
            val bank = conversation(3, "BANK")
            val all = listOf(ana, luis, bank)

            assertEquals(listOf(ana), search.conversations("an", listOf(ana, luis)))
            assertEquals(listOf(luis), search.conversations("5550101", all))
            assertEquals(listOf(ana, luis), search.conversations("(555) 555", all))
            assertEquals(listOf(bank), search.conversations("bank", all))
        }

    @Test
    fun `it counts the messages after one`() =
        runTest {
            val ids = listOf(1L, 2, 2, 3).map { insertSms("hello", date = it) }

            assertEquals(listOf(3, 2, 1, 0), ids.map { messages.countAfter(1, it) })
            assertNull(messages.countAfter(1, 99))
        }

    private suspend fun find(
        text: String,
        limit: Int = 100,
    ) = search.messages(SearchText(text), limit).map { it.message.text }

    private fun conversation(
        id: Long,
        address: String,
    ) = Conversation(id, listOf(MessageAddress(address)), "hello", 0, unread = false)

    private fun insertSms(
        text: String,
        date: Long,
        type: Int = Sms.MESSAGE_TYPE_INBOX,
    ): Long {
        val values =
            ContentValues().apply {
                put(Sms.ADDRESS, ANA)
                put(Sms.BODY, text)
                put(Sms.DATE, date)
                put(Sms.TYPE, type)
            }
        return ContentUris.parseId(provider.insert(Sms.CONTENT_URI, values))
    }

    private companion object {
        const val ANA = "+15555550100"
    }
}
