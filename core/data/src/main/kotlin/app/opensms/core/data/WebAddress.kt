package app.opensms.core.data

import java.net.URI
import java.net.URISyntaxException

/**
 * The address of a system that receives events.
 *
 * @property port the one that is written, or the default one.
 */
class WebAddress private constructor(
    private val uri: URI,
) {
    val secure: Boolean get() = uri.scheme.equals(HTTPS, ignoreCase = true)
    val host: String get() = uri.host
    val port: Int get() = uri.port.takeIf { it > 0 } ?: if (secure) HTTPS_PORT else HTTP_PORT

    /** The path and the query, as the server receives them. */
    val file: String get() = path + uri.rawQuery?.let { "?$it" }.orEmpty()
    private val path: String get() = uri.rawPath.ifEmpty { "/" }

    /** Whether [other] is this address, or something inside it. The query can be different. */
    fun covers(other: WebAddress): Boolean {
        val folder = if (path.endsWith("/")) path else "$path/"
        return secure == other.secure && host.equals(other.host, ignoreCase = true) && port == other.port &&
            (other.path == path || other.path.startsWith(folder))
    }

    override fun toString(): String = uri.toString()

    companion object {
        const val MAX_LENGTH = 2_048
        private const val HTTPS = "https"
        private const val HTTPS_PORT = 443
        private const val HTTP_PORT = 80

        /** What a server could read as another path. */
        private val AMBIGUOUS = Regex("""/\.\.?(/|$)|%2e|%2f|%5c|//""", RegexOption.IGNORE_CASE)

        /** @return `null` if it is not a complete address of HTTP or HTTPS, or if it could mean something else. */
        fun parse(text: String): WebAddress? =
            try {
                URI(text).takeIf { text.length <= MAX_LENGTH && it.isValid() }?.let(::WebAddress)
            } catch (_: URISyntaxException) {
                null
            }

        private fun URI.isValid(): Boolean =
            scheme?.lowercase() in setOf("http", HTTPS) && host != null && port in -1..MAX_PORT && port != 0 &&
                rawUserInfo == null && rawFragment == null && !AMBIGUOUS.containsMatchIn(rawPath)

        private const val MAX_PORT = 65_535
    }
}
