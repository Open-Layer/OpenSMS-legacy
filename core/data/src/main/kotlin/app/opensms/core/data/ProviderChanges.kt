package app.opensms.core.data

import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** Emits at the start and after the changes under [uri]. Several changes in a row can emit only once. */
internal fun ContentResolver.changes(uri: Uri): Flow<Unit> =
    callbackFlow {
        val observer =
            object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    trySend(Unit)
                }
            }
        registerContentObserver(uri, true, observer)
        send(Unit)
        awaitClose { unregisterContentObserver(observer) }
    }.conflate()
