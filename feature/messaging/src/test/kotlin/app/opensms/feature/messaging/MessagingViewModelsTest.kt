package app.opensms.feature.messaging

import android.app.Application
import android.content.ContentValues
import android.provider.Telephony.Sms
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.ContactNames
import app.opensms.core.data.ConversationSims
import app.opensms.core.data.FakeContacts
import app.opensms.core.data.FakeMessageStore
import app.opensms.core.data.MessageSearch
import app.opensms.core.messaging.FakeMessaging
import app.opensms.core.model.ContactNumber
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MessagingViewModelsTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val provider = FakeMessageStore.register()
    private val contacts = FakeContacts.register(application)
    private val names = ContactNames(application)
    private val messaging = FakeMessaging(application)
    private val messages = messaging.repositories.messages
    private val notifications =
        MessageNotifications(application, messages, names, messaging.sender)

    @Before
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMain() = Dispatchers.resetMain()

    @Test
    fun `the list shows the names of the contacts and the other numbers`() =
        runTest {
            contacts[ANA] = "Ana"
            insertSms(ANA, date = 2)
            insertSms(LUIS, date = 1)

            val (ana, luis) = conversations().state.ready { it.isNotEmpty() }

            assertEquals("Ana" to ANA, ana.title to ana.number)
            assertEquals(LUIS to null, luis.title to luis.number)
        }

    @Test
    fun `a long list ends with all its names`() =
        runTest {
            repeat(50) { index ->
                val number = "+155555501${index.toString().padStart(2, '0')}"
                contacts[number] = "Contact $index"
                insertSms(number, date = index.toLong())
            }

            val items = conversations().state.ready { items -> items.all { it.number != null } }

            assertEquals(List(50) { "Contact ${49 - it}" }, items.map { it.title })
        }

    @Test
    fun `an empty store is not an error`() =
        runTest {
            assertEquals(emptyList<ConversationItem>(), conversations().state.ready())
        }

    @Test
    fun `it can read again after an error`() =
        runTest {
            insertSms(ANA, date = 1)
            provider.failQueries = true
            val viewModel = conversations()
            assertEquals(LoadState.Failed, viewModel.state.first { it != LoadState.Loading })

            provider.failQueries = false
            viewModel.state.launchIn(backgroundScope)
            viewModel.retry()

            assertEquals(1, viewModel.state.ready().size)
        }

    @Test
    fun `a long conversation loads older messages little by little`() =
        runTest {
            val total = ConversationViewModel.PAGE + 1
            repeat(total) { insertSms(ANA, date = it.toLong()) }
            val viewModel = conversation()
            viewModel.state.launchIn(backgroundScope)
            assertEquals(
                ConversationViewModel.PAGE,
                viewModel.state
                    .ready()
                    .messages.size,
            )

            viewModel.loadMore()
            // Scrolling can ask again before the messages arrive.
            viewModel.loadMore()

            assertEquals(
                total,
                viewModel.state
                    .ready { it.messages.size > ConversationViewModel.PAGE }
                    .messages.size,
            )
        }

    @Test
    fun `a conversation shows who it is with, and is empty after deleting it`() =
        runTest {
            insertSms(ANA, date = 1)
            val viewModel = conversation()
            viewModel.state.launchIn(backgroundScope)
            assertEquals(ANA, viewModel.state.ready().title)
            assertNull(viewModel.state.ready().number)

            viewModel.deleteConversation()

            viewModel.state.ready { it.messages.isEmpty() }
        }

    @Test
    fun `a message appears in the conversation as soon as it is sent`() =
        runTest {
            insertSms(ANA, date = 1)
            val viewModel = conversation()
            viewModel.state.launchIn(backgroundScope)
            viewModel.state.ready()

            assertTrue(viewModel.send("On my way"))

            val newest =
                viewModel.state
                    .ready { it.messages.size == 2 }
                    .messages
                    .first()
            assertEquals("On my way" to MessageStatus.SUBMITTED, newest.text to newest.status)
        }

    @Test
    fun `it is not possible to answer to a sender with letters`() =
        runTest {
            insertSms("BANK", date = 1)
            val viewModel = conversation()
            viewModel.state.launchIn(backgroundScope)

            assertNull(viewModel.state.ready().recipient)
            assertFalse(viewModel.send("hello"))
            assertEquals(0, messaging.sent.size)
        }

    @Test
    fun `it finds the contacts to write to`() =
        runTest {
            contacts[ANA] = "Ana"
            contacts[LUIS] = "Luis"
            val viewModel = NewMessageViewModel(messages, names, messaging.sender)
            viewModel.search("an")

            val found = viewModel.suggestions.first { it.isNotEmpty() }

            assertEquals(listOf(ContactNumber("Ana", MessageAddress(ANA))), found)
        }

    @Test
    fun `each person receives a separate message`() =
        runTest {
            val viewModel = NewMessageViewModel(messages, names, messaging.sender)

            val failed = viewModel.send(listOf(MessageAddress(ANA), MessageAddress(LUIS)), "hello")

            assertEquals(emptyList<MessageAddress>(), failed)
            assertEquals(listOf(ANA to "hello", LUIS to "hello"), messaging.sent.map { it.recipient.value to it.text })
            assertEquals(2, conversations().state.ready { it.size == 2 }.size)
        }

    @Test
    fun `the user knows who did not get the message`() =
        runTest {
            messaging.loseRole()
            val viewModel = NewMessageViewModel(messages, names, messaging.sender)
            val both = listOf(MessageAddress(ANA), MessageAddress(LUIS))

            assertEquals(both, viewModel.send(both, "hello"))
            assertEquals(0, messaging.sent.size)
        }

    @Test
    fun `it finds messages and conversations`() =
        runTest {
            contacts[ANA] = "Ana"
            insertSms(ANA, date = 1)
            insertSms(LUIS, date = 2, text = "Say hi to Ana")
            val viewModel = SearchViewModel(messages, MessageSearch(application, names), names)
            viewModel.results.launchIn(backgroundScope)
            assertNull(viewModel.results.ready())

            viewModel.search("ana")

            val found = checkNotNull(viewModel.results.ready { it != null })
            assertEquals(listOf("Ana"), found.conversations.map { it.title })
            assertEquals(
                listOf(LUIS to "Say hi to Ana"),
                found.messages.map { (it, item) -> item.title to it.message.text },
            )
        }

    @Test
    fun `an old message that was found is loaded with the ones after it`() =
        runTest {
            val total = ConversationViewModel.PAGE * 2
            repeat(total) { insertSms(ANA, date = it.toLong()) }

            val shown =
                conversation(foundSmsId = 1)
                    .state
                    .ready()
                    .messages

            assertEquals(total, shown.size)
        }

    private fun conversations() =
        ConversationsViewModel(
            messages,
            names,
            ConversationDetails(names, ConversationSims(application), messaging.sender),
            notifications,
        )

    private fun conversation(foundSmsId: Long? = null) =
        ConversationViewModel(
            1,
            foundSmsId,
            messages,
            names,
            messaging.sender,
            notifications,
        )

    private suspend fun <T> Flow<LoadState<T>>.ready(condition: (T) -> Boolean = { true }): T =
        (first { it is LoadState.Ready && condition(it.value) } as LoadState.Ready).value

    private fun insertSms(
        address: String,
        date: Long,
        text: String = "hello",
    ) {
        val values =
            ContentValues().apply {
                put(Sms.ADDRESS, address)
                put(Sms.BODY, text)
                put(Sms.DATE, date)
            }
        application.contentResolver.insert(Sms.CONTENT_URI, values)
    }

    private companion object {
        const val ANA = "+15555550100"
        const val LUIS = "+15555550101"
    }
}
