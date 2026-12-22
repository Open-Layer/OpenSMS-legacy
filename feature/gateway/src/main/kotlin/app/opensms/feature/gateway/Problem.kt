package app.opensms.feature.gateway

import android.util.Log
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.method
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * An error for the client, in the format of RFC 9457.
 *
 * @property code it never changes, so that the clients can depend on it. It is not the name of a class, because the
 *   release build changes those names.
 * @property title an explanation for people, without data of the request.
 */
internal class Problem(
    val status: HttpStatusCode,
    val code: String,
    val title: String,
    val headers: Map<String, String> = emptyMap(),
) : Exception(code)

/** Runs [block] and answers with its error, if any. */
@Suppress("TooGenericExceptionCaught") // The client always gets an answer, and never the details of the app.
internal suspend fun ApplicationCall.answeringErrors(block: suspend () -> Unit) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Problem) {
        respond(e)
    } catch (e: Exception) {
        // The message of the exception could contain data of the request.
        Log.e("OpenSMS", "Unexpected error in the API: ${e.javaClass.simpleName}")
        respond(Problem(HttpStatusCode.InternalServerError, "internal_error", "Unexpected error"))
    }
}

private suspend fun ApplicationCall.respond(problem: Problem) {
    problem.headers.forEach { (name, value) -> response.header(name, value) }
    val body =
        buildJsonObject {
            put("type", "urn:opensms:problem:${problem.code}")
            put("title", problem.title)
            put("status", problem.status.value)
            put("code", problem.code)
        }
    respondText(body.toString(), ContentType.Application.ProblemJson, problem.status)
}

internal suspend fun ApplicationCall.respond(
    body: JsonObject,
    status: HttpStatusCode = HttpStatusCode.OK,
) = respondText(body.toString(), ContentType.Application.Json, status)

/** The other methods get an error that says which ones are valid. */
internal fun Route.answer(vararg answers: Pair<HttpMethod, suspend RoutingContext.() -> Unit>) {
    val methods = answers.joinToString { (method) -> method.value }
    answers.forEach { (method, block) -> method(method) { handle { block() } } }
    handle {
        throw Problem(
            HttpStatusCode.MethodNotAllowed,
            "method_not_allowed",
            "This address only accepts $methods",
            mapOf(HttpHeaders.Allow to methods),
        )
    }
}
