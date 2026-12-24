package app.opensms.core.messaging

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Different kinds of data have different prefixes, so that nobody confuses them. The next ones are always greater. */
enum class Identifier(
    private val prefix: String,
) {
    OPERATION("op_"),
    MESSAGE("msg_"),
    ATTEMPT("att_"),
    KEY("key_"),
    EVENT("evt_"),
    WEBHOOK("whk_"),
    ;

    @OptIn(ExperimentalUuidApi::class) // It only creates an identifier, so a change in the library is not a risk.
    fun create(): String = prefix + Uuid.generateV7().toHexString()
}
