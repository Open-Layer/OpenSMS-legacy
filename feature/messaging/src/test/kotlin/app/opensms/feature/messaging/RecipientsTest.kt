package app.opensms.feature.messaging

import androidx.compose.runtime.saveable.SaverScope
import app.opensms.core.model.ContactNumber
import app.opensms.core.model.MessageAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecipientsTest {
    private val ana = ContactNumber("Ana", MessageAddress("+1 555-555-0100"))
    private val luis = ContactNumber("Luis", MessageAddress("+15555550101"))

    @Test
    fun `the same person is only once, although the number is written in another way`() {
        val recipients = Recipients(listOf(ana, luis))

        listOf(
            "+15555550100",
            "5555550100",
            "(555) 555-0100",
        ).forEach { recipients.add(checkNotNull(it.toRecipient())) }

        assertEquals(listOf(ana, luis), recipients.all)
    }

    @Test
    fun `there is a limit`() {
        val recipients = Recipients()

        repeat(Recipients.MAX + 1) { recipients.add(checkNotNull("+155555501${10 + it}".toRecipient())) }

        assertTrue(recipients.full)
        assertEquals(Recipients.MAX, recipients.all.size)
    }

    @Test
    fun `the name of a number arrives later`() {
        val recipients = Recipients(listOf(luis))
        recipients.add(checkNotNull(" +15555550100 ".toRecipient()))
        assertEquals(listOf("Luis", "+15555550100"), recipients.all.map { it.name })

        recipients.rename(MessageAddress("+15555550100"), "Ana")

        assertEquals(listOf("Luis", "Ana"), recipients.all.map { it.name })
    }

    @Test
    fun `they are still there after rotating the phone`() {
        val saved = with(Recipients.Saver) { SaverScope { true }.save(Recipients(listOf(ana, luis))) }

        assertEquals(listOf(ana, luis), Recipients.Saver.restore(checkNotNull(saved))?.all)
    }

    @Test
    fun `only a number can be written`() {
        assertNull("Ana".toRecipient())
        assertNull("  ".toRecipient())
        assertNull("+".toRecipient())
    }
}
