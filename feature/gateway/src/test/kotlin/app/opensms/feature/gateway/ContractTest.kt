package app.opensms.feature.gateway

import android.Manifest
import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.provider.Telephony.Sms
import android.telephony.SubscriptionManager
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.FakeMessageStore
import app.opensms.core.messaging.FakeMessaging
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageId
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSubscriptionManager.SubscriptionInfoBuilder
import java.net.URLEncoder
import java.time.Duration

/** Compares the real server with docs/openapi.yaml. The transport is simulated, so nothing is sent. */
@RunWith(RobolectricTestRunner::class)
class ContractTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val clock = TestClock()
    private val messaging = FakeMessaging(application, clock = clock)
    private val token = GatewayToken(application, clock)
    private val valid = token.create()
    private val port = freePort()
    private val client = TestClient(port)
    private val contract = Contract()
    private val seen = mutableSetOf<String>()
    private val seenCodes = mutableSetOf<String?>()
    private var allowed = true
    private val settings = GatewaySettings(application)
    private val api =
        GatewayApi(
            GatewayAccess(token, FailedAttempts(clock)),
            MessagesApi(messaging.api, HistoryApi(messaging.history, settings)),
        )
    private val server =
        GatewayServer(setOf(LOCALHOST), port) {
            api.install(this, GatewayPlace(setOf("127.0.0.1:$port")) { allowed })
        }

    @Before
    fun start() {
        FakeMessageStore.register()
        shadowOf(application).grantPermissions(Manifest.permission.READ_PHONE_STATE)
        shadowOf(application.getSystemService(SubscriptionManager::class.java))
            .setActiveSubscriptionInfos(sim(id = 5, slot = 0, name = "Work"), sim(id = 8, slot = 1, name = "Home"))
        runBlocking { server.start() }
    }

    @After
    fun stop() = runBlocking { server.stop() }

    @Test
    fun `the server does what the document says`() {
        checkMessages()
        checkErrors()
        checkHistory()
        checkLimits()
        OPERATIONS.forEach { checkAccess(it) }

        assertEquals("Answers of the document that the server never gave", emptySet<String>(), contract.answers - seen)
        // They are not of one operation. Other tests check them, except the unexpected errors.
        val general = setOf("not_found", "method_not_allowed", "internal_error")
        assertEquals("Codes that the server never gave", general, contract.problemCodes - seenCodes)
    }

    private fun checkMessages() {
        assertEquals(200, call("GET /v1/health").status)
        assertEquals(
            """{"sims":[{"slot":1,"name":"Work","default":true},{"slot":2,"name":"Home","default":false}]}""",
            call("GET /v1/sims").body,
        )

        val accepted = send("""{"to":"+15555550101","text":"Hello ñ €","sim":2}""", key = "a")
        val message = accepted.json()
        assertEquals(202, accepted.status)
        assertEquals("/v1/messages/${message.text("id")}", accepted.headers["location"])
        assertEquals("sending", message.text("status"))
        assertEquals("2", message.text("sim"))
        assertEquals("outgoing" to "+15555550101", message.text("direction") to message.text("to"))
        assertEquals("Hello ñ €" to 1, messaging.sent.single().run { text to simSlot })
        assertEquals("2026-01-01T00:00:00.000Z", message.text("acceptedAt"))
        assertEquals(message, call("GET /v1/messages/{id}", id = message.text("id")).json())

        val repeated = send("""{"to":"+15555550101","text":"Hello ñ €","sim":2}""", key = "a")
        assertEquals(200 to message, repeated.status to repeated.json())
        assertEquals(1, messaging.sent.size)

        messaging.rejectWith(FailureReason.INVALID_MESSAGE)
        val failed = send("""{"to":"+15555550101","text":"Hello","sim":null}""").json()
        assertEquals("failed" to "invalid_message", failed.text("status") to failed.text("failure"))
        messaging.rejectWith(null)
    }

    private fun checkErrors() {
        val sent = messaging.sent.size
        val message = """{"to":"+15555550101","text":"Hello"}"""
        assertProblem(400, "invalid_json", send("{"))
        assertProblem(400, "invalid_json", send("[]"))
        assertProblem(400, "invalid_idempotency_key", send(message, key = "a b"))
        assertProblem(413, "request_too_large", send("""{"to":"+15555550101","text":"${"a".repeat(70_000)}"}"""))
        assertProblem(415, "unsupported_media_type", send(message, type = "text/plain"))
        assertProblem(415, "unsupported_media_type", send(message, type = "?"))
        assertProblem(422, "unknown_field", send("""{"to":"+15555550101","text":"Hello","slot":1}"""))
        listOf(
            "\"5555550101\"",
            "\"+0555550101\"",
            "\"+1 555 555 0101\"",
            "15555550101",
            "[]",
            "null",
        ).forEach {
            assertProblem(422, "invalid_recipient", send("""{"to":$it,"text":"Hello"}"""))
        }
        listOf("\"\"", "\" \"", "1", "null", "\"a\\u0000b\"").forEach {
            assertProblem(422, "invalid_text", send("""{"to":"+15555550101","text":$it}"""))
        }
        assertProblem(422, "invalid_sim", send("""{"to":"+15555550101","text":"Hello","sim":"1"}"""))
        assertProblem(422, "sim_not_available", send("""{"to":"+15555550101","text":"Hello","sim":3}"""))
        assertProblem(422, "emergency_number", send("""{"to":"911","text":"Hello"}"""))
        assertProblem(422, "destination_not_allowed", send("""{"to":"24273","text":"Hello"}"""))
        assertProblem(422, "text_too_long", send("""{"to":"+15555550101","text":"${"a".repeat(1_000)}"}"""))
        assertProblem(422, "idempotency_key_reused", send(message, key = "a"))
        assertProblem(404, "message_not_found", call("GET /v1/messages/{id}", id = "other"))
        assertEquals(sent, messaging.sent.size)

        val deleted = send(message, key = "b").json().text("id")
        runBlocking {
            val smsId = checkNotNull(messaging.repositories.outgoing.find(deleted)).smsId
            messaging.repositories.messages.delete(MessageId(MessageId.Type.SMS, smsId))
        }
        assertProblem(409, "message_deleted", send(message, key = "b"))
        assertProblem(404, "message_not_found", call("GET /v1/messages/{id}", id = deleted))

        messaging.loseRole()
        assertProblem(503, "phone_not_ready", send(message))
        messaging.holdRole()
        assertEquals(sent + 1, messaging.sent.size)
    }

    private fun checkHistory() {
        val reads = listOf("GET /v1/messages", "GET /v1/conversations", "GET /v1/conversations/{id}/messages")
        reads.forEach { assertProblem(403, "history_not_allowed", call(it, id = "1")) }
        settings.update { it.copy(history = true) }

        reads.forEach { operation ->
            assertEquals(200, call(operation, id = "1").status)
            // Each parameter of the document works with its example, and no other exists.
            contract.queryOf(operation).forEach { (name, example) ->
                val value = URLEncoder.encode(example, "UTF-8")
                assertEquals("$operation $name", 200, call(operation, id = "1", query = "?$name=$value").status)
                assertProblem(400, "invalid_parameter", call(operation, id = "1", query = "?$name="))
            }
            assertProblem(400, "invalid_parameter", call(operation, id = "1", query = "?other=1"))
            assertProblem(400, "invalid_parameter", call(operation, id = "1", query = "?limit=1&limit=2"))
            assertProblem(400, "invalid_parameter", call(operation, id = "1", query = "?limit=101"))
        }
        listOf("999", "other").forEach {
            assertProblem(404, "conversation_not_found", call("GET /v1/conversations/{id}/messages", id = it))
        }
        settings.update { it.copy(history = false) }
    }

    private fun checkLimits() {
        val message = """{"to":"+15555550109","text":"Hello"}"""
        repeat(5) { assertEquals(202, send(message).status) }

        val limited = send(message)

        assertProblem(429, "sending_limit_reached", limited)
        assertEquals("601", limited.headers["retry-after"])
    }

    private fun checkAccess(operation: String) {
        assertProblem(403, "host_not_allowed", call(operation, headers = mapOf("Host" to "example.com")))
        allowed = false
        assertProblem(403, "address_not_allowed", call(operation))
        allowed = true
        if (operation == "GET /v1/health") return
        repeat(10) {
            assertProblem(401, "unauthorized", call(operation, headers = mapOf("Authorization" to "Bearer wrong")))
        }
        assertProblem(429, "too_many_failed_attempts", call(operation))
        clock.now += Duration.ofHours(1)
    }

    @Test
    fun `a message that the user wrote on the phone is private`() {
        runBlocking { messaging.sender.send(MessageAddress("+15555550101"), "Hello", sim = null) }

        val id = messaging.sent.single().id
        assertProblem(404, "message_not_found", call("GET /v1/messages/{id}", id = id))
    }

    @Test
    fun `the history has the messages that the API did not send, only while the user allows it`() {
        val sent = send("""{"to":"+15555550101","text":"From the API"}""").json()
        val received = receive("+15555550102", "Your code is 1234", date = 2_000)
        val id = "GET /v1/messages/{id}"

        assertProblem(404, "message_not_found", call(id, id = "sms-$received"))
        settings.update { it.copy(history = true) }

        val (first, second) = messages(call("GET /v1/messages"))
        assertEquals(sent, first)
        assertEquals("sms-$received", second.text("id"))
        assertEquals("incoming" to "received", second.text("direction") to second.text("status"))
        assertEquals("+15555550102" to "null", second.text("from") to second.text("to"))
        assertEquals("null", second.text("parts"))
        assertEquals("1970-01-01T00:00:02.000Z", second.text("acceptedAt"))
        assertEquals(second, call(id, id = "sms-$received").json())
        assertEquals(sent, call(id, id = sent.text("id")).json())
        listOf("sms-999", "sms-", "sms-x").forEach { assertProblem(404, "message_not_found", call(id, id = it)) }
    }

    @Test
    fun `a client can read the history in pages and filter it`() {
        settings.update { it.copy(history = true) }
        val texts = List(5) { "message $it" }
        texts.forEachIndexed { i, text -> receive("+1555555010${i % 2}", text, date = i * 1_000L) }

        assertEquals(texts.reversed(), pages("GET /v1/messages").map { it.text("text") })
        val conversation = messages(call("GET /v1/messages", query = "?limit=1")).single().text("conversation")
        assertEquals(
            listOf("message 4", "message 2", "message 0"),
            pages("GET /v1/conversations/{id}/messages", id = conversation).map { it.text("text") },
        )
        listOf(
            "number=%2B15555550101" to listOf("message 3", "message 1"),
            // Without encoding the "+".
            "number=+15555550101" to listOf("message 3", "message 1"),
            "since=1970-01-01T00:00:03Z" to listOf("message 4", "message 3"),
            "before=1970-01-01T01:00:01%2B01:00" to listOf("message 0"),
            "direction=outgoing" to emptyList(),
            "status=sent" to emptyList(),
        ).forEach { (query, expected) ->
            val found = messages(call("GET /v1/messages", query = "?$query"))
            assertEquals(query, expected, found.map { it.text("text") })
        }
        val conversations = call("GET /v1/conversations", query = "?limit=1").json()
        assertEquals(1, conversations.getValue("conversations").jsonArray.size)
        val rest = call("GET /v1/conversations", query = "?cursor=${conversations.text("nextCursor")}").json()
        assertEquals(
            "+15555550101",
            rest
                .getValue("conversations")
                .jsonArray
                .single()
                .jsonObject
                .text("number"),
        )
        assertEquals("null", rest.text("nextCursor"))
    }

    private fun pages(
        operation: String,
        id: String = "id",
    ): List<JsonObject> {
        val all = mutableListOf<JsonObject>()
        var cursor: String? = ""
        while (cursor != null) {
            val query = "?limit=2" + if (cursor.isEmpty()) "" else "&cursor=$cursor"
            val answer = call(operation, id = id, query = query)
            all += messages(answer)
            cursor = answer.json().text("nextCursor").takeIf { it != "null" }
        }
        return all
    }

    private fun messages(answer: Answer) =
        answer
            .json()
            .getValue("messages")
            .jsonArray
            .map { it.jsonObject }

    private fun receive(
        from: String,
        text: String,
        date: Long,
    ): Long {
        val values =
            ContentValues().apply {
                put(Sms.ADDRESS, from)
                put(Sms.BODY, text)
                put(Sms.DATE, date)
                put(Sms.SUBSCRIPTION_ID, 5)
            }
        return ContentUris.parseId(checkNotNull(application.contentResolver.insert(Sms.CONTENT_URI, values)))
    }

    @Test
    fun `a body without its size is also limited`() {
        val chunk = "a".repeat(70_000)
        val body = "${chunk.length.toString(radix = 16)}\r\n$chunk\r\n0\r\n\r\n"

        val answer = send(body, headers = mapOf("Transfer-Encoding" to "chunked", "Content-Length" to null))

        assertProblem(413, "request_too_large", answer)
        assertTrue(messaging.sent.isEmpty())
    }

    @Test
    fun `without a key, each request is another message`() {
        val ids = List(2) { send("""{"to":"+15555550101","text":"Hello"}""").json().text("id") }

        assertNotEquals(ids.first(), ids.last())
        assertEquals(ids, messaging.sent.map { it.id })
    }

    private fun send(
        body: String,
        key: String? = null,
        type: String = "application/json",
        headers: Map<String, String?> = emptyMap(),
    ) = call("POST /v1/messages", headers + mapOf("Content-Type" to type, "Idempotency-Key" to key), body = body)

    /** Every answer is compared with the document. */
    private fun call(
        operation: String,
        headers: Map<String, String?> = emptyMap(),
        id: String = "id",
        body: String? = null,
        query: String = "",
    ): Answer {
        val (method, path) = operation.split(" ")
        val all = mapOf("Authorization" to "Bearer $valid") + headers
        val answer = client.send(method, path.replace("{id}", id) + query, all, body)
        contract.check(operation, answer)
        seen += "$operation ${answer.status}"
        return answer
    }

    private fun assertProblem(
        status: Int,
        code: String,
        answer: Answer,
    ) {
        assertEquals(status to code, answer.status to answer.json().text("code"))
        seenCodes += code
    }

    private fun Answer.json() = Json.parseToJsonElement(body).jsonObject

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    private fun sim(
        id: Int,
        slot: Int,
        name: String,
    ) = SubscriptionInfoBuilder
        .newBuilder()
        .setId(id)
        .setSimSlotIndex(slot)
        .setDisplayName(name)
        .buildSubscriptionInfo()

    private companion object {
        val OPERATIONS =
            listOf(
                "GET /v1/health",
                "POST /v1/messages",
                "GET /v1/messages",
                "GET /v1/messages/{id}",
                "GET /v1/conversations",
                "GET /v1/conversations/{id}/messages",
                "GET /v1/sims",
            )
    }
}
