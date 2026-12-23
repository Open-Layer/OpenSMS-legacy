package app.opensms.feature.gateway

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.data.ApiKeyRecord
import app.opensms.core.data.ApiKeyStore
import app.opensms.core.data.ApiMessage
import app.opensms.core.data.AttemptRecord
import app.opensms.core.data.AuditLog
import app.opensms.core.data.AuditRecord
import app.opensms.core.data.MessageEvent
import app.opensms.core.data.MessageFilter
import app.opensms.core.data.Operation
import app.opensms.core.data.OperationFilter
import app.opensms.core.data.Operations
import app.opensms.core.data.SimSummary
import app.opensms.core.messaging.ApiMessages
import app.opensms.core.messaging.SimPool
import app.opensms.core.model.MessageStats
import app.opensms.core.model.MessageStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** How many elements a list has, which grows while the user scrolls. */
internal class ListSize {
    private val _limit = MutableStateFlow(PAGE)
    val limit: StateFlow<Int> = _limit

    /** @param shown how many elements the list has now. */
    fun grow(shown: Int) {
        if (shown >= _limit.value) _limit.value = shown + PAGE
    }

    private companion object {
        const val PAGE = 50
    }
}

/** It is `null` while it loads. */
internal fun <T> Flow<T>.whileVisible(model: ViewModel): StateFlow<T?> =
    stateIn(model.viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY), null)

/** Reads again after each change, but never faster than it can be read. */
private fun <T> Operations.read(block: suspend () -> T): Flow<T> = changes.conflate().map { block() }

private fun <K, T> Operations.read(
    key: Flow<K>,
    block: suspend (K) -> T,
): Flow<T> = combine(changes, key) { _, current -> current }.conflate().map(block)

@HiltViewModel
internal class DashboardViewModel
    @Inject
    constructor(
        operations: Operations,
        gateway: Gateway,
        settings: GatewaySettings,
        pool: SimPool,
    ) : ViewModel() {
        val status: StateFlow<GatewayStatus> = gateway.status
        val options: StateFlow<GatewayOptions?> = settings.options.whileVisible(this)
        val stats: StateFlow<MessageStats?> = operations.read { operations.stats() }.whileVisible(this)
        val sims: StateFlow<List<SimSummary>?> = pool.summaries.onStart { pool.all() }.whileVisible(this)
    }

@HiltViewModel
internal class OperationsViewModel
    @Inject
    constructor(
        operations: Operations,
    ) : ViewModel() {
        val size = ListSize()
        val list: StateFlow<List<Operation>?> =
            operations.read(size.limit) { operations.list(OperationFilter(), after = null, it) }.whileVisible(this)
    }

@HiltViewModel(assistedFactory = OperationViewModel.Factory::class)
internal class OperationViewModel
    @AssistedInject
    constructor(
        @Assisted private val id: String,
        operations: Operations,
        keys: ApiKeyStore,
        private val messages: ApiMessages,
    ) : ViewModel() {
        val size = ListSize()
        val operation: StateFlow<Operation?> = operations.read { operations.find(id) }.whileVisible(this)

        /** The one that the client used. */
        val key: StateFlow<ApiKeyRecord?> =
            combine(operation, keys.all) { operation, all -> all.find { it.id == operation?.record?.apiKeyId } }
                .whileVisible(this)
        val list: StateFlow<List<ApiMessage>?> =
            operations
                .read(size.limit) { operations.messages(MessageFilter(operationId = id), after = null, it) }
                .whileVisible(this)

        fun cancel() {
            viewModelScope.launch { messages.cancelOperation(id) }
        }

        @AssistedFactory
        interface Factory {
            fun create(id: String): OperationViewModel
        }
    }

@HiltViewModel(assistedFactory = MessagesViewModel.Factory::class)
internal class MessagesViewModel
    @AssistedInject
    constructor(
        @Assisted initial: MessageStatus?,
        operations: Operations,
    ) : ViewModel() {
        val size = ListSize()
        private val _status = MutableStateFlow(initial)

        /** The only ones to show, or `null` for all of them. */
        val status: StateFlow<MessageStatus?> = _status
        val list: StateFlow<List<ApiMessage>?> =
            operations
                .read(combine(_status, size.limit, ::Pair)) { (status, limit) ->
                    operations.messages(MessageFilter(status = status), after = null, limit)
                }.whileVisible(this)

        fun show(status: MessageStatus?) {
            _status.value = status
        }

        @AssistedFactory
        interface Factory {
            fun create(initial: MessageStatus?): MessagesViewModel
        }
    }

/** @property attempts each time that the phone tried to send it. */
internal class MessageState(
    val message: ApiMessage,
    val attempts: List<AttemptRecord>,
)

@HiltViewModel(assistedFactory = MessageViewModel.Factory::class)
internal class MessageViewModel
    @AssistedInject
    constructor(
        @Assisted private val id: String,
        operations: Operations,
        private val messages: ApiMessages,
    ) : ViewModel() {
        val state: StateFlow<MessageState?> =
            operations
                .read { operations.message(id)?.let { MessageState(it, operations.attempts(id)) } }
                .whileVisible(this)

        fun cancel() {
            viewModelScope.launch { messages.cancel(id) }
        }

        fun retry() {
            viewModelScope.launch { messages.retry(id) }
        }

        @AssistedFactory
        interface Factory {
            fun create(id: String): MessageViewModel
        }
    }

@HiltViewModel
internal class EventsViewModel
    @Inject
    constructor(
        operations: Operations,
    ) : ViewModel() {
        val size = ListSize()
        private val _onlyErrors = MutableStateFlow(false)
        val onlyErrors: StateFlow<Boolean> = _onlyErrors

        @OptIn(ExperimentalCoroutinesApi::class)
        val list: StateFlow<List<MessageEvent>?> =
            combine(_onlyErrors, size.limit, ::Pair)
                .flatMapLatest { (onlyErrors, limit) -> operations.events(onlyErrors, limit) }
                .conflate()
                .whileVisible(this)

        fun showOnlyErrors(only: Boolean) {
            _onlyErrors.value = only
        }
    }

@HiltViewModel
internal class SecurityLogViewModel
    @Inject
    constructor(
        audit: AuditLog,
    ) : ViewModel() {
        val size = ListSize()

        @OptIn(ExperimentalCoroutinesApi::class)
        val list: StateFlow<List<AuditRecord>?> = size.limit.flatMapLatest(audit::events).whileVisible(this)
    }

/** The data stays ready while the screen rotates, in milliseconds. */
private const val KEEP_READY = 5_000L
