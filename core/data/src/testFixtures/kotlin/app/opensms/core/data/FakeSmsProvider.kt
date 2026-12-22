package app.opensms.core.data

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri

/** Keeps the messages in memory. Robolectric does not include the message store of Android. */
class FakeSmsProvider : ContentProvider() {
    private val database = SQLiteDatabase.create(null)

    var failQueries = false

    /** As for an app that is not the default one. */
    var readOnly = false

    override fun onCreate(): Boolean {
        database.execSQL(
            "CREATE TABLE sms (_id INTEGER PRIMARY KEY, address TEXT, body TEXT, date INTEGER, date_sent INTEGER, " +
                "sub_id INTEGER, read INTEGER, seen INTEGER, type INTEGER, status INTEGER, error_code INTEGER)",
        )
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        check(!failQueries) { "Query rejected by the test" }
        return database.query("sms", projection, where(uri, selection), selectionArgs, null, null, sortOrder)
    }

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri = ContentUris.withAppendedId(uri, database.insertOrThrow("sms", null, values))

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int = if (readOnly) 0 else database.update("sms", values, where(uri, selection), selectionArgs)

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int = database.delete("sms", where(uri, selection), selectionArgs)

    override fun getType(uri: Uri): String? = null

    private fun where(
        uri: Uri,
        selection: String?,
    ): String? {
        val id = uri.lastPathSegment?.toLongOrNull() ?: return selection
        return listOfNotNull("_id = $id", selection).joinToString(" AND ")
    }
}
