package app.opensms.feature.gateway

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.opensms.core.data.ApiKeyRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the user can do with the keys. */
internal interface KeyActions {
    fun create(name: String)

    fun replace(id: String)

    fun revoke(id: String)
}

@HiltViewModel
internal class KeysViewModel
    @Inject
    constructor(
        private val keys: ApiKeys,
    ) : ViewModel(),
        KeyActions {
        private val _newKey = MutableStateFlow<String?>(null)

        /** The key that the user has to copy now, because it cannot be read again. */
        val newKey: StateFlow<String?> = _newKey
        val list: StateFlow<List<ApiKeyRecord>?> = keys.all.whileVisible(this)

        override fun create(name: String) {
            viewModelScope.launch { _newKey.value = keys.create(name) }
        }

        override fun replace(id: String) {
            viewModelScope.launch { _newKey.value = keys.replace(id) }
        }

        override fun revoke(id: String) {
            viewModelScope.launch { keys.revoke(id) }
        }

        fun forgetNewKey() {
            _newKey.value = null
        }
    }
