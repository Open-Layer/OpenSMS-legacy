package app.opensms.core.data

import android.content.Context
import android.content.SharedPreferences
import androidx.room3.ProvidedAutoMigrationSpec
import androidx.room3.RoomDatabase
import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection

/**
 * The first versions had the token and the settings of the API in files. The token becomes the first key, so the
 * clients do not have to change anything.
 */
@ProvidedAutoMigrationSpec
internal class MoveSettings(
    private val context: Context,
) : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        val api = context.file(API)
        connection.save("api_enabled", api.getBoolean("enabled", false))
        connection.save("api_port", api.getInt("port", DEFAULT_PORT))
        connection.save("api_vpn", api.getBoolean("vpn", false))
        connection.save("api_start_on_boot", api.getBoolean("start_on_boot", false))
        connection.save("api_history", api.getBoolean("history", false))
        if ("boots" in api) connection.save("api_boots", api.getInt("boots", 0))
        connection.save("special_numbers", context.file(DESTINATIONS).getBoolean("special_numbers", false))

        val token = context.file(TOKEN)
        val hash = token.getString("hash", null) ?: return
        connection.prepare("INSERT INTO api_keys (id, hash, createdAt) VALUES ('key_first', ?, ?)").use {
            it.bindText(1, hash)
            it.bindLong(2, token.getLong("created_at", 0))
            it.step()
        }
    }

    private fun SQLiteConnection.save(
        name: String,
        value: Any,
    ) {
        prepare("INSERT OR REPLACE INTO settings (name, value) VALUES (?, ?)").use {
            it.bindText(1, name)
            it.bindText(2, value.toString())
            it.step()
        }
    }
}

/** Only after the database has everything, because a migration can fail and start again. */
internal class DeleteOldSettings(
    private val context: Context,
) : RoomDatabase.Callback() {
    override suspend fun onOpen(connection: SQLiteConnection) {
        listOf(API, TOKEN, DESTINATIONS).forEach(context::deleteSharedPreferences)
    }
}

private fun Context.file(name: String): SharedPreferences = getSharedPreferences(name, Context.MODE_PRIVATE)

private const val API = "gateway"
private const val TOKEN = "gateway_token"
private const val DESTINATIONS = "send_limits"
private const val DEFAULT_PORT = 8080
