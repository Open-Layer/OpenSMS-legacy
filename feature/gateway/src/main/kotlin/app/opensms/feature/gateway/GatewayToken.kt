package app.opensms.feature.gateway

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The token that the clients need. The app keeps only its hash, so nobody can read it from the phone.
 *
 * The hash is fast because the token is random. The slow ones protect the passwords that people choose.
 */
@Singleton
internal class GatewayToken
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val clock: Clock,
    ) {
        private val file = context.getSharedPreferences("gateway_token", Context.MODE_PRIVATE)
        private val _createdAt = MutableStateFlow(readDate())

        /** `null` if there is no token yet. */
        val createdAt: StateFlow<Instant?> = _createdAt

        /** The previous token stops working. @return the new one, which cannot be read again. */
        @Synchronized
        fun create(): String {
            val token = ByteArray(BYTES).also(SecureRandom()::nextBytes).encode(Base64.URL_SAFE)
            val now = clock.instant()
            // It must be stored before a client can use it.
            file.edit(commit = true) {
                putString(HASH, token.hash().encode(Base64.DEFAULT))
                putLong(CREATED_AT, now.toEpochMilli())
            }
            _createdAt.value = now
            return token
        }

        /** It takes the same time with any wrong token, so that the time does not give clues. */
        fun matches(token: String): Boolean {
            val stored = file.getString(HASH, null) ?: return false
            return MessageDigest.isEqual(Base64.decode(stored, Base64.DEFAULT), token.hash())
        }

        private fun readDate(): Instant? =
            file.getLong(CREATED_AT, 0).takeIf { it > 0 && HASH in file }?.let(Instant::ofEpochMilli)

        private fun String.hash(): ByteArray = MessageDigest.getInstance("SHA-256").digest(encodeToByteArray())

        private fun ByteArray.encode(alphabet: Int): String =
            Base64.encodeToString(this, alphabet or Base64.NO_PADDING or Base64.NO_WRAP)

        private companion object {
            const val BYTES = 32
            const val HASH = "hash"
            const val CREATED_AT = "created_at"
        }
    }
