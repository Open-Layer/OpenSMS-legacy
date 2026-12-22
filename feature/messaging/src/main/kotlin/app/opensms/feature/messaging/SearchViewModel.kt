package app.opensms.feature.messaging

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.data.ContactNames
import app.opensms.core.data.MessageRepository
import app.opensms.core.data.MessageSearch
import app.opensms.core.data.SearchText
import app.opensms.core.model.Conversation
import app.opensms.core.model.FoundMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * @property conversations those with that name or number.
 * @property messages those with that text, with the title of their conversation.
 */
internal data class SearchResults(
    val conversations: List<ConversationItem> = emptyList(),
    val messages: List<Pair<FoundMessage, ConversationItem>> = emptyList(),
) {
    val empty: Boolean get() = conversations.isEmpty() && messages.isEmpty()
}

@HiltViewModel
internal class SearchViewModel
    @Inject
    constructor(
        messages: MessageRepository,
        private val search: MessageSearch,
        private val contacts: ContactNames,
    ) : ViewModel() {
        private val query = MutableStateFlow("")
        private val attempts = MutableStateFlow(0)

        /** `null` while the text is too short. */
        @OptIn(ExperimentalCoroutinesApi::class)
        val results: StateFlow<LoadState<SearchResults?>> =
            attempts
                .flatMapLatest {
                    combine(query, messages.conversations()) { query, conversations -> query.trim() to conversations }
                        .mapLatest { (text, conversations) ->
                            if (text.length < SHORTEST) return@mapLatest null
                            // Does not search with each letter while the user writes quickly.
                            delay(TYPING)
                            find(text, conversations)
                        }.asLoadState()
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY), LoadState.Ready(null))

        fun search(text: String) {
            query.value = text
        }

        fun retry() = attempts.update { it + 1 }

        private suspend fun find(
            text: String,
            all: List<Conversation>,
        ): SearchResults {
            val people = search.conversations(text, all)
            val found = search.messages(SearchText(text), MAX_MESSAGES)
            val byId = all.associateBy { it.id }
            val shown = people + found.mapNotNull { byId[it.conversationId] }
            contacts.load(shown.flatMap { it.recipients })
            return SearchResults(
                conversations = people.map { it.withNames(contacts) },
                messages =
                    found.mapNotNull { result ->
                        byId[result.conversationId]?.let { result to it.withNames(contacts) }
                    },
            )
        }

        private companion object {
            const val SHORTEST = 2
            const val TYPING = 250L
            const val MAX_MESSAGES = 100
        }
    }
