package app.opensms.core.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import android.util.Log
import app.opensms.core.model.ContactNumber
import app.opensms.core.model.MessageAddress
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.jvm.optionals.getOrNull

/** Names from the contacts of the phone. The permission is optional: without it, there are no names. */
@Singleton
class ContactNames
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        private val names = ConcurrentHashMap<MessageAddress, Optional<String>>()
        private val access = MutableStateFlow(allowed)

        val allowed: Boolean
            get() = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

        /** Emits at the start and each time that the names have to be loaded again. */
        @OptIn(ExperimentalCoroutinesApi::class)
        val changes: Flow<Unit> =
            access
                .flatMapLatest { allowed ->
                    if (allowed) context.contentResolver.changes(ContactsContract.AUTHORITY_URI) else flowOf(Unit)
                }.onEach { names.clear() }

        /** Android does not announce the changes of a permission, so call it when the app is visible again. */
        fun checkAccess() {
            access.value = allowed
        }

        /**
         * Looks up the names that are not loaded yet. Each one is a query.
         *
         * @return whether there was something to load.
         */
        suspend fun load(addresses: Collection<MessageAddress>): Boolean {
            val missing = addresses.filterNot(names::containsKey)
            if (missing.isEmpty()) return false
            withContext(Dispatchers.IO) { missing.forEach { names[it] = Optional.ofNullable(find(it)) } }
            return true
        }

        /** @return the name, or `null` if it is not a contact or its name is not loaded. */
        operator fun get(address: MessageAddress): String? = names[address]?.getOrNull()

        /** @return the name that the contacts have now, or `null` if it is not a contact. */
        suspend fun lookUp(address: MessageAddress): String? =
            withContext(Dispatchers.IO) { find(address) }.also { names[address] = Optional.ofNullable(it) }

        /** @return the contacts whose name or number starts with [query]. */
        suspend fun search(query: String): List<ContactNumber> =
            withContext(Dispatchers.IO) {
                if (!allowed || query.isBlank()) return@withContext emptyList()
                guarded {
                    context.contentResolver
                        .query(
                            Uri
                                .withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(query.trim()))
                                .buildUpon()
                                .appendQueryParameter(ContactsContract.REMOVE_DUPLICATE_ENTRIES, "true")
                                .build(),
                            NUMBER,
                            null,
                            null,
                            null,
                        )?.use { cursor -> cursor.numbers().take(MAX_RESULTS).toList() }
                }.orEmpty()
            }

        /**
         * Reads the number that the user chose in the contacts app. Android allows it without the permission.
         *
         * @return `null` if it is not a valid number.
         */
        suspend fun read(chosen: Uri): ContactNumber? =
            withContext(Dispatchers.IO) {
                guarded {
                    context.contentResolver.query(chosen, NUMBER, null, null, null)?.use { it.numbers().firstOrNull() }
                }
            }

        private fun Cursor.numbers(): Sequence<ContactNumber> =
            rows { getString(0).orEmpty() to getString(1).orEmpty() }
                .filter { (_, number) -> number.isNotBlank() }
                .map { (name, number) -> ContactNumber(name.ifBlank { number }, MessageAddress(number)) }
                .filter { it.number.isNumber }
                .distinct()

        private fun find(address: MessageAddress): String? {
            // Android would convert the letters of a sender such as a company into digits.
            if (!allowed || !address.isNumber) return null
            return guarded {
                context.contentResolver
                    .query(
                        Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address.value)),
                        arrayOf(PhoneLookup.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { if (it.moveToFirst()) it.getString(0)?.takeIf(String::isNotBlank) else null }
            }
        }

        @Suppress("TooGenericExceptionCaught") // Without the contacts, the app shows and accepts numbers.
        private fun <T> guarded(block: () -> T?): T? =
            try {
                block()
            } catch (e: RuntimeException) {
                Log.w("OpenSMS", "The contacts could not be read: ${e.javaClass.simpleName}")
                null
            }

        private companion object {
            const val MAX_RESULTS = 50
            val NUMBER = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER)
        }
    }
