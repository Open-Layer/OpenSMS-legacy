package app.opensms.feature.gateway

import app.opensms.core.data.ApiMessage
import app.opensms.core.data.MessageFilter
import app.opensms.core.data.Operations
import app.opensms.core.data.Position
import app.opensms.core.messaging.ApiMessages
import app.opensms.core.messaging.ChangeResult
import app.opensms.core.messaging.SendResult
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.routing.Route
import io.ktor.server.routing.route
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

/** To send messages and to know what happened to them. The contract is in docs/openapi.yaml. */
internal class MessagesApi
    @Inject
    constructor(
        private val messages: ApiMessages,
        private val operations: Operations,
    ) {
        fun install(route: Route) {
            route.route("/v1/messages") {
                answer(HttpMethod.Get to { listMessages(call) }, HttpMethod.Post to { send(call) })
                route("{id}") { answer(HttpMethod.Get to { call.respond(message(call.id).toJson()) }) }
                route("{id}/cancel") { answer(HttpMethod.Post to { cancelMessage(call) }) }
                route("{id}/retry") { answer(HttpMethod.Post to { retry(call) }) }
            }
            route.route("/v1/operations") {
                answer(HttpMethod.Get to { listOperations(call) })
                route("{id}") { answer(HttpMethod.Get to { call.respond(operation(call.id).toJson()) }) }
                route("{id}/messages") { answer(HttpMethod.Get to { listOperationMessages(call) }) }
                route("{id}/cancel") { answer(HttpMethod.Post to { cancelOperation(call) }) }
            }
        }

        private suspend fun send(call: ApplicationCall) {
            when (val result = messages.send(call.receiveRequest())) {
                is SendResult.Accepted -> {
                    call.response.header(HttpHeaders.Location, "/v1/operations/${result.operation.record.id}")
                    if (result.repeated) call.response.header("Idempotency-Replayed", "true")
                    call.respond(result.operation.toReceipt(), HttpStatusCode.Accepted)
                }

                is SendResult.Rejected -> {
                    throw result.problem()
                }
            }
        }

        private suspend fun listMessages(call: ApplicationCall) {
            val query = ApiQuery(call.request.queryParameters, ApiQuery.MESSAGES)
            val page = page(query, query.messages())
            call.respond(buildJsonObject { page.write(this, "messages", ApiMessage::toJson) })
        }

        private suspend fun listOperationMessages(call: ApplicationCall) {
            val query = ApiQuery(call.request.queryParameters, ApiQuery.OPERATION_MESSAGES)
            val id = operation(call.id).record.id
            val page = page(query, query.messages(id))
            call.respond(
                buildJsonObject {
                    put("operationId", id)
                    page.write(this, "messages", ApiMessage::toShortJson)
                },
            )
        }

        private suspend fun page(
            query: ApiQuery,
            conditions: MessageFilter,
        ): JsonPage<ApiMessage> {
            val filter = query.number?.let { messages.withNumber(conditions, it) } ?: conditions
            return JsonPage(
                query,
                operations.messages(filter, query.after, query.limit + 1),
                operations.count(filter),
            ) {
                Position(it.record.createdAt, it.record.id)
            }
        }

        private suspend fun listOperations(call: ApplicationCall) {
            val query = ApiQuery(call.request.queryParameters, ApiQuery.OPERATIONS)
            val filter = query.operations()
            val page =
                JsonPage(query, operations.list(filter, query.after, query.limit + 1), operations.count(filter)) {
                    Position(it.record.createdAt, it.record.id)
                }
            call.respond(buildJsonObject { page.write(this, "operations") { it.toJson() } })
        }

        private suspend fun cancelMessage(call: ApplicationCall) {
            messages.cancel(call.id).check(MESSAGE_NOT_FOUND, NOT_CANCELABLE)
            call.respond(message(call.id).toJson())
        }

        private suspend fun cancelOperation(call: ApplicationCall) {
            messages.cancelOperation(call.id).check(OPERATION_NOT_FOUND, NOT_CANCELABLE)
            call.respond(operation(call.id).toJson())
        }

        private suspend fun retry(call: ApplicationCall) {
            messages.retry(call.id).check(MESSAGE_NOT_FOUND, NOT_RETRYABLE)
            call.respond(message(call.id).toJson(), HttpStatusCode.Accepted)
        }

        private suspend fun message(id: String): ApiMessage = operations.message(id) ?: throw problem(MESSAGE_NOT_FOUND)

        private suspend fun operation(id: String) = operations.find(id) ?: throw problem(OPERATION_NOT_FOUND)

        private fun ChangeResult.check(
            notFound: String,
            notPossible: String,
        ) {
            when (this) {
                ChangeResult.DONE -> Unit
                ChangeResult.NOT_FOUND -> throw problem(notFound)
                ChangeResult.NOT_POSSIBLE -> throw problem(notPossible)
            }
        }

        private fun problem(code: String): Problem =
            when (code) {
                MESSAGE_NOT_FOUND -> {
                    Problem(HttpStatusCode.NotFound, code, "There is no message of the API with this identifier")
                }

                OPERATION_NOT_FOUND -> {
                    Problem(HttpStatusCode.NotFound, code, "There is no operation with this identifier")
                }

                NOT_CANCELABLE -> {
                    Problem(HttpStatusCode.Conflict, code, "There is nothing to cancel: it was already sent")
                }

                else -> {
                    Problem(
                        HttpStatusCode.Conflict,
                        code,
                        "Only a message that failed or was not delivered can be retried",
                    )
                }
            }

        private companion object {
            const val MESSAGE_NOT_FOUND = "message_not_found"
            const val OPERATION_NOT_FOUND = "operation_not_found"
            const val NOT_CANCELABLE = "not_cancelable"
            const val NOT_RETRYABLE = "not_retryable"
        }
    }

/** The identifier in the address. */
internal val ApplicationCall.id: String get() = parameters["id"].orEmpty()
