package app.opensms.feature.messaging

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.core.net.toUri
import app.opensms.core.model.MessageAddress

/** Opens the phone app with the number. The user decides whether to call. */
internal fun Context.call(number: MessageAddress) =
    open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number.value, null)))

/** Opens the contacts app, to create a contact or to add the number to one. */
internal fun Context.addContact(number: MessageAddress) =
    open(
        Intent(Intent.ACTION_INSERT_OR_EDIT)
            .setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
            .putExtra(ContactsContract.Intents.Insert.PHONE, number.value),
    )

/** Opens a page of the website of OpenSMS in the browser. */
internal fun Context.openPage(address: String) = open(Intent(Intent.ACTION_VIEW, address.toUri()))

private fun Context.open(intent: Intent) = guarded { startActivity(intent) }

/** Tells the user if there is no app to open. */
internal fun Context.guarded(open: () -> Unit) {
    try {
        open()
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.no_app, Toast.LENGTH_LONG).show()
    }
}
