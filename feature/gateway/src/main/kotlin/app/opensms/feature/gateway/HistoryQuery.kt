package app.opensms.feature.gateway

import app.opensms.core.data.HistoryFilter
import app.opensms.core.data.HistoryPosition
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import java.time.DateTimeException
import java.time.OffsetDateTime
import java.util.Base64

/**
 * What a client wants to read. It fails with a [Problem] if something is not valid, also if a parameter does not exist:
 * a filter with a typing error must not return everything.
 */
internal class HistoryQuery(
    private val parameters: Parameters,
    names: Set<String>,
) {
    init {
        val valid = parameters.names().all { it in names && parameters.getAll(it)?.size == 1 }
        if (!valid) throw invalid("The valid parameters are ${names.joinToString()}, once each one")
    }

    val limit: Int =
        read(LIMIT, "a number from 1 to ${LIMITS.last}") { text -> text.toIntOrNull()?.takeIf { it in LIMITS } }
            ?: DEFAULT_LIMIT

    val after: HistoryPosition? = read(CURSOR, "the \"nextCursor\" of another answer", ::position)

    fun filter() =
        HistoryFilter(
            incoming = read(DIRECTION, DIRECTIONS.keys.joinToString(" or "), DIRECTIONS::get),
            status = read(STATUS, STATUSES.keys.joinToString(" or "), STATUSES::get),
            // Many clients forget to encode the "+", which then arrives as a space.
            number = read(NUMBER, "a number") { it.replaceFirst(FIRST_SPACE, "+").toAddress() },
            since = read(SINCE, DATE, ::date),
            before = read(BEFORE, DATE, ::date),
        )

    private fun <T : Any> read(
        name: String,
        expected: String,
        parse: (String) -> T?,
    ): T? = parameters[name]?.let { parse(it) ?: throw invalid("\"$name\" must be $expected") }

    companion object {
        const val NUMBER = "number"
        private const val LIMIT = "limit"
        private const val CURSOR = "cursor"
        private const val DIRECTION = "direction"
        private const val STATUS = "status"
        private const val SINCE = "since"
        private const val BEFORE = "before"
        val PAGE = setOf(LIMIT, CURSOR)
        val FILTERS = PAGE + setOf(DIRECTION, STATUS, SINCE, BEFORE)

        private const val DATE = "a date such as 2026-01-31T18:00:00Z"
        private const val DEFAULT_LIMIT = 50
        private val LIMITS = 1..100
        private val DIRECTIONS = mapOf("incoming" to true, "outgoing" to false)
        private val STATUSES = MessageStatus.entries.associateBy { it.code() }
        private val FIRST_SPACE = Regex("^ ")
        private val POSITION = Regex("([0-9]{1,18})-([0-9]{1,18})")

        /** The clients must not depend on what it has. */
        fun cursor(position: HistoryPosition): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString("${position.date}-${position.id}".toByteArray())

        private fun position(cursor: String): HistoryPosition? {
            val text =
                try {
                    Base64.getUrlDecoder().decode(cursor).decodeToString()
                } catch (_: IllegalArgumentException) {
                    ""
                }
            return POSITION.matchEntire(text)?.destructured?.let { (date, id) ->
                HistoryPosition(date.toLong(), id.toLong())
            }
        }

        private fun date(text: String): Long? =
            try {
                OffsetDateTime.parse(text).toInstant().toEpochMilli()
            } catch (_: DateTimeException) {
                null
            }

        private fun String.toAddress() = takeIf { it.isNotBlank() }?.let(::MessageAddress)

        private fun invalid(title: String) = Problem(HttpStatusCode.BadRequest, "invalid_parameter", title)
    }
}
