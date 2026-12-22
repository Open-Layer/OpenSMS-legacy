package app.opensms.core.data

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** Finds the contacts of the test by their exact number. */
class FakeContacts : ContentProvider() {
    private val names = mutableMapOf<String, String>()

    /** Numbers that the app looked up. */
    val queries = mutableListOf<String>()

    operator fun set(
        number: String,
        name: String,
    ) {
        names[number] = name
        requireNotNull(context).contentResolver.notifyChange(ContactsContract.AUTHORITY_URI, null)
    }

    override fun onCreate() = true

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        val number = requireNotNull(uri.lastPathSegment)
        queries += number
        if (uri.toString().startsWith(Phone.CONTENT_FILTER_URI.toString())) {
            return MatrixCursor(arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER)).apply {
                names
                    .filterValues {
                        it.startsWith(
                            number,
                            ignoreCase = true,
                        )
                    }.forEach { addRow(arrayOf(it.value, it.key)) }
            }
        }
        return MatrixCursor(arrayOf(PhoneLookup.DISPLAY_NAME)).apply { names[number]?.let { addRow(arrayOf(it)) } }
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ) = 0

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<String>?,
    ) = 0

    companion object {
        fun register(
            application: Application,
            allowed: Boolean = true,
        ): FakeContacts {
            if (allowed) shadowOf(application).grantPermissions(Manifest.permission.READ_CONTACTS)
            return Robolectric.buildContentProvider(FakeContacts::class.java).create(ContactsContract.AUTHORITY).get()
        }
    }
}
