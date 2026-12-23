package app.opensms.feature.gateway

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.response.header
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.util.AttributeKey
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

/** The REST API. The contract is in docs/openapi.yaml. */
internal class GatewayApi
    @Inject
    constructor(
        private val access: GatewayAccess,
        private val phone: PhoneApi,
        private val messages: MessagesApi,
        private val history: HistoryApi,
    ) {
        fun install(
            application: Application,
            place: GatewayPlace,
        ) {
            application.intercept(ApplicationCallPipeline.Plugins) {
                call.response.header(HttpHeaders.CacheControl, "no-store")
                call.response.header("X-Content-Type-Options", "nosniff")
                call.answeringErrors {
                    access.check(call, place)?.let { call.attributes[API_KEY] = it.id }
                    proceed()
                }
            }
            application.routing {
                phone.install(this, place.startedAt)
                messages.install(this)
                history.install(this)
                route("{...}") {
                    handle { throw Problem(HttpStatusCode.NotFound, "not_found", "There is nothing at this address") }
                }
            }
        }
    }

/** The key of the client. */
internal val ApplicationCall.apiKeyId: String? get() = attributes.getOrNull(API_KEY)

private val API_KEY = AttributeKey<String>("apiKey")
