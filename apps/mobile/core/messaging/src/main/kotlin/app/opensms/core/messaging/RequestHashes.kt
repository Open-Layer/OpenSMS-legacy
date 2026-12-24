package app.opensms.core.messaging

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal fun SendRequest.keyHash(): String? =
    key?.let { MessageDigest.getInstance("SHA-256").digest(it.encodeToByteArray()).toHex() }

/**
 * It is the same for two requests that ask for the same. The key of the client protects it, because the text and the
 * numbers could be guessed from a simple hash.
 */
internal fun SendRequest.contentHash(): String? {
    if (key == null) return null
    val mac = Mac.getInstance(HMAC).apply { init(SecretKeySpec(key.encodeToByteArray(), HMAC)) }
    // With its length, a field cannot be confused with the next one.
    (listOf(options.simSlot?.toString(), options.reference, text) + recipients).forEach {
        mac.update("${it?.length}:${it.orEmpty()}".encodeToByteArray())
    }
    // The other fields start with their length. Without these ones, the hash is the same as in the previous versions.
    options.scheduledAt?.let { mac.update("scheduledAt:$it".encodeToByteArray()) }
    options.callbackUrl?.let { mac.update("callbackUrl:$it".encodeToByteArray()) }
    return mac.doFinal().toHex()
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

private const val HMAC = "HmacSHA256"
