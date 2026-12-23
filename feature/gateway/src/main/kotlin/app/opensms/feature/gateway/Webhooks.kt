package app.opensms.feature.gateway

import android.util.Base64
import app.opensms.core.data.AuditLog
import app.opensms.core.data.WebAddress
import app.opensms.core.data.WebhookRecord
import app.opensms.core.data.WebhookStore
import app.opensms.core.data.toText
import app.opensms.core.messaging.Identifier
import app.opensms.core.model.AuditAction
import app.opensms.core.model.WebhookEvent
import kotlinx.coroutines.flow.Flow
import java.security.SecureRandom
import java.time.Clock
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject

/**
 * What the user chooses for a webhook.
 *
 * @property always whether it receives the events of all the messages, and not only of the requests that ask for it.
 */
internal data class WebhookDraft(
    val url: String,
    val events: Set<WebhookEvent>,
    val always: Boolean,
)

/** The systems that know what happens to the messages. They can only be added on the phone. */
internal class Webhooks
    @Inject
    constructor(
        private val store: WebhookStore,
        private val box: SecretBox,
        private val audit: AuditLog,
        private val clock: Clock,
    ) {
        /** In the order in which the user created them. */
        val all: Flow<List<WebhookRecord>> get() = store.all

        suspend fun find(id: String): WebhookRecord? = store.find(id)

        /** @return the secret that the system needs to check the events, which cannot be read again. */
        suspend fun create(draft: WebhookDraft): String {
            val secret = newSecret()
            val webhook =
                WebhookRecord(
                    id = Identifier.WEBHOOK.create(),
                    url = draft.url,
                    secret = box.close(secret),
                    events = draft.events.toText(),
                    always = draft.always,
                    createdAt = clock.millis(),
                )
            store.save(webhook)
            log(AuditAction.WEBHOOK_CREATED, webhook)
            return secret
        }

        suspend fun change(
            id: String,
            draft: WebhookDraft,
        ) = change(id) { it.copy(url = draft.url, events = draft.events.toText(), always = draft.always) }

        /** While it is disabled, it loses the events. */
        suspend fun enable(
            id: String,
            enabled: Boolean,
        ) = change(id) { it.copy(enabled = enabled) }

        /** The previous secret stops being used. @return the new one, or `null` if the webhook does not exist. */
        suspend fun replaceSecret(id: String): String? {
            val secret = newSecret()
            change(id) { it.copy(secret = box.close(secret)) }
            return secret.takeIf { store.find(id) != null }
        }

        suspend fun delete(id: String) {
            val webhook = store.find(id) ?: return
            store.delete(id)
            log(AuditAction.WEBHOOK_DELETED, webhook)
        }

        private suspend fun change(
            id: String,
            change: (WebhookRecord) -> WebhookRecord,
        ) {
            val previous = store.find(id) ?: return
            val webhook = change(previous)
            if (webhook == previous) return
            store.save(webhook)
            log(AuditAction.WEBHOOK_CHANGED, webhook)
        }

        /** Without the path, because it can have a password. */
        private suspend fun log(
            action: AuditAction,
            webhook: WebhookRecord,
        ) = audit.add(action, clock.millis(), WebAddress.parse(webhook.url)?.host)

        private fun newSecret(): String {
            val bytes = ByteArray(BYTES).also(SecureRandom()::nextBytes)
            return SECRET_PREFIX + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }

        private companion object {
            const val BYTES = 32
        }
    }

/**
 * The signature of Standard Webhooks, so that the systems can use one of its libraries.
 *
 * @param time in seconds.
 */
internal fun sign(
    secret: String,
    eventId: String,
    time: Long,
    body: String,
): String {
    val key = SecretKeySpec(Base64.decode(secret.removePrefix(SECRET_PREFIX), Base64.DEFAULT), HMAC)
    val content = "$eventId.$time.$body".encodeToByteArray()
    return "v1," + Base64.encodeToString(Mac.getInstance(HMAC).apply { init(key) }.doFinal(content), Base64.NO_WRAP)
}

private const val SECRET_PREFIX = "whsec_"
private const val HMAC = "HmacSHA256"
