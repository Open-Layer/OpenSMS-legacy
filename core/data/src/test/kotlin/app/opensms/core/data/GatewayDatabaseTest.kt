package app.opensms.core.data

import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.provider.Telephony.Sms
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.OperationStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** An update of the app must not lose the messages that are waiting, nor what happened with the others. */
@RunWith(RobolectricTestRunner::class)
class GatewayDatabaseTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `the data of the first version is still there`() =
        runTest {
            create(version = 1) {
                execSQL("INSERT INTO outgoing_message VALUES ('a', 1, 0, 'QUEUED', NULL, 0, 1, 1, 1, 1)")
            }

            open { messages, _ ->
                val message = checkNotNull(messages.find("a"))
                assertEquals(MessageStatus.QUEUED, message.status)
                assertNull(message.operationId)
            }
        }

    @Test
    fun `each message of the API becomes an operation`() =
        runTest {
            FakeMessageStore.register()
            val smsId = addToStore("+15555550101", "hello")
            create(version = 2) {
                execSQL("INSERT INTO outgoing_message VALUES ('sent', $smsId, 1, 'SENT', NULL, 1, 10, 10, 20, 1)")
                execSQL("INSERT INTO accepted_message VALUES ('sent', 1, 2, 10, '192.168.1.9', 'key', 'content')")
                execSQL("INSERT INTO outgoing_part VALUES ('sent', 1, 0, 1, 0, NULL)")
                execSQL("INSERT INTO outgoing_message VALUES ('busy', 98, 0, 'SENDING', NULL, 1, 11, 11, 11, 1)")
                execSQL("INSERT INTO accepted_message VALUES ('busy', 0, 1, 11, '192.168.1.9', NULL, NULL)")
                execSQL("INSERT INTO accepted_message VALUES ('deleted', 0, 1, 12, '192.168.1.9', 'other', 'x')")
                execSQL("INSERT INTO outgoing_message VALUES ('phone', 99, 0, 'QUEUED', 'NO_SERVICE', 2, 13, 9, 13, 1)")
                execSQL("INSERT INTO accepted_message VALUES ('phone', 0, 1, 13, NULL, NULL, NULL)")
            }

            open { messages, operations ->
                OutgoingRepository(messages, operations, SmsStore(application)).completeOld()

                val sent = checkNotNull(operations.message("sent"))
                assertEquals("+15555550101" to "hello", sent.record.number to sent.text)
                assertEquals(listOf(MessageStatus.SENT, 2, 1), sent.record.run { listOf(status, segments, attempt) })
                assertEquals(20L to null, sent.record.sentAt to sent.record.deliveredAt)
                assertEquals(1, messages.parts("sent", attempt = 1).size)
                assertEquals(MessageStatus.SENT, operations.attempts("sent").single().status)
                assertEquals(MessageStatus.SUBMITTED, messages.find("busy")?.status)
                val phone = checkNotNull(messages.find("phone"))
                assertEquals(MessageStatus.QUEUED to FailureReason.NO_SERVICE, phone.status to phone.failure)
                assertNull(phone.operationId)

                val all = Operations(operations, WebhookStore(webhooks()))
                assertEquals(3, all.count(OperationFilter()))
                val operation = checkNotNull(all.withKey("key"))
                assertEquals("op_sent" to OperationStatus.COMPLETED, operation.run { record.id to stats.toStatus() })
                // A client that repeats its request does not send it again.
                assertEquals("op_deleted", all.withKey("other")?.record?.id)
            }
        }

    @Test
    fun `the operations are still there after adding the SIMs`() =
        runTest {
            create(version = 3) {
                execSQL(
                    "INSERT INTO operations (id, text, client, contentHash, createdAt) " +
                        "VALUES ('op', 'hello', 'x', 'x', 1)",
                )
            }

            val database = DatabaseModule.open(application, NAME)

            assertEquals(
                "hello",
                database
                    .operations()
                    .find("op")
                    ?.text,
            )
            assertEquals(emptyList<SimRecord>(), database.sims().all())
            database.close()
        }

    @Test
    fun `the token of the first versions becomes a key, and the settings are the same`() =
        runTest {
            create(version = 4) {
                execSQL("INSERT INTO settings VALUES ('sim_wait', '48')")
                execSQL("INSERT INTO operations (id, client, createdAt) VALUES ('op', 'x', 1)")
            }
            file("gateway").edit {
                putBoolean("enabled", true)
                putInt("port", 9000)
                putBoolean("history", true)
                putInt("boots", 7)
            }
            file("gateway_token").edit {
                putString("hash", "abc=")
                putLong("created_at", 5)
            }
            file("send_limits").edit { putBoolean("special_numbers", true) }

            val database = DatabaseModule.open(application, NAME)

            assertEquals(
                mapOf(
                    "sim_wait" to "48",
                    "api_enabled" to "true",
                    "api_port" to "9000",
                    "api_vpn" to "false",
                    "api_start_on_boot" to "false",
                    "api_history" to "true",
                    "api_boots" to "7",
                    "special_numbers" to "true",
                ),
                SettingsStore(database.settings()).read(),
            )
            val key = checkNotNull(database.keys().withHash("abc="))
            assertEquals(ApiKeyRecord("key_first", name = null, hash = "abc=", createdAt = 5), key)
            assertNull(database.operations().find("op")?.apiKeyId)
            listOf("gateway", "gateway_token", "send_limits").forEach { assertEquals(0, file(it).all.size) }
            database.close()
        }

    @Test
    fun `without a token there are no keys after the update`() =
        runTest {
            create(version = 4) {}

            val database = DatabaseModule.open(application, NAME)

            assertEquals(emptyList<ApiKeyRecord>(), database.keys().all().first())
            assertEquals("false", SettingsStore(database.settings()).read()["api_enabled"])
            database.close()
        }

    @Test
    fun `the operations are still there after adding the webhooks`() =
        runTest {
            create(version = 5) {
                execSQL("INSERT INTO operations (id, text, client, createdAt) VALUES ('op', 'hello', 'x', 1)")
                execSQL("INSERT INTO api_keys (id, hash, createdAt) VALUES ('key', 'abc=', 1)")
            }

            val database = DatabaseModule.open(application, NAME)

            val operation = checkNotNull(database.operations().find("op"))
            assertEquals(listOf("hello", null, null), operation.run { listOf(text, callbackUrl, completedAt) })
            assertEquals("key", database.keys().withHash("abc=")?.id)
            assertEquals(emptyList<WebhookRecord>(), database.webhooks().all().first())
            database.close()
        }

    @Test
    fun `the operations are still there after adding the dates`() =
        runTest {
            create(version = 6) {
                execSQL(
                    "INSERT INTO operations (id, text, client, callbackUrl, createdAt) VALUES ('op', 'a', 'x', 'u', 1)",
                )
            }

            open { _, operations ->
                val operation = checkNotNull(operations.find("op"))
                assertEquals(listOf("a", "u", null), operation.run { listOf(text, callbackUrl, scheduledAt) })
            }
        }

    private fun file(name: String) = application.getSharedPreferences(name, Context.MODE_PRIVATE)

    private suspend fun open(block: suspend GatewayDatabase.(MessageDao, OperationDao) -> Unit) {
        val database = DatabaseModule.open(application, NAME)
        database.block(database.messages(), database.operations())
        database.close()
    }

    private fun addToStore(
        address: String,
        text: String,
    ): Long {
        val values =
            ContentValues().apply {
                put(Sms.ADDRESS, address)
                put(Sms.BODY, text)
            }
        return ContentUris.parseId(checkNotNull(application.contentResolver.insert(Sms.CONTENT_URI, values)))
    }

    /** With the schema that Room exported for it. */
    private fun create(
        version: Int,
        insert: SQLiteDatabase.() -> Unit,
    ) {
        val schema = JSONObject(File("schemas/${GatewayDatabase::class.java.name}/$version.json").readText())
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
            database.insert()
            database.version = version
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = List(length(), ::getJSONObject)

    private companion object {
        const val NAME = "test.db"
    }
}
