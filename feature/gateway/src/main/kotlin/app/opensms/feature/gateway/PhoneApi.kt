package app.opensms.feature.gateway

import android.content.Context
import app.opensms.core.data.Operations
import app.opensms.core.messaging.ApiMessages
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.http.HttpMethod
import io.ktor.server.routing.Route
import io.ktor.server.routing.route
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.Instant
import javax.inject.Inject

/** To know the state of the phone. The contract is in docs/openapi.yaml. */
internal class PhoneApi
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val messages: ApiMessages,
        private val operations: Operations,
    ) {
        /** @param startedAt when the API started. */
        fun install(
            route: Route,
            startedAt: Instant,
        ) {
            route.route(GatewayAccess.HEALTH) {
                answer(HttpMethod.Get to { call.respond(buildJsonObject { put("status", "ok") }) })
            }
            route.route("/v1/status") { answer(HttpMethod.Get to { call.respond(status(startedAt)) }) }
            route.route("/v1/sims") { answer(HttpMethod.Get to { call.respond(sims()) }) }
        }

        private suspend fun status(startedAt: Instant): JsonObject {
            val stats = operations.stats()
            return buildJsonObject {
                put("status", "RUNNING")
                put(
                    "version",
                    context.packageManager
                        .getPackageInfo(context.packageName, 0)
                        .versionName
                        .orEmpty(),
                )
                put("startedAt", startedAt.toEpochMilli().toText())
                put("pending", stats.pending)
                put("stats", stats.toJson())
            }
        }

        private suspend fun sims(): JsonObject =
            buildJsonObject {
                putJsonArray("sims") {
                    messages.sims().forEach { sim ->
                        addJsonObject {
                            put("slot", sim.slot)
                            put("name", sim.alias ?: sim.name)
                            put("operator", sim.operator)
                            put("status", sim.status.name)
                            put("enabled", sim.enabled)
                        }
                    }
                }
            }
    }
