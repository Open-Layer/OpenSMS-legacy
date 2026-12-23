package app.opensms.feature.gateway

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.data.DeliveryRecord
import app.opensms.core.data.WebhookOutbox
import app.opensms.core.data.WebhookRecord
import app.opensms.core.data.WebhookSummary
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/** @property summary `null` if there are no recent deliveries. */
internal class WebhookState(
    val webhook: WebhookRecord,
    val summary: WebhookSummary? = null,
)

/** What the user can do with the webhooks of the list. */
internal interface WebhookActions {
    fun enable(
        id: String,
        enabled: Boolean,
    )

    fun replaceSecret(id: String)

    fun delete(id: String)
}

@HiltViewModel
internal class WebhooksViewModel
    @Inject
    constructor(
        private val webhooks: Webhooks,
        outbox: WebhookOutbox,
    ) : ViewModel(),
        WebhookActions {
        private val _newSecret = MutableStateFlow<String?>(null)

        /** The secret that the user has to copy now, because it cannot be read again. */
        val newSecret: StateFlow<String?> = _newSecret
        val list: StateFlow<List<WebhookState>?> =
            combine(webhooks.all, outbox.summaries) { all, summaries ->
                all.map { webhook -> WebhookState(webhook, summaries.find { it.webhookId == webhook.id }) }
            }.conflate().whileVisible(this)

        override fun enable(
            id: String,
            enabled: Boolean,
        ) {
            viewModelScope.launch { webhooks.enable(id, enabled) }
        }

        override fun replaceSecret(id: String) {
            viewModelScope.launch { _newSecret.value = webhooks.replaceSecret(id) }
        }

        override fun delete(id: String) {
            viewModelScope.launch { webhooks.delete(id) }
        }

        fun forgetNewSecret() {
            _newSecret.value = null
        }
    }

@HiltViewModel(assistedFactory = WebhookViewModel.Factory::class)
internal class WebhookViewModel
    @AssistedInject
    constructor(
        @Assisted private val id: String?,
        private val webhooks: Webhooks,
    ) : ViewModel() {
        private val _webhook = MutableStateFlow<WebhookRecord?>(null)
        private val _newSecret = MutableStateFlow<String?>(null)
        private val _saved = MutableStateFlow(false)

        /** The one to change, or `null` while it loads and for a new one. */
        val webhook: StateFlow<WebhookRecord?> = _webhook

        /** The secret that the user has to copy now, because it cannot be read again. */
        val newSecret: StateFlow<String?> = _newSecret

        /** Whether there is nothing else to do in this screen. */
        val saved: StateFlow<Boolean> = _saved

        init {
            viewModelScope.launch { _webhook.value = id?.let { webhooks.find(it) } }
        }

        fun save(draft: WebhookDraft) {
            viewModelScope.launch {
                if (id == null) {
                    _newSecret.value = webhooks.create(draft)
                } else {
                    webhooks.change(id, draft)
                    _saved.value = true
                }
            }
        }

        fun forgetNewSecret() {
            _newSecret.value = null
            _saved.value = true
        }

        @AssistedFactory
        interface Factory {
            fun create(id: String?): WebhookViewModel
        }
    }

@HiltViewModel
internal class DeliveriesViewModel
    @Inject
    constructor(
        outbox: WebhookOutbox,
        webhooks: Webhooks,
    ) : ViewModel() {
        val size = ListSize()

        /** The system of each webhook. */
        val hosts: StateFlow<Map<String, String>?> =
            webhooks.all.map { all -> all.associate { it.id to it.host() } }.whileVisible(this)

        @OptIn(ExperimentalCoroutinesApi::class)
        val list: StateFlow<List<DeliveryRecord>?> =
            size.limit
                .flatMapLatest(outbox::deliveries)
                .conflate()
                .whileVisible(this)
    }
