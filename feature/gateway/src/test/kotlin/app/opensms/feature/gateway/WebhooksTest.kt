package app.opensms.feature.gateway

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.WebhookRecord
import app.opensms.core.data.chosen
import app.opensms.core.model.AuditAction
import app.opensms.core.model.WebhookEvent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WebhooksTest {
    private val gateway = TestGateway(ApplicationProvider.getApplicationContext<Application>())
    private val webhooks = gateway.webhooks
    private val draft = WebhookDraft("https://example.com/sms?key=1", setOf(WebhookEvent.SENT), always = true)

    @Test
    fun `the secret is only visible once`() =
        runTest {
            val secret = webhooks.create(draft)

            assertTrue(secret, Regex("whsec_[A-Za-z0-9+/]{43}=").matches(secret))
            val webhook = only()
            assertFalse(secret in webhook.secret)
            assertEquals(secret, TestBox.open(webhook.secret))
            val new = checkNotNull(webhooks.replaceSecret(webhook.id))
            assertNotEquals(secret, new)
            assertEquals(new, TestBox.open(only().secret))
            assertNull(webhooks.replaceSecret("other"))
        }

    @Test
    fun `the changes are in the security log, without what the address could hide`() =
        runTest {
            webhooks.create(draft)
            val id = only().id
            webhooks.change(id, draft.copy(events = setOf(WebhookEvent.FAILED, WebhookEvent.COMPLETED)))
            // It is the same, so nothing changes.
            webhooks.change(id, draft.copy(events = setOf(WebhookEvent.COMPLETED, WebhookEvent.FAILED)))
            assertEquals(setOf(WebhookEvent.FAILED, WebhookEvent.COMPLETED), only().chosen)
            webhooks.enable(id, false)
            webhooks.delete(id)

            assertEquals(emptyList<WebhookRecord>(), webhooks.all.first())
            val changed = AuditAction.WEBHOOK_CHANGED to "example.com"
            assertEquals(
                listOf(
                    AuditAction.WEBHOOK_DELETED to "example.com",
                    changed,
                    changed,
                    AuditAction.WEBHOOK_CREATED to "example.com",
                ),
                gateway.repositories.audit
                    .events(9)
                    .first()
                    .map { it.action to it.detail },
            )
        }

    @Test
    fun `the signature is the one of Standard Webhooks`() {
        // The example of its libraries.
        val signature =
            sign(
                secret = "whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw",
                eventId = "msg_p5jXN8AQM9LWM0D4loKWxJek",
                time = 1_614_265_330,
                body = """{"test": 2432232314}""",
            )

        assertEquals("v1,g0hM9SsE+OTPJTGt/tmIKtSyZlE3uFJELVlNIOLJ1OE=", signature)
    }

    @Test
    fun `the phone explains why an address does not work`() {
        listOf(
            "https://example.com/",
            "http://192.168.1.5:3000/",
            "http://100.64.0.1/",
            "http://shop.local/",
            "https://8.8.8.8/",
        ).forEach { assertNull(it, problemOf(it)) }
        listOf("http://8.8.8.8/", "http://127.0.0.1/", "http://[2001:db8::1]/").forEach {
            assertEquals(it, R.string.gateway_webhook_url_not_local, problemOf(it))
        }
        listOf("", "https://", "example.com").forEach {
            assertEquals(it, R.string.gateway_webhook_url_invalid, problemOf(it))
        }
    }

    private suspend fun only() = webhooks.all.first().single()
}
