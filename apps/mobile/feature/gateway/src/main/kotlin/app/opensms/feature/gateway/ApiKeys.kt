package app.opensms.feature.gateway

import android.util.Base64
import app.opensms.core.data.ApiKeyRecord
import app.opensms.core.data.ApiKeyStore
import app.opensms.core.data.AuditLog
import app.opensms.core.messaging.Identifier
import app.opensms.core.model.AuditAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import javax.inject.Inject

/**
 * The keys that the clients need. The app keeps only their hashes, so nobody can read them from the phone.
 *
 * The hash is fast because the keys are random. The slow ones protect the passwords that people choose.
 */
internal class ApiKeys
    @Inject
    constructor(
        private val store: ApiKeyStore,
        private val audit: AuditLog,
        private val clock: Clock,
    ) {
        /** From the oldest to the newest, also the revoked ones. */
        val all: Flow<List<ApiKeyRecord>> get() = store.all

        /** @return whether some client can use the API. */
        suspend fun exist(): Boolean = store.all.first().any { it.revokedAt == null }

        /**
         * @param name `null` if the user did not choose one.
         * @return the value that the client needs, which cannot be read again.
         */
        suspend fun create(name: String?): String {
            val value = newValue()
            val id = Identifier.KEY.create()
            store.save(ApiKeyRecord(id, name, value.hash(), value.takeLast(HINT), createdAt = clock.millis()))
            audit.add(AuditAction.KEY_CREATED, clock.millis(), name)
            return value
        }

        /** The previous value stops working. @return the new one, or `null` if the key does not work anymore. */
        suspend fun replace(id: String): String? {
            val key = find(id) ?: return null
            val value = newValue()
            store.save(
                key.copy(
                    hash = value.hash(),
                    hint = value.takeLast(HINT),
                    createdAt = clock.millis(),
                    lastUsedAt = null,
                ),
            )
            audit.add(AuditAction.KEY_REPLACED, clock.millis(), key.name)
            return value
        }

        suspend fun revoke(id: String) {
            val key = find(id) ?: return
            store.save(key.copy(revokedAt = clock.millis()))
            audit.add(AuditAction.KEY_REVOKED, clock.millis(), key.name)
        }

        /** @return the key with this value, if it works. */
        suspend fun matching(value: String): ApiKeyRecord? {
            // The time of the search depends on the hash, which does not give clues about the value.
            val key = store.withHash(value.hash()) ?: return null
            val now = clock.millis()
            if (now - (key.lastUsedAt ?: 0) !in 0..<USE_PRECISION) store.setLastUse(key.id, now)
            return key
        }

        private suspend fun find(id: String): ApiKeyRecord? = store.find(id)?.takeIf { it.revokedAt == null }

        private fun newValue(): String = ByteArray(BYTES).also(SecureRandom()::nextBytes).encode(Base64.URL_SAFE)

        private fun String.hash(): String =
            MessageDigest.getInstance("SHA-256").digest(encodeToByteArray()).encode(Base64.DEFAULT)

        private fun ByteArray.encode(alphabet: Int): String =
            Base64.encodeToString(this, alphabet or Base64.NO_PADDING or Base64.NO_WRAP)

        private companion object {
            const val BYTES = 32
            const val HINT = 4

            /** Writing the last use of each request would be slow. */
            const val USE_PRECISION = 60_000L
        }
    }
