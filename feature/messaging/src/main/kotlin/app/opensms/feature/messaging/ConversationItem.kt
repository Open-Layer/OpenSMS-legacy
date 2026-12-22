package app.opensms.feature.messaging

import app.opensms.core.data.ContactNames
import app.opensms.core.model.Conversation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformLatest

/**
 * A conversation with the names of its contacts.
 *
 * @property title names or numbers of the recipients, or `null` if they are unknown.
 * @property number number of the only recipient, if [title] has a name instead.
 */
internal data class ConversationItem(
    val conversation: Conversation,
    val title: String?,
    val number: String?,
)

internal fun Conversation.withNames(contacts: ContactNames): ConversationItem {
    val names = recipients.map { contacts[it] }
    return ConversationItem(
        conversation = this,
        title = recipients.indices.joinToString { names[it] ?: recipients[it].value }.ifEmpty { null },
        number = recipients.singleOrNull()?.value.takeIf { names.singleOrNull() != null },
    )
}

/**
 * Adds the names of the contacts.
 *
 * The first screen appears with its names. The rest are loaded little by little, because each one is a query.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<List<Conversation>>.withNames(contacts: ContactNames): Flow<List<ConversationItem>> =
    transformLatest { conversations ->
        if (conversations.isEmpty()) emit(emptyList())
        conversations.chunked(SCREEN).forEachIndexed { index, chunk ->
            val loaded = contacts.load(chunk.flatMap { it.recipients })
            if (loaded || index == 0) emit(conversations.map { it.withNames(contacts) })
        }
    }

private const val SCREEN = 20
