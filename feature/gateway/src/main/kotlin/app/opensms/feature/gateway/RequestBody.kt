package app.opensms.feature.gateway

import io.ktor.http.BadContentTypeFormatException
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.contentLength
import io.ktor.server.request.contentType
import io.ktor.server.request.receiveChannel
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.nio.charset.CharacterCodingException

/** Fails with a [Problem] if the body is not a JSON object, or if it is too large. */
internal suspend fun ApplicationCall.receiveObject(): JsonObject {
    if (!hasJson()) {
        throw Problem(HttpStatusCode.UnsupportedMediaType, "unsupported_media_type", "Send application/json")
    }
    return parseObject(receiveLimited())
}

internal fun parseObject(bytes: ByteArray): JsonObject =
    parse(bytes) as? JsonObject
        ?: throw Problem(HttpStatusCode.BadRequest, "invalid_json", "The body is not a JSON object")

private fun ApplicationCall.hasJson(): Boolean =
    try {
        request.contentType().match(ContentType.Application.Json)
    } catch (_: BadContentTypeFormatException) {
        false
    }

/** The client may not say the size, or may say another one. */
private suspend fun ApplicationCall.receiveLimited(): ByteArray {
    val announced = request.contentLength() ?: 0
    val bytes = if (announced > MAX_BYTES) null else receiveChannel().readRemaining(MAX_BYTES + 1).readByteArray()
    return bytes?.takeIf { it.size <= MAX_BYTES }
        ?: throw Problem(HttpStatusCode.PayloadTooLarge, "request_too_large", "The limit is $MAX_BYTES bytes")
}

/** @return `null` if it is not JSON in UTF-8. */
private fun parse(bytes: ByteArray): JsonElement? =
    try {
        Json.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true))
    } catch (_: SerializationException) {
        null
    } catch (_: CharacterCodingException) {
        null
    }

/** Enough for about 60,000 numbers. */
internal const val MAX_BYTES = 1024 * 1024L
