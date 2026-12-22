package app.opensms.feature.gateway

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.response.header
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.InetAddress
import javax.inject.Inject

/** The REST API. See docs/adr/0007-rest-api-contract-v1.md. */
internal class GatewayApi
    @Inject
    constructor() {
        /** @param allowed whether an address can use the API. */
        fun install(
            application: Application,
            allowed: (InetAddress) -> Boolean,
        ) {
            application.intercept(ApplicationCallPipeline.Plugins) {
                call.response.header(HttpHeaders.CacheControl, "no-store")
                call.response.header("X-Content-Type-Options", "nosniff")
                call.answeringErrors {
                    // It is always an address, so this does not look for a name in the network.
                    if (!allowed(InetAddress.getByName(call.request.local.remoteAddress))) {
                        throw Problem(HttpStatusCode.Forbidden, "address_not_allowed", "Only for the local network")
                    }
                    proceed()
                }
            }
            application.routing {
                route("/v1/health") {
                    answer(HttpMethod.Get) { call.respond(buildJsonObject { put("status", "ok") }) }
                }
                route("{...}") {
                    handle { throw Problem(HttpStatusCode.NotFound, "not_found", "There is nothing at this address") }
                }
            }
        }
    }
