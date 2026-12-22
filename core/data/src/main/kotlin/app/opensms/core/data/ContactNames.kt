package app.opensms.core.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.PhoneLookup
import android.telephony.PhoneNumberUtils
import android.util.Log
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

        @Suppress("TooGenericExceptionCaught") // Without a name, the app shows the number.
        private fun find(address: MessageAddress): String? {
            // Android would convert the letters of a sender such as a company into digits.
            if (!allowed ||
                !PhoneNumberUtils.isGlobalPhoneNumber(address.value.filterNot { it in SEPARATORS })
            ) {
                return null
            }
            return try {
                context.contentResolver
                    .query(
                        Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address.value)),
                        arrayOf(PhoneLookup.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { if (it.moveToFirst()) it.getString(0)?.takeIf(String::isNotBlank) else null }
            } catch (e: RuntimeException) {
                Log.w("OpenSMS", "The contacts could not be read: ${e.javaClass.simpleName}")
                null
            }
        }

        private companion object {
            const val SEPARATORS = " ()-."
        }
    }
