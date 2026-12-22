package app.opensms.feature.messaging

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.data.ContactNames
import app.opensms.core.data.MessageRepository
import app.opensms.core.model.ContactNumber
import app.opensms.core.model.MessageAddress
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
internal class NewMessageViewModel
    @Inject
    constructor(
        private val messages: MessageRepository,
        private val contacts: ContactNames,
    ) : ViewModel() {
        private val query = MutableStateFlow("")

        @OptIn(ExperimentalCoroutinesApi::class)
        val suggestions: StateFlow<List<ContactNumber>> =
            combine(query, contacts.changes) { query, _ -> query }
                .mapLatest {
                    // Does not search with each letter while the user writes quickly.
                    delay(TYPING)
                    contacts.search(it)
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY), emptyList())

        private val _namesAllowed = MutableStateFlow(contacts.allowed)
        val namesAllowed: StateFlow<Boolean> = _namesAllowed

        fun checkNames() {
            contacts.checkAccess()
            _namesAllowed.value = contacts.allowed
        }

        fun search(text: String) {
            query.value = text
        }

        suspend fun conversationWith(recipient: MessageAddress): Long = messages.conversationWith(recipient)

        private companion object {
            const val TYPING = 150L
        }
    }

/** @return the number that the user wrote, if it is one. */
internal fun String.toRecipient(): MessageAddress? =
    trim().takeIf { it.isNotEmpty() }?.let(::MessageAddress)?.takeIf { it.isNumber }
