package app.opensms.core.data

import android.content.Context
import android.provider.Telephony.Sms
import android.telephony.PhoneNumberUtils
import app.opensms.core.model.Conversation
import app.opensms.core.model.FoundMessage
import app.opensms.core.model.Message
import app.opensms.core.model.MessageId
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Looks for messages directly in the store of Android. What the user writes never appears in the log. */
class MessageSearch
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val contacts: ContactNames,
    ) {
        private val resolver = context.contentResolver

        /** @return the SMS that contain the text, the most recent first. */
        suspend fun messages(
            text: SearchText,
            limit: Int,
        ): List<FoundMessage> =
            withContext(Dispatchers.IO) {
                resolver
                    .read(
                        Sms.CONTENT_URI,
                        arrayOf(Sms._ID, Sms.THREAD_ID, Sms.BODY, Sms.DATE),
                        "${Sms.BODY} LIKE ? ESCAPE '\\' AND ${Sms.TYPE} != ${Sms.MESSAGE_TYPE_DRAFT}",
                        "${Sms.DATE} DESC, ${Sms._ID} DESC",
                        arrayOf(text.pattern),
                    ).use { cursor ->
                        cursor
                            .rows {
                                // The user has already written something else.
                                ensureActive()
                                val id = MessageId(MessageId.Type.SMS, long(Sms._ID))
                                FoundMessage(
                                    conversationId = long(Sms.THREAD_ID),
                                    message = Message(id, string(Sms.BODY).orEmpty(), long(Sms.DATE)),
                                )
                            }.filter { text.positionIn(it.message.text.orEmpty()) != null }
                            .take(limit)
                            .toList()
                    }
            }

        /** @return those with a contact whose name starts like the text, or with a number that contains it. */
        suspend fun conversations(
            text: String,
            all: List<Conversation>,
        ): List<Conversation> {
            val people = contacts.search(text).map { it.number.value }
            val digits =
                text.filter { it.isDigit() }.takeIf {
                    text.all { char ->
                        char.isDigit() || char in SEPARATORS
                    }
                }
            return all.filter { conversation ->
                conversation.recipients.any { recipient ->
                    val value = recipient.value
                    value.contains(text.trim(), ignoreCase = true) ||
                        (!digits.isNullOrEmpty() && value.filter { it.isDigit() }.contains(digits)) ||
                        (recipient.isNumber && people.any { sameNumber(it, value) })
                }
            }
        }

        // The number of a contact can have no country code. The alternative to this function requires Android 12.
        @Suppress("DEPRECATION")
        private fun sameNumber(
            one: String,
            other: String,
        ): Boolean = PhoneNumberUtils.compare(one, other)

        private companion object {
            const val SEPARATORS = " +-()."
        }
    }
