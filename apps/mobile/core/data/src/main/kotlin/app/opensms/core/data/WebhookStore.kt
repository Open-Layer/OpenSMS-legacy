package app.opensms.core.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import app.opensms.core.model.WebhookEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * A system that wants to know what happens to the messages of the API.
 *
 * @property url where it receives the events. Only the user can choose it, on the phone.
 * @property secret what signs the events. It is encrypted.
 * @property events the names of the ones that it wants, with commas.
 * @property always whether it receives the events of all the messages. Without it, only the ones of the requests that
 *   ask for it.
 */
@Entity(tableName = "webhooks")
data class WebhookRecord(
    @PrimaryKey val id: String,
    val url: String,
    val secret: String,
    val events: String,
    val always: Boolean,
    val enabled: Boolean = true,
    val createdAt: Long,
) {
    /** Without the address, because it can have a password in its query. */
    override fun toString(): String = "WebhookRecord(id=$id, enabled=$enabled)"
}

/** The events that the user chose. The ones of a newer version are ignored. */
val WebhookRecord.chosen: Set<WebhookEvent>
    get() {
        val names = events.split(SEPARATOR)
        return WebhookEvent.entries.filter { it.name in names }.toSet()
    }

/** The value of [WebhookRecord.events], always in the same order. */
fun Set<WebhookEvent>.toText(): String = WebhookEvent.entries.filter { it in this }.joinToString(SEPARATOR) { it.name }

private const val SEPARATOR = ","

/** @return the enabled one that a request can use to receive events in that address. The most specific one wins. */
internal fun List<WebhookRecord>.covering(callback: String): WebhookRecord? {
    val address = WebAddress.parse(callback) ?: return null
    return filter { it.enabled && WebAddress.parse(it.url)?.covers(address) == true }.maxByOrNull { it.url.length }
}

@Dao
internal interface WebhookDao {
    @Query("SELECT * FROM webhooks ORDER BY rowid")
    fun all(): Flow<List<WebhookRecord>>

    @Query("SELECT * FROM webhooks WHERE id = :id")
    suspend fun find(id: String): WebhookRecord?

    @Upsert
    suspend fun save(webhook: WebhookRecord)

    @Query("DELETE FROM webhooks WHERE id = :id")
    suspend fun delete(id: String)
}

/** The webhooks of the user. */
class WebhookStore
    @Inject
    internal constructor(
        private val dao: WebhookDao,
    ) {
        /** In the order in which the user created them. */
        val all: Flow<List<WebhookRecord>> get() = dao.all()

        suspend fun find(id: String): WebhookRecord? = dao.find(id)

        suspend fun save(webhook: WebhookRecord) = dao.save(webhook)

        /** Also forgets its deliveries. */
        suspend fun delete(id: String) = dao.delete(id)

        /** @return whether the user authorized this address. */
        suspend fun allows(callback: String): Boolean = dao.all().first().covering(callback) != null
    }
