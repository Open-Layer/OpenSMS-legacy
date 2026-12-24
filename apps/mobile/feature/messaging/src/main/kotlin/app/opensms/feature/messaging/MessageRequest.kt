package app.opensms.feature.messaging

import android.content.Intent
import android.net.Uri

/**
 * What another app wants to write. OpenSMS only fills in the screen, and the user decides whether to send it.
 *
 * It is not a data class on purpose: a generated `toString` would expose the text in logs.
 */
class MessageRequest(
    val recipients: List<String>,
    val text: String,
)

/** Reads links such as `sms:+15555550100?body=hello`. */
fun Intent.toMessageRequest(): MessageRequest? {
    val link = data?.takeIf { it.scheme?.lowercase() in SCHEMES } ?: return null
    // These links have no slashes, so Android does not separate their parts.
    val address =
        link.encodedSchemeSpecificPart
            .substringBefore('?')
            .removePrefix("//")
            .removeSuffix("/")
    val body =
        link.encodedSchemeSpecificPart
            .substringAfter('?', "")
            .split('&')
            .find { it.startsWith("body=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.let(Uri::decode)
    return MessageRequest(
        recipients =
            Uri
                .decode(address)
                .split(',', ';')
                .map { it.trim() }
                .filter { it.isNotEmpty() },
        text = body ?: getStringExtra("sms_body") ?: getStringExtra(Intent.EXTRA_TEXT).orEmpty(),
    )
}

private val SCHEMES = setOf("sms", "smsto", "mms", "mmsto")
