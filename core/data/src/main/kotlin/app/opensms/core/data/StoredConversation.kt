package app.opensms.core.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.Telephony.MmsSms
import android.provider.Telephony.Threads
import app.opensms.core.model.Conversation
import app.opensms.core.model.MessageAddress

internal class StoredConversation(
    val conversation: Conversation,
    val messageCount: Int,
)

/** Reads the conversations, the most recent first. [read] can stop before the last one. */
internal fun <T> ContentResolver.readConversations(
    selection: String?,
    read: (Sequence<StoredConversation>) -> T,
): T {
    val addresses = readAddresses()
    val columns =
        arrayOf(
            Threads._ID,
            Threads.RECIPIENT_IDS,
            Threads.SNIPPET,
            Threads.SNIPPET_CHARSET,
            Threads.DATE,
            Threads.READ,
            Threads.MESSAGE_COUNT,
        )
    return read(CONVERSATIONS, columns, selection, "${Threads.DATE} DESC, ${Threads._ID} DESC").use { cursor ->
        read(
            cursor.rows {
                val recipients = string(Threads.RECIPIENT_IDS).orEmpty().split(" ")
                // SMS have no character set. For MMS, this is the subject.
                val isText = int(Threads.SNIPPET_CHARSET) == 0
                val conversation =
                    Conversation(
                        id = long(Threads._ID),
                        recipients = recipients.mapNotNull { addresses[it.toLongOrNull()] },
                        snippet = string(Threads.SNIPPET).takeIf { isText && !it.isNullOrBlank() },
                        date = long(Threads.DATE),
                        unread = int(Threads.READ) == 0,
                    )
                StoredConversation(conversation, messageCount = int(Threads.MESSAGE_COUNT))
            },
        )
    }
}

private fun ContentResolver.readAddresses(): Map<Long, MessageAddress> =
    read(ADDRESSES, null, null, null).use { cursor ->
        cursor
            .rows { long(Threads._ID) to string("address") }
            .filterNot { (_, value) -> value.isNullOrBlank() }
            .associate { (id, value) -> id to MessageAddress(value.orEmpty()) }
    }

/** The list of conversations, without joining it with all the messages. */
private val CONVERSATIONS: Uri =
    Threads.CONTENT_URI
        .buildUpon()
        .appendQueryParameter("simple", "true")
        .build()

/** The addresses that the conversations refer to. */
private val ADDRESSES: Uri = Uri.withAppendedPath(MmsSms.CONTENT_URI, "canonical-addresses")
