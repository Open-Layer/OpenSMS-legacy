package app.opensms.feature.messaging

import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** What a screen knows about its data. */
internal sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>

    /** The message store could not be read. */
    data object Failed : LoadState<Nothing>

    data class Ready<T>(
        val value: T,
    ) : LoadState<T>
}

internal fun <T> Flow<T>.asLoadState(): Flow<LoadState<T>> =
    map<T, LoadState<T>> { LoadState.Ready(it) }.catch {
        // The message of the exception could contain data of the SMS.
        Log.w("OpenSMS", "The messages could not be read: ${it.javaClass.simpleName}")
        emit(LoadState.Failed)
    }

/** How long the data stays ready after closing a screen, for example while it rotates. */
internal const val KEEP_READY = 5_000L
