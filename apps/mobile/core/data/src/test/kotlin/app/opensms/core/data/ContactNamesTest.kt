package app.opensms.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.MessageAddress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ContactNamesTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `it finds the name of a number and looks it up once`() =
        runTest {
            val contacts = FakeContacts.register(application)
            contacts[ANA.value] = "Ana"
            val names = ContactNames(application)

            assertTrue(names.load(listOf(ANA, LUIS)))
            assertFalse(names.load(listOf(ANA, LUIS)))

            assertEquals("Ana", names[ANA])
            assertNull(names[LUIS])
            assertEquals(2, contacts.queries.size)
        }

    @Test
    fun `without the permission there are no names and no error`() =
        runTest {
            val contacts = FakeContacts.register(application, allowed = false)
            contacts[ANA.value] = "Ana"
            val names = ContactNames(application)

            names.changes.first()
            names.load(listOf(ANA))

            assertNull(names[ANA])
            assertEquals(emptyList<String>(), contacts.queries)
        }

    @Test
    fun `a sender with letters is not looked up as a number`() =
        runTest {
            val contacts = FakeContacts.register(application)

            ContactNames(application).load(listOf(MessageAddress("BANK")))

            assertEquals(emptyList<String>(), contacts.queries)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `the names are loaded again when the contacts change`() =
        runTest {
            val contacts = FakeContacts.register(application)
            contacts[ANA.value] = "Ana"
            val names = ContactNames(application)
            val changes = async { names.changes.take(2).toList() }
            runCurrent()
            names.load(listOf(ANA))

            contacts[ANA.value] = "Ana María"
            changes.await()
            names.load(listOf(ANA))

            assertEquals("Ana María", names[ANA])
        }

    private companion object {
        val ANA = MessageAddress("+15555550100")
        val LUIS = MessageAddress("+15555550101")
    }
}
