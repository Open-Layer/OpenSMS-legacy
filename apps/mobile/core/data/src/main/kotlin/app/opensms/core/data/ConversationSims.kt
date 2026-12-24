package app.opensms.core.data

import android.content.Context
import android.provider.Telephony.Sms
import app.opensms.core.model.Conversation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.jvm.optionals.getOrNull

/** The SIM of the last SMS of each conversation. The list of conversations of Android does not include it. */
@Singleton
class ConversationSims
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        /** A new message changes the date of its conversation, so its SIM is loaded again. */
        private val sims = ConcurrentHashMap<Long, Pair<Long, Optional<Int>>>()

        /**
         * Looks up the SIMs that are not loaded yet. Each one is a query.
         *
         * @return whether there was something to load.
         */
        suspend fun load(conversations: List<Conversation>): Boolean {
            val missing = conversations.filter { sims[it.id]?.first != it.date }
            if (missing.isEmpty()) return false
            withContext(Dispatchers.IO) {
                missing.forEach { sims[it.id] = it.date to Optional.ofNullable(find(it.id)) }
            }
            return true
        }

        /** @return the Android identifier of the SIM, or `null` if it is unknown or is not loaded. */
        operator fun get(conversationId: Long): Int? = sims[conversationId]?.second?.getOrNull()

        private fun find(conversationId: Long): Int? {
            val selection = "${Sms.THREAD_ID} = $conversationId AND ${Sms.TYPE} != ${Sms.MESSAGE_TYPE_DRAFT}"
            return context.contentResolver
                .read(Sms.CONTENT_URI, arrayOf(Sms.SUBSCRIPTION_ID), selection, "${Sms.DATE} DESC, ${Sms._ID} DESC")
                .use { cursor -> cursor.rows { int(Sms.SUBSCRIPTION_ID) }.firstOrNull() }
                ?.takeIf { it >= 0 }
        }
    }
