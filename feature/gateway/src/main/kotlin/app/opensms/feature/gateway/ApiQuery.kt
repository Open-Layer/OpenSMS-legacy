package app.opensms.feature.gateway

import app.opensms.core.data.HistoryFilter
import app.opensms.core.data.MessageFilter
import app.opensms.core.data.OperationFilter
import app.opensms.core.data.Position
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
internal class ApiQuery(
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

    /** Where the previous page ended. */
    val after: Position? = read(CURSOR, NEXT, ::position)

    /** As [after], in the message store of Android, where the identifiers are numbers. */
    val afterSms: Position? get() =
        read(
            CURSOR,
            NEXT,
        ) { text -> position(text)?.takeIf { it.id.toLongOrNull() != null } }

    // Many clients forget to encode the "+", which then arrives as a space.
    val number: String? = read(TO, "a number") { it.replaceFirst(FIRST_SPACE, "+").ifBlank { null } }

    fun messages(operationId: String? = null) =
        MessageFilter(
            operationId = operationId ?: read(OPERATION, "the identifier of an operation", ::text),
            reference = read(REFERENCE, "a reference", ::text),
            statuses = status()?.let(::setOf) ?: MessageStatus.entries.toSet(),
            slot = read(SLOT, "the number of a slot", String::toIntOrNull),
            sentSince = read(SENT_SINCE, DATE, ::parseDate),
            sentBefore = read(SENT_BEFORE, DATE, ::parseDate),
        )

    fun operations() =
        OperationFilter(
            reference = read(REFERENCE, "a reference", ::text),
            since = read(SINCE, DATE, ::parseDate),
            before = read(BEFORE, DATE, ::parseDate),
        )

    fun history(conversationId: Long) =
        HistoryFilter(
            conversationId = conversationId,
            incoming = read(DIRECTION, DIRECTIONS.keys.joinToString(" or "), DIRECTIONS::get),
            status = status(),
            since = read(SINCE, DATE, ::parseDate),
            before = read(BEFORE, DATE, ::parseDate),
        )

    private fun status(): MessageStatus? = read(STATUS, STATUSES.keys.joinToString(" or "), STATUSES::get)

    private fun <T : Any> read(
        name: String,
        expected: String,
        parse: (String) -> T?,
    ): T? = parameters[name]?.let { parse(it) ?: throw invalid("\"$name\" must be $expected") }

    companion object {
        private const val LIMIT = "limit"
        private const val CURSOR = "cursor"
        private const val TO = "to"
        private const val OPERATION = "operationId"
        private const val REFERENCE = "reference"
        private const val STATUS = "status"
        private const val SLOT = "slot"
        private const val SENT_SINCE = "sentSince"
        private const val SENT_BEFORE = "sentBefore"
        private const val SINCE = "since"
        private const val BEFORE = "before"
        private const val DIRECTION = "direction"
        val PAGE = setOf(LIMIT, CURSOR)
        val OPERATIONS = PAGE + setOf(REFERENCE, SINCE, BEFORE)
        val OPERATION_MESSAGES = PAGE + setOf(STATUS, TO, SLOT, SENT_SINCE, SENT_BEFORE)
        val MESSAGES = OPERATION_MESSAGES + setOf(OPERATION, REFERENCE)
        val HISTORY = PAGE + setOf(DIRECTION, STATUS, SINCE, BEFORE)

        private const val NEXT = "the \"nextCursor\" of another answer"
        private const val DATE = "a date such as $DATE_EXAMPLE"
        private const val DEFAULT_LIMIT = 50
        private val LIMITS = 1..100
        private val DIRECTIONS = mapOf("incoming" to true, "outgoing" to false)
        private val STATUSES = MessageStatus.entries.associateBy { it.name }
        private val FIRST_SPACE = Regex("^ ")
        private val POSITION = Regex("([0-9]{1,18})\\.([0-9A-Za-z_-]{1,64})")

        /** The clients must not depend on what it has. */
        fun cursor(position: Position): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString("${position.date}.${position.id}".toByteArray())

        private fun position(cursor: String): Position? {
            val text =
                try {
                    Base64.getUrlDecoder().decode(cursor).decodeToString()
                } catch (_: IllegalArgumentException) {
                    ""
                }
            return POSITION.matchEntire(text)?.destructured?.let { (date, id) -> Position(date.toLong(), id) }
        }

        private fun text(value: String): String? = value.ifBlank { null }

        private fun invalid(title: String) = Problem(HttpStatusCode.BadRequest, "invalid_parameter", title)
    }
}

internal const val DATE_EXAMPLE = "2026-01-31T18:00:00Z"

/** @return the milliseconds of a date of RFC 3339, or `null` if it is not one, or does not say its time zone. */
internal fun parseDate(text: String): Long? =
    try {
        OffsetDateTime.parse(text).toInstant().toEpochMilli()
    } catch (_: DateTimeException) {
        null
    } catch (_: ArithmeticException) {
        // Its year has too many digits.
        null
    }
