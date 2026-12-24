package app.opensms.feature.gateway

import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class FirebaseViewModelTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val test = TestGateway(application)
    private val settings = test.firebase

    @Test
    fun `it keeps the project of the file, but it does not turn it on`() {
        assertEquals(FirebaseFile.Valid(PROJECT), load(file(application.packageName)))

        assertEquals(FirebaseSetup(enabled = false, project = PROJECT), runBlocking { settings.read() })
    }

    @Test
    fun `it says that a file is not the right one`() {
        assertEquals(FirebaseFile.OtherApp, load(file("com.example")))
        assertEquals(FirebaseFile.NotValid, load("hello"))
        val large = file(application.packageName) + " ".repeat(FirebaseFile.MAX_BYTES.toInt())
        assertEquals(FirebaseFile.NotValid, load(large))

        assertNull(runBlocking { settings.read() }.project)
    }

    /** As if the user opened the screen again for each file. */
    private fun load(content: String): FirebaseFile {
        val source = Uri.parse("content://files/${content.hashCode()}")
        shadowOf(application.contentResolver).registerInputStream(source, content.byteInputStream())
        val viewModel = newViewModel()
        viewModel.load(source)
        return runBlocking {
            withTimeout(TIMEOUT) {
                // The reading ends in another thread, and the result arrives to the main one, which is this one.
                while (viewModel.file.value == null) {
                    shadowOf(Looper.getMainLooper()).idle()
                    delay(1)
                }
                checkNotNull(viewModel.file.value)
            }
        }
    }

    private fun newViewModel(): FirebaseViewModel {
        val link = FirebaseLink(settings, test.settings, GoogleRegistry(application))
        return FirebaseViewModel(application, settings, link)
    }

    private fun file(packageName: String) =
        """{
            "project_info": {"project_number": "123456789012", "project_id": "my-sms"},
            "client": [{
                "client_info": {
                    "mobilesdk_app_id": "1:123456789012:android:b",
                    "android_client_info": {"package_name": "$packageName"}
                },
                "api_key": [{"current_key": "key-b"}]
            }]
        }"""

    private companion object {
        val PROJECT = FirebaseProject("my-sms", "123456789012", "1:123456789012:android:b", "key-b")
        const val TIMEOUT = 20_000L
    }
}
