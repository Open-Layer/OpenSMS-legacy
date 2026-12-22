package app.opensms.feature.messaging

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.data.ContactNames
import app.opensms.core.data.MessageRepository
import app.opensms.core.model.Message
import app.opensms.core.model.MessageId
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** @property messages the last ones, the most recent first. */
internal data class ConversationState(
    val title: String?,
    val number: String?,
    val messages: List<Message>,
)

@HiltViewModel(assistedFactory = ConversationViewModel.Factory::class)
internal class ConversationViewModel
    @AssistedInject
    constructor(
        @Assisted private val conversationId: Long,
        private val repository: MessageRepository,
        private val contacts: ContactNames,
    ) : ViewModel() {
        private val attempts = MutableStateFlow(0)
        private val limit = MutableStateFlow(PAGE)

        @OptIn(ExperimentalCoroutinesApi::class)
        val state: StateFlow<LoadState<ConversationState>> =
            combine(limit, attempts) { limit, _ -> limit }
                .flatMapLatest { limit ->
                    combine(
                        repository.conversation(conversationId),
                        repository.messages(conversationId, limit),
                        contacts.changes,
                    ) { conversation, messages, _ ->
                        contacts.load(conversation?.recipients.orEmpty())
                        val item = conversation?.withNames(contacts)
                        ConversationState(item?.title, item?.number, messages)
                    }.asLoadState()
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY), LoadState.Loading)

        fun retry() = attempts.update { it + 1 }

        /** Reads older messages, if the previous ones have already arrived and there are more. */
        fun loadMore() {
            val loaded =
                (state.value as? LoadState.Ready)
                    ?.value
                    ?.messages
                    .orEmpty()
                    .size
            if (loaded == limit.value) limit.value += PAGE
        }

        fun markRead() {
            viewModelScope.launch { repository.markRead(conversationId) }
        }

        fun delete(id: MessageId) {
            viewModelScope.launch { repository.delete(id) }
        }

        fun deleteConversation() {
            viewModelScope.launch { repository.deleteConversation(conversationId) }
        }

        @AssistedFactory
        interface Factory {
            fun create(conversationId: Long): ConversationViewModel
        }

        internal companion object {
            const val PAGE = 100
        }
    }
