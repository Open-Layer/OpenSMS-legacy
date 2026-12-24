package app.opensms.feature.gateway

import app.opensms.core.data.Position
import app.opensms.core.messaging.ApiHistory
import app.opensms.core.messaging.ConversationMessage
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.routing.Route
import io.ktor.server.routing.route
import kotlinx.serialization.json.buildJsonObject
import javax.inject.Inject

/** To read all the SMS of the phone, only while the user allows it. The contract is in docs/openapi.yaml. */
internal class HistoryApi
    @Inject
    constructor(
        private val history: ApiHistory,
        private val settings: GatewaySettings,
    ) {
        fun install(route: Route) {
            route.route("/v1/conversations") {
                answer(HttpMethod.Get to { conversations(call) })
                route("{id}/messages") { answer(HttpMethod.Get to { messages(call) }) }
            }
        }

        private suspend fun conversations(call: ApplicationCall) {
            checkAllowed()
            val query = ApiQuery(call.request.queryParameters, ApiQuery.PAGE)
            val found = history.conversations(query.afterSms, query.limit + 1)
            val page = JsonPage(query, found, history.countConversations()) { Position(it.date, it.id.toString()) }
            call.respond(buildJsonObject { page.write(this, "conversations") { it.toJson() } })
        }

        private suspend fun messages(call: ApplicationCall) {
            checkAllowed()
            val query = ApiQuery(call.request.queryParameters, ApiQuery.HISTORY)
            val id =
                call.id.toLongOrNull()?.takeIf { history.hasConversation(it) }
                    ?: throw Problem(
                        HttpStatusCode.NotFound,
                        "conversation_not_found",
                        "There is no conversation with this identifier, or it is a group",
                    )
            val filter = query.history(id)
            val found = history.messages(filter, query.afterSms, query.limit + 1)
            val page = JsonPage(query, found, history.count(filter), ConversationMessage::position)
            call.respond(buildJsonObject { page.write(this, "messages") { it.toJson() } })
        }

        private suspend fun checkAllowed() {
            if (!settings.read().history) {
                throw Problem(
                    HttpStatusCode.Forbidden,
                    "history_not_allowed",
                    "The user has to allow reading the history on the phone",
                )
            }
        }
    }
