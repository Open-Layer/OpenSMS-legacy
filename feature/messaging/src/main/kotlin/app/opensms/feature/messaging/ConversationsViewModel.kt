package app.opensms.feature.messaging

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.data.ContactNames
import app.opensms.core.data.MessageRepository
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
import javax.inject.Inject

@HiltViewModel
internal class ConversationsViewModel
    @Inject
    constructor(
        private val messages: MessageRepository,
        private val contacts: ContactNames,
    ) : ViewModel() {
        private val attempts = MutableStateFlow(0)

        @OptIn(ExperimentalCoroutinesApi::class)
        val state: StateFlow<LoadState<List<ConversationItem>>> =
            attempts
                .flatMapLatest {
                    combine(messages.conversations(), contacts.changes) { conversations, _ -> conversations }
                        .withNames(contacts)
                        .asLoadState()
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY), LoadState.Loading)

        private val _namesAllowed = MutableStateFlow(contacts.allowed)
        val namesAllowed: StateFlow<Boolean> = _namesAllowed

        fun checkNames() {
            contacts.checkAccess()
            _namesAllowed.value = contacts.allowed
        }

        fun retry() = attempts.update { it + 1 }

        fun delete(conversationId: Long) {
            viewModelScope.launch { messages.deleteConversation(conversationId) }
        }
    }
