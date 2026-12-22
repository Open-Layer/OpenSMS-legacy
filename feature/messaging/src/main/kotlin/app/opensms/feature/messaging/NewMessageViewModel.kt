package app.opensms.feature.messaging

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.data.ContactNames
import app.opensms.core.data.MessageRepository
import app.opensms.core.messaging.MessageSender
import app.opensms.core.model.ContactNumber
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.SimCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
internal class NewMessageViewModel
    @Inject
    constructor(
        private val messages: MessageRepository,
        private val contacts: ContactNames,
        private val sender: MessageSender,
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

        private val selection = SimSelection(sender)
        val sim: StateFlow<SimChoice> = selection.choice

        val simulated: Boolean = sender.simulated

        /** The permissions and the SIMs can change while the app is not visible. */
        fun onVisible() {
            contacts.checkAccess()
            _namesAllowed.value = contacts.allowed
            selection.check()
        }

        fun selectSim(sim: SimCard) = selection.select(sim)

        fun countParts(text: String): Int = sender.countParts(text)

        fun search(text: String) {
            query.value = text
        }

        /** @return the name of the contact with that number, or `null` if there is none. */
        suspend fun nameOf(number: MessageAddress): String? = contacts.lookUp(number)

        /** @return the number that the user chose in the contacts app, if it is valid. */
        suspend fun picked(contact: Uri): ContactNumber? = contacts.read(contact)

        suspend fun conversationWith(recipient: MessageAddress): Long = messages.conversationWith(recipient)

        /**
         * Sends a separate message to each one. Closing the screen does not leave it halfway.
         *
         * @return those whose message was not accepted.
         */
        suspend fun send(
            recipients: List<MessageAddress>,
            text: String,
        ): List<MessageAddress> =
            withContext(NonCancellable) { recipients.filterNot { sender.send(it, text, sim.value.selected) } }

        private companion object {
            const val TYPING = 150L
        }
    }
