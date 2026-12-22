package app.opensms.core.model

/**
 * The other end of a message: a phone number, a short code or an alphanumeric sender.
 *
 * [toString] hides most of the value, so that an accidental log does not expose it.
 */
@JvmInline
value class MessageAddress(
    val value: String,
) {
    init {
        require(value.isNotBlank()) { "The address is blank" }
    }

    /** Whether it is a phone number or a short code. It is not possible to answer to other senders. */
    val isNumber: Boolean
        get() = value.any { it in DIGITS } && value.all { it in DIGITS || it in SEPARATORS || it == '+' }

    override fun toString(): String = if (value.length > VISIBLE * 2) "***${value.takeLast(VISIBLE)}" else "***"

    private companion object {
        const val VISIBLE = 2
        const val SEPARATORS = " ()-./"
        val DIGITS = '0'..'9'
    }
}
