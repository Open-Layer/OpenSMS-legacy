package app.opensms.core.data

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri

/** Reads the message store. It fails if the store does not answer, which is not the same as having no messages. */
internal fun ContentResolver.read(
    uri: Uri,
    columns: Array<String>?,
    selection: String?,
    order: String?,
    arguments: Array<String>? = null,
): Cursor = checkNotNull(query(uri, columns, selection, arguments, order)) { "The message store failed" }

/** The rows are read one by one, so [Sequence.take] avoids reading the rest. */
internal fun <T> Cursor.rows(read: Cursor.() -> T): Sequence<T> =
    generateSequence { if (moveToNext()) this else null }.map { it.read() }

internal fun Cursor.long(column: String): Long = getLong(getColumnIndexOrThrow(column))

internal fun Cursor.int(column: String): Int = getInt(getColumnIndexOrThrow(column))

internal fun Cursor.string(column: String): String? = getString(getColumnIndexOrThrow(column))
