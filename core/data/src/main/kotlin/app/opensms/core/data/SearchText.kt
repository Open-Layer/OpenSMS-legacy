package app.opensms.core.data

import java.text.Normalizer

/** Finds a text without distinguishing accents or capital letters. Neither SQLite nor Android do it. */
class SearchText(
    text: String,
) {
    private val wanted = text.trim().simplified()

    val length: Int get() = wanted.length

    /** Finds more messages than necessary, because it accepts any character where there could be an accent. */
    internal val pattern: String
        get() =
            wanted
                .map {
                    when {
                        it in PLAIN -> it.toString()
                        it in SPECIAL -> "\\$it"
                        else -> "_"
                    }
                }.joinToString("", prefix = "%", postfix = "%")

    /** @return the position of the first match, or `null` if there is none. */
    fun positionIn(text: String): IntRange? {
        if (wanted.isEmpty()) return null
        val start = text.simplified().indexOf(wanted)
        return if (start < 0) null else start until start + wanted.length
    }

    /** Each character stays in its position, so that the result can be marked in the original text. */
    private fun String.simplified(): String =
        String(
            CharArray(length) { index ->
                val char = this[index]
                val plain = char.code < ASCII
                (if (plain) char else Normalizer.normalize(char.toString(), Normalizer.Form.NFD)[0]).lowercaseChar()
            },
        )

    private companion object {
        const val ASCII = 128

        /** Characters without accents in the languages of the app. SQLite ignores the capital letters of these ones. */
        val PLAIN = ('0'..'9') + "bdfghjklmpqrstvwxz .,:;/-+@#$&()!?'\"".toList()

        /** They have a meaning in the pattern. */
        val SPECIAL = listOf('%', '_', '\\')
    }
}
