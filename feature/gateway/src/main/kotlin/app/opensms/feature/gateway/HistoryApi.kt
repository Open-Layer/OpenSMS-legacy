package app.opensms.feature.gateway

import app.opensms.core.data.HistoryFilter
import app.opensms.core.data.HistoryPosition
import app.opensms.core.messaging.ApiHistory
import app.opensms.core.messaging.ApiMessage
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import javax.inject.Inject

/** To read all the SMS of the phone, only while the user allows it. The contract is in docs/openapi.yaml. */
internal class HistoryApi
    @Inject
    constructor(
        private val history: ApiHistory,
        private val settings: GatewaySettings,
    ) {
        private val allowed: Boolean get() = settings.options.value.history

        /** @return any message, or `null` if it does not exist or the user does not allow to read it. */
        suspend fun find(id: String): ApiMessage? = if (allowed) history.find(id) else null

        suspend fun messages(call: ApplicationCall) {
            checkAllowed()
            val query = HistoryQuery(call.request.queryParameters, HistoryQuery.FILTERS + HistoryQuery.NUMBER)
            call.respond(messages(query, query.filter()))
        }

        suspend fun conversation(call: ApplicationCall) {
            checkAllowed()
            val query = HistoryQuery(call.request.queryParameters, HistoryQuery.FILTERS)
            val id =
                call.parameters["id"]?.toLongOrNull()?.takeIf { history.hasConversation(it) }
                    ?: throw Problem(
                        HttpStatusCode.NotFound,
                        "conversation_not_found",
                        "There is no conversation with this identifier, or it is a group",
                    )
            call.respond(messages(query, query.filter().copy(conversationId = id)))
        }

        suspend fun conversations(call: ApplicationCall) {
            checkAllowed()
            val query = HistoryQuery(call.request.queryParameters, HistoryQuery.PAGE)
            // One more, to know whether there is another page.
            val found = history.conversations(query.after, query.limit + 1)
            val page = found.take(query.limit)
            call.respond(
                buildJsonObject {
                    putJsonArray("conversations") { page.forEach { add(it.toJson()) } }
                    putNext(page.last(found.size) { HistoryPosition(it.date, it.id) })
                },
            )
        }

        private suspend fun messages(
            query: HistoryQuery,
            filter: HistoryFilter,
        ): JsonObject {
            val found = history.messages(filter, query.after, query.limit + 1)
            val page = found.take(query.limit)
            return buildJsonObject {
                putJsonArray("messages") { page.forEach { add(it.toJson()) } }
                putNext(page.last(found.size) { it.position })
            }
        }

        /** @return where the next page starts, or `null` if this is the last one. */
        private fun <T> List<T>.last(
            found: Int,
            position: (T) -> HistoryPosition,
        ): HistoryPosition? = lastOrNull()?.takeIf { found > size }?.let(position)

        private fun JsonObjectBuilder.putNext(position: HistoryPosition?) =
            put("nextCursor", position?.let(HistoryQuery::cursor))

        private fun checkAllowed() {
            if (!allowed) {
                throw Problem(
                    HttpStatusCode.Forbidden,
                    "history_not_allowed",
                    "The user has to allow reading the history on the phone",
                )
            }
        }
    }
