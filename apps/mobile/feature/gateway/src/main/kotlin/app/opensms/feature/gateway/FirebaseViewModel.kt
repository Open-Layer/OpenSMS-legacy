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
import kotlinx.io.asSource
import kotlinx.io.buffered
import kotlinx.io.readString
import java.io.IOException
import javax.inject.Inject

/** What the user can change of Firebase. */
internal interface FirebaseActions {
    fun setEnabled(enabled: Boolean)

    fun forget()
}

@HiltViewModel
internal class FirebaseViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val settings: FirebaseSettings,
        private val link: FirebaseLink,
    ) : ViewModel(),
        FirebaseActions {
        private val chosen = MutableStateFlow<FirebaseFile?>(null)

        val setup: StateFlow<FirebaseSetup?> = settings.setup.whileVisible(this)
        val status: StateFlow<FirebaseStatus> = link.status

        /** The last file that the user chose, or `null` if there is none. */
        val file: StateFlow<FirebaseFile?> = chosen

        /** What the user has to write in Firebase to get the file. */
        val packageName: String get() = context.packageName

        fun load(source: Uri) {
            viewModelScope.launch {
                val file = FirebaseFile.parse(withContext(Dispatchers.IO) { read(source) }, packageName)
                if (file is FirebaseFile.Valid) settings.update { it.copy(project = file.project) }
                chosen.value = file
            }
        }

        override fun setEnabled(enabled: Boolean) {
            viewModelScope.launch { settings.update { it.copy(enabled = enabled && it.project != null) } }
        }

        override fun forget() {
            chosen.value = null
            viewModelScope.launch { link.forget() }
        }

        /** @return nothing if it is not possible, or if it is too large to be the right file. */
        private fun read(source: Uri): String =
            try {
                val content =
                    context.contentResolver
                        .openInputStream(source)
                        ?.asSource()
                        ?.buffered()
                content?.use { if (it.request(FirebaseFile.MAX_BYTES + 1)) "" else it.readString() }.orEmpty()
            } catch (e: IOException) {
                Log.w("OpenSMS", "The file could not be read: ${e.javaClass.simpleName}")
                ""
            }
    }
