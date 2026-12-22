package app.opensms.core.data

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.MessageStatus
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** An update of the app must not lose the messages that are waiting. */
@RunWith(RobolectricTestRunner::class)
class GatewayDatabaseTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `the data of the first version is still there`() =
        runTest {
            createFirstVersion()

            val database =
                Room
                    .databaseBuilder<GatewayDatabase>(application, NAME)
                    .setDriver(AndroidSQLiteDriver())
                    .build()

            assertEquals(MessageStatus.QUEUED, database.outgoing().find("a")?.status)
            assertNull(database.accepted().find("a"))
            database.close()
        }

    /** With the schema that Room exported for it. */
    private fun createFirstVersion() {
        val schema = JSONObject(File("schemas/${GatewayDatabase::class.java.name}/1.json").readText())
        val content = schema.getJSONObject("database")
        val file = application.getDatabasePath(NAME).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            content.getJSONArray("entities").objects().forEach { table ->
                val name = table.getString("tableName")
                val indices = table.optJSONArray("indices")?.objects().orEmpty()
                (listOf(table) + indices).forEach {
                    database.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", name))
                }
            }
            val setup = content.getJSONArray("setupQueries")
            repeat(setup.length()) { database.execSQL(setup.getString(it)) }
            database.execSQL("INSERT INTO outgoing_message VALUES ('a', 1, 0, 'QUEUED', NULL, 0, 1, 1, 1, 1)")
            database.version = 1
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = List(length(), ::getJSONObject)

    private companion object {
        const val NAME = "test.db"
    }
}
