package app.opensms.feature.gateway

import org.junit.Assert.assertEquals
import org.junit.Test

class FirebaseFileTest {
    @Test
    fun `it reads the values of this app`() {
        val project = FirebaseProject("my-sms", "123456789012", "1:123456789012:android:b", "key-b")

        assertEquals(FirebaseFile.Valid(project), FirebaseFile.parse(FILE, "app.opensms"))
    }

    @Test
    fun `it says that the project has another app`() {
        assertEquals(FirebaseFile.OtherApp, FirebaseFile.parse(FILE, "app.opensms.debug"))
    }

    @Test
    fun `it does not accept other files`() {
        val files =
            listOf(
                "",
                "not JSON",
                "[]",
                "{}",
                """{"client": "app.opensms"}""",
                FILE.replace("project_number", "number"),
                FILE.replace("\"123456789012\"", "\"\""),
                // The one of the service account, which must never be on the phone.
                """{"type": "service_account", "project_id": "my-sms", "private_key": "x"}""",
            )

        files.forEach { assertEquals(it, FirebaseFile.NotValid, FirebaseFile.parse(it, "app.opensms")) }
    }

    private companion object {
        const val FILE = """{
            "project_info": {"project_number": "123456789012", "project_id": "my-sms", "storage_bucket": "x"},
            "client": [
                {
                    "client_info": {
                        "mobilesdk_app_id": "1:123456789012:android:a",
                        "android_client_info": {"package_name": "com.example"}
                    },
                    "api_key": [{"current_key": "key-a"}]
                },
                {
                    "client_info": {
                        "mobilesdk_app_id": "1:123456789012:android:b",
                        "android_client_info": {"package_name": "app.opensms"}
                    },
                    "oauth_client": [],
                    "api_key": [{"current_key": "key-b"}]
                }
            ],
            "configuration_version": "1"
        }"""
    }
}
