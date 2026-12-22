package app.opensms.feature.messaging

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.data.ContactNames
import app.opensms.core.data.MessageRepository
import app.opensms.core.messaging.MessageSender
import app.opensms.core.model.Message
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageId
import app.opensms.core.model.SimCard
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

/**
 * @property messages the last ones, the most recent first.
 * @property recipient who receives the messages, or `null` if the user cannot write in this conversation.
 */
internal data class ConversationState(
    val title: String?,
    val number: String?,
    val messages: List<Message>,
    val recipient: MessageAddress? = null,
    val group: Boolean = false,
)

/** @property selected the SIM that sends the next message, or `null` if there is none. */
internal data class SimChoice(
    val sims: List<SimCard> = emptyList(),
    val selected: SimCard? = null,
)

@HiltViewModel(assistedFactory = ConversationViewModel.Factory::class)
internal class ConversationViewModel
    @AssistedInject
    constructor(
        @Assisted private val conversationId: Long,
        private val repository: MessageRepository,
        private val contacts: ContactNames,
        private val sender: MessageSender,
        private val notifications: MessageNotifications,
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
                        val recipients = conversation?.recipients.orEmpty()
                        contacts.load(recipients)
                        val item = conversation?.withNames(contacts)
                        ConversationState(
                            item?.title,
                            item?.number,
                            messages,
                            conversation?.recipient,
                            recipients.size > 1,
                        )
                    }.asLoadState()
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY), LoadState.Loading)

        private val _sim = MutableStateFlow(SimChoice())
        val sim: StateFlow<SimChoice> = _sim

        val simulated: Boolean = sender.simulated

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

        /** The SIMs can change while the app is not visible. Keeps the choice of the user if it is still possible. */
        private fun checkSims() {
            val sims = sender.sims()
            _sim.update { choice ->
                SimChoice(sims, sims.find { it.slot == choice.selected?.slot } ?: sender.defaultSim())
            }
        }

        fun selectSim(sim: SimCard) = _sim.update { it.copy(selected = sim) }

        fun countParts(text: String): Int = sender.countParts(text)

        /** @return whether the message was accepted. If not, the user must keep the text. */
        suspend fun send(text: String): Boolean {
            val recipient = (state.value as? LoadState.Ready)?.value?.recipient ?: return false
            return sender.send(recipient, text, sim.value.selected)
        }

        suspend fun sendAgain(id: MessageId): Boolean = sender.sendAgain(id, sim.value.selected)

        fun markRead() {
            viewModelScope.launch {
                repository.markRead(conversationId)
                notifications.clear(conversationId)
            }
        }

        /** While the user is looking at the conversation, its messages are not notified. */
        fun onVisible(visible: Boolean) {
            notifications.setVisible(conversationId, visible)
            if (visible) checkSims()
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
