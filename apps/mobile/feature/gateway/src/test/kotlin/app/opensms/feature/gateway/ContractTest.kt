package app.opensms.feature.gateway

import android.Manifest
import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.provider.Telephony.Sms
import android.telephony.SubscriptionManager
import androidx.test.core.app.ApplicationProvider
import app.opensms.core.data.FakeMessageStore
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.WebhookEvent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
    private val gateway = TestGateway(application, clock)
    private val messaging = gateway.messaging
    private val valid = gateway.createKey()
    private val port = freePort()
    private val client = TestClient(port)
    private val contract = Contract()
    private val seen = mutableSetOf<String>()
    private val seenCodes = mutableSetOf<String?>()
    private var allowed = true
    private val server =
        GatewayServer(setOf(LOCALHOST), port) {
            gateway.api.install(this, GatewayPlace(setOf("127.0.0.1:$port"), clock.instant()) { allowed })
        }

    private fun allowHistory(allowed: Boolean) = runBlocking { gateway.settings.update { it.copy(history = allowed) } }

    @Before
    fun start() {
        FakeMessageStore.register()
        shadowOf(application).grantPermissions(Manifest.permission.READ_PHONE_STATE)
        shadowOf(application.getSystemService(SubscriptionManager::class.java))
            .setActiveSubscriptionInfos(
                sim(id = 5, slot = 0, name = "Work", operator = "Carrier"),
                sim(id = 8, slot = 1, name = "Home"),
            )
        runBlocking { server.start() }
    }

    @After
    fun stop() = runBlocking { server.stop() }

    @Test
    fun `the server does what the document says`() {
        checkMessages()
        checkChanges()
        checkErrors()
        checkLists()
        contract.operations.forEach { checkAccess(it) }

        assertEquals("Answers of the document that the server never gave", emptySet<String>(), contract.answers - seen)
        // They are not of one operation. Other tests check them, except the unexpected errors.
        val general = setOf("not_found", "method_not_allowed", "internal_error")
        assertEquals("Codes that the server never gave", general, contract.problemCodes - seenCodes)
    }

    private fun checkMessages() {
        assertEquals(200, call("GET /v1/health").status)
        assertEquals(
            """{"sims":[""" +
                """{"slot":0,"name":"Work","operator":"Carrier","status":"AVAILABLE","enabled":true},""" +
                """{"slot":1,"name":"Home","operator":null,"status":"AVAILABLE","enabled":true}]}""",
            call("GET /v1/sims").body,
        )

        val body = """{"to":"+1 (555) 555-0101","message":"Hello ñ €","slot":1,"reference":"order-1"}"""
        val accepted = send(body, key = "a")
        val receipt = accepted.json()
        val operation = receipt.text("operationId")
        assertEquals(202 to "QUEUED", accepted.status to receipt.text("status"))
        assertEquals(listOf("1", "1", "0"), listOf("total", "accepted", "rejected").map { receipt.text(it) })
        assertEquals("/v1/operations/$operation", accepted.headers["location"])
        assertEquals(null, accepted.headers["idempotency-replayed"])
        assertEquals("2026-01-01T00:00:00.000Z", receipt.text("createdAt"))
        sendDue()

        assertEquals("Hello ñ €" to 1, messaging.sent.single().run { text to simSlot })
        val summary = call("GET /v1/operations/{id}", id = operation).json()
        assertEquals("PROCESSING" to "order-1", summary.text("status") to summary.text("reference"))
        assertEquals("1" to "1", summary.getValue("stats").jsonObject.run { text("total") to text("submitted") })
        val short = list("GET /v1/operations/{id}/messages", "messages", id = operation).single()
        val message = call("GET /v1/messages/{id}", id = short.text("messageId")).json()
        short.keys.forEach { assertEquals(it, short[it], message[it]) }
        assertEquals("+15555550101" to "Hello ñ €", message.text("to") to message.text("message"))
        assertEquals(
            listOf(operation, "SUBMITTED", "1", "1", "1", "null"),
            listOf("operationId", "status", "slot", "segments", "attempts", "errorCode").map { message.text(it) },
        )

        val repeated = send(body, key = "a")
        assertEquals(202 to operation, repeated.status to repeated.json().text("operationId"))
        assertEquals("true", repeated.headers["idempotency-replayed"])
        sendDue()
        assertEquals(1, messaging.sent.size)
        assertEquals("1", call("GET /v1/status").json().text("pending"))
    }

    private fun checkChanges() {
        // With one SIM, only one message of the list is sent now.
        useSecondSim(false)
        val receipt = send("""{"to":["+15555550101","+15555550102","+123"],"message":"Hello","slot":null}""").json()
        assertEquals(listOf("3", "2", "1"), listOf("total", "accepted", "rejected").map { receipt.text(it) })
        val operation = receipt.text("operationId")
        messaging.rejectWith(FailureReason.INVALID_MESSAGE)
        sendDue()
        messaging.rejectWith(null)
        val (first, second, third) =
            list("GET /v1/operations/{id}/messages", "messages", id = operation).map { it.text("messageId") }

        val failed = call("GET /v1/messages/{id}", id = first).json()
        assertEquals("FAILED" to "invalid_message", failed.text("status") to failed.text("errorCode"))
        assertEquals("invalid_number", call("GET /v1/messages/{id}", id = third).json().text("errorCode"))
        assertProblem(409, "not_retryable", call("POST /v1/messages/{id}/retry", id = second))
        assertEquals("CANCELED", call("POST /v1/messages/{id}/cancel", id = second).json().text("status"))
        assertProblem(409, "not_cancelable", call("POST /v1/messages/{id}/cancel", id = first))
        assertProblem(409, "not_cancelable", call("POST /v1/messages/{id}/cancel", id = third))
        val retried = call("POST /v1/messages/{id}/retry", id = first)
        assertEquals(202 to "QUEUED", retried.status to retried.json().text("status"))
        val canceled = call("POST /v1/operations/{id}/cancel", id = operation).json()
        assertEquals("CANCELED", canceled.text("status"))

        val sent = send("""{"to":"+15555550101","message":"Hello"}""").json().text("operationId")
        sendDue()
        assertProblem(409, "not_cancelable", call("POST /v1/operations/{id}/cancel", id = sent))
        MESSAGES.forEach { assertProblem(404, "message_not_found", call(it, id = "other")) }
        OPERATIONS.forEach { assertProblem(404, "operation_not_found", call(it, id = "other")) }
        useSecondSim(true)
    }

    private fun useSecondSim(use: Boolean) = runBlocking { messaging.pool.enable(slot = 1, enabled = use) }

    private fun checkErrors() {
        val message = """{"to":"+15555550101","message":"Hello"}"""
        assertProblem(400, "invalid_json", send("{"))
        assertProblem(400, "invalid_json", send("[]"))
        assertProblem(400, "invalid_idempotency_key", send(message, key = "a b"))
        assertProblem(
            413,
            "request_too_large",
            send("""{"to":"+15555550101","message":"${"a".repeat(MAX_BYTES.toInt())}"}"""),
        )
        assertProblem(415, "unsupported_media_type", send(message, type = "text/plain"))
        assertProblem(415, "unsupported_media_type", send(message, type = "?"))
        assertProblem(422, "unknown_field", send("""{"to":"+15555550101","text":"Hello"}"""))
        listOf("\"5550101\"", "\"+0555550101\"", "\"\"", "15555550101", "[]", "[1]", "[[]]", "null", "{}").forEach {
            assertProblem(422, "invalid_recipient", send("""{"to":$it,"message":"Hello"}"""))
        }
        listOf("\"\"", "\" \"", "1", "null", "\"a\\u0000b\"").forEach {
            assertProblem(422, "invalid_message", send("""{"to":"+15555550101","message":$it}"""))
        }
        assertProblem(422, "invalid_slot", send("""{"to":"+15555550101","message":"Hello","slot":"1"}"""))
        assertProblem(422, "invalid_reference", send("""{"to":"+15555550101","message":"Hello","reference":""}"""))
        listOf("\"\"", "1", "\"example.com\"", "\"https://example.com/../a\"").forEach {
            val body = """{"to":"+15555550101","message":"Hello","callbackUrl":$it}"""
            assertProblem(422, "invalid_callback", send(body))
        }
        val callback = """{"to":"+15555550101","message":"Hello","callbackUrl":"https://example.com/sms?order=1"}"""
        assertProblem(422, "callback_not_allowed", send(callback))
        val draft = WebhookDraft("https://example.com/sms", WebhookEvent.entries.toSet(), always = false)
        runBlocking { gateway.webhooks.create(draft) }
        assertEquals(202, send(callback).status)
        checkDates()
        // The one that the app shows.
        assertEquals(202, send(SEND_EXAMPLE).status)
        assertProblem(422, "sim_not_available", send("""{"to":"+15555550101","message":"Hello","slot":2}"""))
        useSecondSim(false)
        assertProblem(422, "sim_disabled", send("""{"to":"+15555550101","message":"Hello","slot":1}"""))
        useSecondSim(true)
        assertProblem(422, "emergency_number", send("""{"to":"911","message":"Hello"}"""))
        assertProblem(422, "destination_not_allowed", send("""{"to":"24273","message":"Hello"}"""))
        assertProblem(422, "no_valid_recipient", send("""{"to":["911","24273"],"message":"Hello"}"""))
        val tooLong = "a".repeat(255 * 153 + 1)
        assertProblem(422, "message_too_long", send("""{"to":"+15555550101","message":"$tooLong"}"""))
        assertProblem(422, "idempotency_key_reused", send(message, key = "a"))

        messaging.loseRole()
        assertProblem(503, "phone_not_ready", send(message))
        messaging.holdRole()
    }

    private fun checkDates() {
        fun body(date: String) = """{"to":"+15555550101","message":"Later","scheduledAt":$date}"""
        // The third one does not say its time zone, and the last two are not of this year.
        listOf("1", "\"tomorrow\"", "\"2026-01-02T00:00:00\"", "\"2025-12-31T23:00:00Z\"", "\"2027-06-01T00:00:00Z\"")
            .forEach { assertProblem(422, "invalid_date", send(body(it))) }
        val receipt = send(body("\"2026-01-02T00:00:00-06:00\"")).json()
        assertEquals("SCHEDULED", receipt.text("status"))
        val operation = call("GET /v1/operations/{id}", id = receipt.text("operationId")).json()
        assertEquals("2026-01-02T06:00:00.000Z", operation.text("scheduledAt"))
        assertEquals("1", operation.getValue("stats").jsonObject.text("scheduled"))
        assertEquals(200, call("POST /v1/operations/{id}/cancel", id = receipt.text("operationId")).status)
    }

    private fun checkLists() {
        val operation =
            call("GET /v1/operations").json().run {
                getValue("operations")
                    .jsonArray
                    .first()
                    .jsonObject
                    .text("operationId")
            }
        listOf("GET /v1/messages", "GET /v1/operations").forEach { checkQuery(it, "id") }
        checkQuery("GET /v1/operations/{id}/messages", operation)

        val reads = listOf("GET /v1/conversations", "GET /v1/conversations/{id}/messages")
        reads.forEach { assertProblem(403, "history_not_allowed", call(it, id = "1")) }
        allowHistory(true)
        reads.forEach { checkQuery(it, "1") }
        listOf("999", "other").forEach {
            assertProblem(404, "conversation_not_found", call("GET /v1/conversations/{id}/messages", id = it))
        }
        allowHistory(false)
    }

    /** Each parameter of the document works with its example, and no other exists. */
    private fun checkQuery(
        operation: String,
        id: String,
    ) {
        assertEquals(200, call(operation, id = id).status)
        contract.queryOf(operation).forEach { (name, example) ->
            val value = URLEncoder.encode(example, "UTF-8")
            assertEquals("$operation $name", 200, call(operation, id = id, query = "?$name=$value").status)
            assertProblem(400, "invalid_parameter", call(operation, id = id, query = "?$name="))
        }
        listOf("?other=1", "?limit=1&limit=2", "?limit=101").forEach {
            assertProblem(400, "invalid_parameter", call(operation, id = id, query = it))
        }
    }

    private fun checkAccess(operation: String) {
        assertProblem(403, "host_not_allowed", call(operation, headers = mapOf("Host" to "example.com")))
        allowed = false
        assertProblem(403, "address_not_allowed", call(operation))
        allowed = true
        if (operation == "GET /v1/health") {
            repeat(RequestLimit.MAX_REQUESTS) { call(operation) }
            assertProblem(429, "too_many_requests", call(operation))
            clock.now += Duration.ofHours(1)
            return
        }
        repeat(10) {
            assertProblem(401, "unauthorized", call(operation, headers = mapOf("Authorization" to "Bearer wrong")))
        }
        assertProblem(429, "too_many_failed_attempts", call(operation))
        clock.now += Duration.ofHours(1)
    }

    @Test
    fun `the messages that the user wrote on the phone are private`() {
        runBlocking { messaging.sender.send(MessageAddress("+15555550101"), "Hello", sim = null) }

        val id = messaging.sent.single().id
        assertProblem(404, "message_not_found", call("GET /v1/messages/{id}", id = id))
        assertEquals(emptyList<JsonObject>(), list("GET /v1/messages", "messages"))
    }

    @Test
    fun `a client can read its messages in pages and filter them`() {
        val people = List(5) { "+1555555010$it" }
        val list = people.joinToString { "\"$it\"" }
        val first = send("""{"to":[$list],"message":"Hello","slot":0,"reference":"many"}""").json().text("operationId")
        clock.now += Duration.ofSeconds(1)
        val second = send("""{"to":"+15555550101","message":"Bye","slot":1}""").json().text("operationId")
        sendDue()

        assertEquals(people, pages("GET /v1/operations/{id}/messages", "messages", first).map { it.text("to") })
        assertEquals(listOf(people[1]) + people, pages("GET /v1/messages", "messages").map { it.text("to") })
        assertEquals(listOf(second, first), pages("GET /v1/operations", "operations").map { it.text("operationId") })
        val pagination = call("GET /v1/messages", query = "?limit=2").json().getValue("pagination").jsonObject
        assertEquals("6" to "2", pagination.text("total") to pagination.text("limit"))
        listOf(
            "to=%2B15555550101" to 2,
            // Without encoding the "+", and as people write it.
            "to=+15555550101" to 2,
            "to=%28555%29+555-0101" to 0,
            "reference=many" to 5,
            "operationId=$second" to 1,
            "slot=1" to 1,
            "status=SUBMITTED" to 2,
            "status=QUEUED&reference=many" to 4,
            "sentSince=2026-01-01T00:00:00Z" to 0,
        ).forEach { (query, expected) ->
            assertEquals(query, expected, list("GET /v1/messages", "messages", query = "?$query").size)
        }
        listOf("reference=many" to 1, "since=2026-01-01T00:00:01Z" to 1, "before=2026-01-01T00:00:00Z" to 0).forEach {
            assertEquals(it.first, it.second, list("GET /v1/operations", "operations", query = "?${it.first}").size)
        }
    }

    @Test
    fun `the history has the messages that the API did not send`() {
        allowHistory(true)
        val texts = List(5) { "message $it" }
        texts.forEachIndexed { i, text -> receive("+1555555010${i % 2}", text, date = i * 1_000L) }
        val sent = send("""{"to":"+15555550100","message":"From the API"}""").json().text("operationId")
        sendDue()

        val conversations = pages("GET /v1/conversations", "conversations")
        assertEquals(listOf("+15555550100", "+15555550101"), conversations.map { it.text("number") })
        val id = conversations.first().text("conversationId")
        val messages = pages("GET /v1/conversations/{id}/messages", "messages", id)
        assertEquals(listOf("From the API", "message 4", "message 2", "message 0"), messages.map { it.text("message") })
        val (own, received) = messages
        val identifier = list("GET /v1/operations/{id}/messages", "messages", id = sent).single().text("messageId")
        assertEquals(identifier to "SUBMITTED", own.text("messageId") to own.text("status"))
        assertEquals("incoming" to "RECEIVED", received.text("direction") to received.text("status"))
        assertEquals("+15555550100" to "null", received.text("from") to received.text("to"))
        assertEquals("1970-01-01T00:00:04.000Z", received.text("date"))
        listOf(
            "since=1970-01-01T00:00:03Z" to listOf("From the API", "message 4"),
            "before=1970-01-01T01:00:01%2B01:00" to listOf("message 0"),
            "direction=outgoing" to listOf("From the API"),
            "status=SUBMITTED" to listOf("From the API"),
            "status=SENT" to emptyList(),
        ).forEach { (query, expected) ->
            val found = list("GET /v1/conversations/{id}/messages", "messages", id = id, query = "?$query")
            assertEquals(query, expected, found.map { it.text("message") })
        }
    }

    private fun pages(
        operation: String,
        name: String,
        id: String = "id",
    ): List<JsonObject> {
        val all = mutableListOf<JsonObject>()
        var cursor: String? = ""
        while (cursor != null) {
            val query = "?limit=2" + if (cursor.isEmpty()) "" else "&cursor=$cursor"
            val answer = call(operation, id = id, query = query).json()
            all += answer.getValue(name).jsonArray.map { it.jsonObject }
            cursor =
                answer
                    .getValue("pagination")
                    .jsonObject
                    .text("nextCursor")
                    .takeIf { it != "null" }
        }
        return all
    }

    private fun list(
        operation: String,
        name: String,
        id: String = "id",
        query: String = "",
    ) = call(operation, id = id, query = query)
        .json()
        .getValue(name)
        .jsonArray
        .map { it.jsonObject }

    private fun sendDue() = runBlocking { messaging.sendDue() }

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
        val chunk = "a".repeat(MAX_BYTES.toInt() + 1)
        val body = "${chunk.length.toString(radix = 16)}\r\n$chunk\r\n0\r\n\r\n"

        val answer = send(body, headers = mapOf("Transfer-Encoding" to "chunked", "Content-Length" to null))

        assertProblem(413, "request_too_large", answer)
    }

    @Test
    fun `without a key, each request is another operation`() {
        val ids = List(2) { send("""{"to":"+15555550101","message":"Hello"}""").json().text("operationId") }
        sendDue()

        assertNotEquals(ids.first(), ids.last())
        assertEquals(2, messaging.sent.size)
    }

    @Test
    fun `a request can have thousands of people`() {
        val list = List(5_000) { "\"+1555${2_000_000 + it}\"" }.joinToString()

        val receipt = send("""{"to":[$list],"message":"Hello"}""").json()

        assertEquals("5000", receipt.text("total"))
        val id = receipt.text("operationId")
        assertEquals("CANCELED", call("POST /v1/operations/{id}/cancel", id = id).json().text("status"))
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
        operator: String? = null,
    ) = SubscriptionInfoBuilder
        .newBuilder()
        .setId(id)
        .setSimSlotIndex(slot)
        .setDisplayName(name)
        .setCarrierName(operator)
        .buildSubscriptionInfo()

    private companion object {
        val MESSAGES =
            listOf("GET /v1/messages/{id}", "POST /v1/messages/{id}/cancel", "POST /v1/messages/{id}/retry")
        val OPERATIONS =
            listOf(
                "GET /v1/operations/{id}",
                "GET /v1/operations/{id}/messages",
                "POST /v1/operations/{id}/cancel",
            )
    }
}
