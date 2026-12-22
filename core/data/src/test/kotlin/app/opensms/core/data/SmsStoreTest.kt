package app.opensms.core.data

import android.content.Context
import android.database.DatabaseUtils
import android.provider.Telephony.Sms
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.IncomingSms
import app.opensms.core.model.MessageAddress
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SmsStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val provider = Robolectric.buildContentProvider(FakeSmsProvider::class.java).create("sms").get()
    private val store = SmsStore(context)

    @Test
    fun `it stores the message as unread with its SIM and both dates`() =
        runTest {
            assertTrue(store.saveIncoming(sms()))

            val row = rows().single()
            assertEquals("+15555550100", row[Sms.ADDRESS])
            assertEquals("hello", row[Sms.BODY])
            assertEquals("1000", row[Sms.DATE_SENT])
            assertEquals("2000", row[Sms.DATE])
            assertEquals("3", row[Sms.SUBSCRIPTION_ID])
            assertEquals("0", row[Sms.READ])
            assertEquals("0", row[Sms.SEEN])
        }

    @Test
    fun `a message that Android delivers twice is stored once`() =
        runTest {
            assertTrue(store.saveIncoming(sms(receivedAt = 2_000)))
            assertTrue(store.saveIncoming(sms(receivedAt = 9_000)))

            assertEquals(1, rows().size)
        }

    @Test
    fun `messages that differ in the text, the time or the SIM are all stored`() =
        runTest {
            listOf(sms(), sms(text = "other"), sms(sentAt = 5_000), sms(subscriptionId = 4)).forEach {
                store.saveIncoming(it)
            }

            assertEquals(4, rows().size)
        }

    @Test
    fun `a message without sender or SIM is stored`() =
        runTest {
            assertTrue(store.saveIncoming(sms(sender = null, subscriptionId = null)))

            val row = rows().single()
            assertEquals("Unknown", row[Sms.ADDRESS])
            assertEquals("-1", row[Sms.SUBSCRIPTION_ID])
        }

    @Test
    fun `an error in the search for duplicates does not lose the message`() =
        runTest {
            provider.failQueries = true
            assertTrue(store.saveIncoming(sms()))

            provider.failQueries = false
            assertEquals(1, rows().size)
        }

    private fun sms(
        sender: String? = "+15555550100",
        text: String = "hello",
        sentAt: Long = 1_000,
        receivedAt: Long = 2_000,
        subscriptionId: Int? = 3,
    ) = IncomingSms(sender?.let(::MessageAddress), text, sentAt, receivedAt, subscriptionId)

    private fun rows(): List<Map<String, String?>> =
        context.contentResolver.query(Sms.CONTENT_URI, null, null, null, null)!!.use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor else null }
                .map { row ->
                    val values = android.content.ContentValues()
                    DatabaseUtils.cursorRowToContentValues(row, values)
                    values.keySet().associateWith(values::getAsString)
                }.toList()
        }
}
