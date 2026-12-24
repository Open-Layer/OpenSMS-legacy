package app.opensms.core.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** What the user chose on the phone. */
@Entity(tableName = "settings")
internal data class SettingRecord(
    @PrimaryKey val name: String,
    val value: String,
)

@Dao
internal interface SettingDao {
    @Query("SELECT * FROM settings")
    fun all(): Flow<List<SettingRecord>>

    @Upsert
    suspend fun save(settings: List<SettingRecord>)
}

/** The settings of the local database. Each one has a name that never changes. */
class SettingsStore
    @Inject
    internal constructor(
        private val dao: SettingDao,
    ) {
        /** It emits again after each change. */
        val all: Flow<Map<String, String>> get() = dao.all().map { all -> all.associate { it.name to it.value } }

        suspend fun read(): Map<String, String> = all.first()

        suspend fun save(
            name: String,
            value: String,
        ) = save(mapOf(name to value))

        /** All of them or none. */
        suspend fun save(values: Map<String, String>) = dao.save(values.map { SettingRecord(it.key, it.value) })
    }
