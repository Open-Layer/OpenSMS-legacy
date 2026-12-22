package app.opensms.feature.messaging

import app.opensms.core.data.ContactNames
import app.opensms.core.data.ConversationSims
import app.opensms.core.messaging.MessageSender
import app.opensms.core.model.Conversation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformLatest
import javax.inject.Inject

/** Adds to the conversations what Android does not include in their list: the names and the SIMs. */
internal class ConversationDetails
    @Inject
    constructor(
        private val contacts: ContactNames,
        private val sims: ConversationSims,
        private val sender: MessageSender,
    ) {
        /**
         * Adds the details to a list.
         *
         * The first screen appears complete. The rest is loaded little by little, because each detail is a query.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun addTo(conversations: Flow<List<Conversation>>): Flow<List<ConversationItem>> =
            conversations.transformLatest { all ->
                if (all.isEmpty()) emit(emptyList())
                val cards = sender.simsByIdentifier()
                all.chunked(SCREEN).forEachIndexed { index, chunk ->
                    val names = contacts.load(chunk.flatMap { it.recipients })
                    val loaded = (cards.isNotEmpty() && sims.load(chunk)) || names
                    if (loaded || index == 0) emit(all.map { it.withNames(contacts).copy(sim = cards[sims[it.id]]) })
                }
            }

        private companion object {
            const val SCREEN = 20
        }
    }
