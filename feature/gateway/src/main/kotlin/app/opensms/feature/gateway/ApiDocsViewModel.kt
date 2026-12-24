package app.opensms.feature.gateway

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
internal class ApiDocsViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        gateway: Gateway,
    ) : ViewModel() {
        private val _saved = MutableStateFlow<Boolean?>(null)

        val status: StateFlow<GatewayStatus> = gateway.status

        /** Whether the last copy of the contract could be saved, or `null` if there is none. */
        val saved: StateFlow<Boolean?> = _saved

        /** @param target the file that the user chose. */
        fun save(target: Uri) {
            viewModelScope.launch { _saved.value = withContext(Dispatchers.IO) { context.saveContract(target) } }
        }
    }

/** @return whether the file has the whole contract. */
internal fun Context.saveContract(target: Uri): Boolean =
    try {
        checkNotNull(contentResolver.openOutputStream(target, "wt")).use { output ->
            assets.open(CONTRACT).use { it.copyTo(output) }
        }
        true
    } catch (e: IOException) {
        failed(e)
    } catch (e: IllegalStateException) {
        failed(e)
    } catch (e: SecurityException) {
        failed(e)
    }

private fun failed(e: Exception): Boolean {
    Log.w("OpenSMS", "The contract could not be saved: ${e.javaClass.simpleName}")
    return false
}

/** The build copies it from docs. */
private const val CONTRACT = "openapi.yaml"
