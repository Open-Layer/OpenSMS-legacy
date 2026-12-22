package app.opensms.feature.messaging

import app.opensms.core.data.ContactNames
import app.opensms.core.model.Conversation
import app.opensms.core.model.SimCard

/**
 * A conversation with what the list shows about it.
 *
 * @property title names or numbers of the recipients, or `null` if they are unknown.
 * @property number number of the only recipient, if [title] has a name instead.
 * @property sim the one of the last message, if the phone can have several.
 */
internal data class ConversationItem(
    val conversation: Conversation,
    val title: String?,
    val number: String?,
    val sim: SimCard? = null,
) {
    /** The name of the only recipient, if it is a contact. */
    val contactName: String? get() = title.takeIf { number != null }
}

internal fun Conversation.withNames(contacts: ContactNames): ConversationItem {
    val names = recipients.map { contacts[it] }
    return ConversationItem(
        conversation = this,
        title = recipients.indices.joinToString { names[it] ?: recipients[it].value }.ifEmpty { null },
        number = recipients.singleOrNull()?.value.takeIf { names.singleOrNull() != null },
    )
}
