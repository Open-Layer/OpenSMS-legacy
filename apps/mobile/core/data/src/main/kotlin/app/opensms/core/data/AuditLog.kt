package app.opensms.core.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import app.opensms.core.model.AuditAction
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Something that changed who can use the API, or how.
 *
 * @property detail the name of the key or the address, if any.
 */
@Entity(tableName = "audit_events")
data class AuditRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val action: AuditAction,
    val detail: String? = null,
    val createdAt: Long,
)

@Dao
internal interface AuditDao {
    @Insert
    suspend fun add(event: AuditRecord)

    @Query("SELECT * FROM audit_events ORDER BY id DESC LIMIT :limit")
    fun list(limit: Int): Flow<List<AuditRecord>>

    @Query("DELETE FROM audit_events WHERE createdAt < :time")
    suspend fun deleteBefore(time: Long)
}

/** The security log of the phone. It never has keys, texts or phone numbers. */
class AuditLog
    @Inject
    internal constructor(
        private val dao: AuditDao,
    ) {
        /** @return the events, from the newest to the oldest. */
        fun events(limit: Int): Flow<List<AuditRecord>> = dao.list(limit)

        suspend fun add(
            action: AuditAction,
            now: Long,
            detail: String? = null,
        ) = dao.add(AuditRecord(action = action, detail = detail, createdAt = now))
    }
