package app.opensms.core.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * What a client needs to use the API. Its value is not here, so nobody can read it from the phone.
 *
 * @property name the one that the user wrote, or `null` if OpenSMS created it when the user turned on the API.
 * @property hash SHA-256 of the value, in base 64.
 * @property hint the last characters of the value, so that the user recognizes it. The first versions did not keep it.
 * @property revokedAt since when it does not work, or `null` if it works.
 */
@Entity(tableName = "api_keys", indices = [Index("hash", unique = true)])
data class ApiKeyRecord(
    @PrimaryKey val id: String,
    val name: String?,
    val hash: String,
    val hint: String? = null,
    val createdAt: Long,
    val lastUsedAt: Long? = null,
    val revokedAt: Long? = null,
) {
    override fun toString(): String = "ApiKeyRecord(id=$id, revokedAt=$revokedAt)"
}

@Dao
internal interface ApiKeyDao {
    /** In the order in which the user created them. A key that is replaced stays in its place. */
    @Query("SELECT * FROM api_keys ORDER BY rowid")
    fun all(): Flow<List<ApiKeyRecord>>

    @Query("SELECT * FROM api_keys WHERE id = :id")
    suspend fun find(id: String): ApiKeyRecord?

    @Query("SELECT * FROM api_keys WHERE hash = :hash AND revokedAt IS NULL")
    suspend fun withHash(hash: String): ApiKeyRecord?

    @Upsert
    suspend fun save(key: ApiKeyRecord)

    @Query("UPDATE api_keys SET lastUsedAt = :time WHERE id = :id")
    suspend fun setLastUse(
        id: String,
        time: Long,
    )

    @Query("DELETE FROM api_keys WHERE revokedAt < :time")
    suspend fun deleteRevoked(time: Long)
}

/** The keys of the API in the local database. */
class ApiKeyStore
    @Inject
    internal constructor(
        private val dao: ApiKeyDao,
    ) {
        /** From the oldest to the newest, also the ones that do not work anymore. */
        val all: Flow<List<ApiKeyRecord>> get() = dao.all()

        suspend fun find(id: String): ApiKeyRecord? = dao.find(id)

        /** @return the key that works and has this hash. */
        suspend fun withHash(hash: String): ApiKeyRecord? = dao.withHash(hash)

        suspend fun save(key: ApiKeyRecord) = dao.save(key)

        suspend fun setLastUse(
            id: String,
            time: Long,
        ) = dao.setLastUse(id, time)
    }
