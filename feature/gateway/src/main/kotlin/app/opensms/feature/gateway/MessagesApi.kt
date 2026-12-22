package app.opensms.feature.gateway

import app.opensms.core.messaging.ApiMessages
import app.opensms.core.messaging.ApiRequest
import app.opensms.core.messaging.ApiResult
import app.opensms.core.model.MessageAddress
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.routing.Route
import io.ktor.server.routing.route
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import javax.inject.Inject

/** To send messages and to know what happened to them. The contract is in docs/openapi.yaml. */
internal class MessagesApi
    @Inject
    constructor(
        private val messages: ApiMessages,
        private val history: HistoryApi,
    ) {
        fun install(route: Route) {
            route.route("/v1/messages") {
                answer(HttpMethod.Get to { history.messages(call) }, HttpMethod.Post to { send(call) })
            }
            route.route("/v1/messages/{id}") { answer(HttpMethod.Get to { read(call) }) }
            route.route("/v1/conversations") { answer(HttpMethod.Get to { history.conversations(call) }) }
            route.route("/v1/conversations/{id}/messages") {
                answer(HttpMethod.Get to { history.conversation(call) })
            }
            route.route("/v1/sims") { answer(HttpMethod.Get to { call.respond(sims()) }) }
        }

        private suspend fun send(call: ApplicationCall) {
            when (val result = messages.send(call.receiveRequest())) {
                is ApiResult.Accepted -> {
                    call.response.header(HttpHeaders.Location, "/v1/messages/${result.message.id}")
                    call.respond(result.message.toJson(), HttpStatusCode.Accepted)
                }

                is ApiResult.Repeated -> {
                    call.respond(result.message.toJson())
                }

                is ApiResult.Rejected -> {
                    throw result.problem()
                }
            }
        }

        private suspend fun read(call: ApplicationCall) {
            val message = call.parameters["id"]?.let { messages.find(it) ?: history.find(it) }
            call.respond(
                message?.toJson()
                    ?: throw Problem(
                        HttpStatusCode.NotFound,
                        "message_not_found",
                        "There is no message with this identifier, or it was not sent through the API",
                    ),
            )
        }

        private fun sims(): JsonObject {
            val default = messages.defaultSim()
            return buildJsonObject {
                putJsonArray("sims") {
                    messages.sims().forEach { sim ->
                        addJsonObject {
                            put("slot", sim.slot + 1)
                            put("name", sim.name)
                            put("default", sim == default)
                        }
                    }
                }
            }
        }
    }

private fun ApiResult.Rejected.problem(): Problem =
    when (this) {
        ApiResult.KeyReused -> {
            invalid("idempotency_key_reused", "This Idempotency-Key was used with another content")
        }

        ApiResult.Deleted -> {
            Problem(
                HttpStatusCode.Conflict,
                "message_deleted",
                "The message of this Idempotency-Key was deleted from the phone",
            )
        }

        ApiResult.SimUnavailable -> {
            invalid("sim_not_available", "There is no SIM ready in this slot")
        }

        ApiResult.EmergencyNumber -> {
            invalid("emergency_number", "The API never sends to emergency numbers")
        }

        ApiResult.SpecialNumber -> {
            invalid("destination_not_allowed", "The user has to allow short codes and premium numbers on the phone")
        }

        ApiResult.TooManyParts -> {
            invalid("text_too_long", "The text uses more SMS than the limits of the phone")
        }

        is ApiResult.LimitReached -> {
            Problem(
                HttpStatusCode.TooManyRequests,
                "sending_limit_reached",
                "The phone reached the limit of messages for this SIM or this recipient",
                mapOf(HttpHeaders.RetryAfter to (retryAfter.seconds + 1).toString()),
            )
        }

        ApiResult.Unavailable -> {
            Problem(
                HttpStatusCode.ServiceUnavailable,
                "phone_not_ready",
                "The phone could not store the message. Repeat the request with the same Idempotency-Key",
            )
        }
    }

private suspend fun ApplicationCall.receiveRequest(): ApiRequest {
    val key = request.headers[IDEMPOTENCY_KEY]
    if (key != null && !KEY.matches(key)) {
        throw Problem(
            HttpStatusCode.BadRequest,
            "invalid_idempotency_key",
            "Use from 1 to 255 visible ASCII characters",
        )
    }
    val body = receiveObject()
    if (!FIELDS.containsAll(body.keys)) throw invalid("unknown_field", "The valid fields are ${FIELDS.joinToString()}")
    return ApiRequest(
        recipient = body.recipient(),
        text = body.text(),
        simSlot = body.slot(),
        client = request.local.remoteAddress,
        key = key,
    )
}

private fun JsonObject.recipient(): MessageAddress =
    string("to")?.takeIf { E164.matches(it) || SHORT_CODE.matches(it) }?.let(::MessageAddress)
        ?: throw invalid("invalid_recipient", "\"to\" must be a number in the E.164 format, such as +15555550100")

private fun JsonObject.text(): String =
    string("text")?.takeIf { it.isNotBlank() && NULL_CHARACTER !in it }
        ?: throw invalid("invalid_text", "\"text\" must be a string that is not blank")

/** The clients count the SIMs as the phone shows them, from 1. */
private fun JsonObject.slot(): Int? {
    val sim = get("sim") ?: JsonNull
    if (sim == JsonNull) return null
    return (sim as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.minus(1)
        ?: throw invalid("invalid_sim", "\"sim\" must be the number of a slot")
}

private fun JsonObject.string(name: String): String? = (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun invalid(
    code: String,
    title: String,
) = Problem(HttpStatusCode.UnprocessableEntity, code, title)

private const val IDEMPOTENCY_KEY = "Idempotency-Key"
private const val NULL_CHARACTER = '\u0000'
private val FIELDS = setOf("to", "text", "sim")
private val KEY = Regex("[!-~]{1,255}")

/** A country never starts with 0, and the shortest complete numbers have 7 digits. */
private val E164 = Regex("""\+[1-9][0-9]{6,14}""")

/** The numbers without the code of the country are longer. */
private val SHORT_CODE = Regex("[0-9]{3,6}")
