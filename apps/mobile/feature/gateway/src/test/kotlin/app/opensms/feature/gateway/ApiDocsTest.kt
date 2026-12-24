package app.opensms.feature.gateway

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.MessageStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ApiDocsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val contract = Contract()

    @Test
    fun `the screen explains everything that the contract has`() {
        assertEquals(contract.operations, Endpoint.entries.map { "${it.method} ${it.path}" }.toSet())
        assertEquals(contract.fieldsOf("NewMessages"), SendField.entries.map { it.title }.toSet())
        val texts = MessageStatus.entries.map { application.getString(it.explanation()) }
        assertEquals("Two statuses have the same text", texts.size, texts.toSet().size)
    }

    @Test
    fun `the examples have the address of the phone, and only the one that needs it has no key`() {
        val commands = Endpoint.entries.associateWith { it.command("http://192.168.1.5:8080") }

        assertEquals("curl \"http://192.168.1.5:8080/v1/health\"", commands[Endpoint.HEALTH])
        val withKey = " \\\n  -H \"Authorization: Bearer YOUR_API_KEY\""
        assertEquals("curl \"http://192.168.1.5:8080/v1/sims\"$withKey", commands[Endpoint.SIMS])
        val cancel = "curl -X POST \"http://192.168.1.5:8080/v1/messages/{id}/cancel\"$withKey"
        assertEquals(cancel, commands[Endpoint.CANCEL_MESSAGE])
        assertTrue(commands.getValue(Endpoint.SEND).endsWith("-d '$SEND_EXAMPLE'"))
    }

    @Test
    fun `the user can save the same contract that the tests check`() {
        val target = File(folder.root, "contract.yaml").apply { writeText("x".repeat(500_000)) }

        assertTrue(application.saveContract(Uri.fromFile(target)))

        assertEquals(File("../../../../docs/openapi.yaml").readText(), target.readText())
        assertFalse(application.saveContract(Uri.fromFile(File(folder.root, "missing/contract.yaml"))))
    }
}
