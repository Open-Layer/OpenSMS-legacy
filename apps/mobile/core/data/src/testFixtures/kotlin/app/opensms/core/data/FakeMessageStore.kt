package app.opensms.core.data

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.Telephony.MmsSms
import org.robolectric.Robolectric
import org.robolectric.shadows.ShadowContentResolver

/** Keeps the messages in memory. Robolectric does not include the message store of Android. */
class FakeMessageStore : ContentProvider() {
    private val database = SQLiteDatabase.create(null)

    var failQueries = false

    /** As for an app that is not the default one. */
    var readOnly = false

    override fun onCreate(): Boolean {
        listOf(
            "CREATE TABLE sms (_id INTEGER PRIMARY KEY, thread_id INTEGER, address TEXT, body TEXT, date INTEGER, " +
                "date_sent INTEGER, sub_id INTEGER, read INTEGER DEFAULT 0, seen INTEGER DEFAULT 0, " +
                "type INTEGER DEFAULT 1, status INTEGER DEFAULT -1, error_code INTEGER DEFAULT 0)",
            "CREATE TABLE pdu (_id INTEGER PRIMARY KEY, thread_id INTEGER, date INTEGER, msg_box INTEGER, " +
                "m_type INTEGER, read INTEGER DEFAULT 0, seen INTEGER DEFAULT 0)",
            "CREATE TABLE canonical_addresses (_id INTEGER PRIMARY KEY, address TEXT)",
            "CREATE TABLE groups (_id INTEGER, recipient_ids TEXT, date INTEGER)",
            "CREATE VIEW threads AS SELECT a._id AS _id, a._id AS recipient_ids, " +
                "(SELECT body FROM sms WHERE thread_id = a._id ORDER BY date DESC LIMIT 1) AS snippet, " +
                "0 AS snippet_cs, (SELECT MAX(date) FROM sms WHERE thread_id = a._id) AS date, " +
                "NOT EXISTS (SELECT 1 FROM sms WHERE thread_id = a._id AND read = 0) AS read, " +
                "(SELECT COUNT(*) FROM sms WHERE thread_id = a._id) AS message_count FROM canonical_addresses a " +
                "UNION ALL SELECT _id, recipient_ids, NULL, 0, date, 1, 1 FROM groups",
        ).forEach(database::execSQL)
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
        val table = if (uri.getBooleanQueryParameter("simple", false)) "threads" else table(uri)
        return database.query(table, projection, where(uri, selection), selectionArgs, null, null, sortOrder)
    }

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri {
        val row = ContentValues(values)
        row.getAsString("address")?.let { row.put("thread_id", threadId(it)) }
        return ContentUris.withAppendedId(uri, database.insertOrThrow(table(uri), null, row)).also { notifyChange() }
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int {
        val count = if (readOnly) 0 else database.update(table(uri), values, where(uri, selection), selectionArgs)
        if (count > 0) notifyChange()
        return count
    }

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int {
        val count =
            if (uri.pathSegments.firstOrNull() == "conversations") {
                listOf("sms", "pdu").sumOf { database.delete(it, "thread_id = ${uri.lastPathSegment}", null) }
            } else {
                database.delete(table(uri), where(uri, selection), selectionArgs)
            }
        notifyChange()
        return count
    }

    override fun getType(uri: Uri): String? = null

    /** Only the conversation, with the identifier [GROUP_ID]. The addresses must have messages. */
    fun addGroup(
        first: String,
        second: String,
        date: Long,
    ) {
        val values =
            ContentValues().apply {
                put("_id", GROUP_ID)
                put("recipient_ids", "${threadId(first)} ${threadId(second)}")
                put("date", date)
            }
        database.insertOrThrow("groups", null, values)
    }

    private fun threadId(address: String): Long {
        val find = "SELECT COALESCE(MAX(_id), 0) FROM canonical_addresses WHERE address = ?"
        val existing = database.compileStatement(find).apply { bindString(1, address) }.simpleQueryForLong()
        val values = ContentValues().apply { put("address", address) }
        return if (existing > 0) existing else database.insertOrThrow("canonical_addresses", null, values)
    }

    private fun table(uri: Uri) =
        when {
            uri.authority == "sms" -> "sms"
            uri.authority == "mms" -> "pdu"
            uri.lastPathSegment == "canonical-addresses" -> "canonical_addresses"
            else -> error("The test does not support $uri")
        }

    private fun where(
        uri: Uri,
        selection: String?,
    ): String? {
        val id = uri.lastPathSegment?.toLongOrNull() ?: return selection
        return listOfNotNull("_id = $id", selection).joinToString(" AND ")
    }

    private fun notifyChange() = requireNotNull(context).contentResolver.notifyChange(MmsSms.CONTENT_URI, null)

    companion object {
        const val GROUP_ID = 1_000L

        fun register(): FakeMessageStore {
            val store = Robolectric.buildContentProvider(FakeMessageStore::class.java).create("sms").get()
            listOf("mms", "mms-sms").forEach { ShadowContentResolver.registerProviderInternal(it, store) }
            return store
        }
    }
}
