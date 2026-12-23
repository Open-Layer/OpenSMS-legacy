package app.opensms.feature.gateway

import app.opensms.core.data.ApiKeyRecord
import app.opensms.core.data.AuditLog
import app.opensms.core.model.AuditAction
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.path
import java.net.InetAddress
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/**
 * Where the API is.
 *
 * @property hosts what the clients can write in the `Host` header: the addresses of the phone, with the port.
 * @property startedAt when it started there.
 * @property allowed whether a client can use the API from an address.
 */
internal class GatewayPlace(
    val hosts: Set<String>,
    val startedAt: Instant,
    val allowed: (InetAddress) -> Boolean,
)

/** Decides who can use the API. See docs/adr/0006-api-authentication-and-transport.md. */
internal class GatewayAccess
    @Inject
    constructor(
        private val keys: ApiKeys,
        private val limit: RequestLimit,
        private val failedAttempts: FailedAttempts,
        private val audit: AuditLog,
        private val clock: Clock,
    ) {
        /**
         * Fails with a [Problem] if the client cannot continue.
         *
         * @return the key of the client, or `null` if what it asks for does not need one.
         */
        suspend fun check(
            call: ApplicationCall,
            place: GatewayPlace,
        ): ApiKeyRecord? {
            // It is always an address, so this does not look for a name in the network.
            val address = InetAddress.getByName(call.request.local.remoteAddress)
            problemOf(call, address, place)?.let { throw it }
            if (call.request.path() == HEALTH) return null
            failedAttempts.blockOf(address)?.let { throw blocked(it) }
            return authenticate(call.token(), address)
        }

        private fun problemOf(
            call: ApplicationCall,
            address: InetAddress,
            place: GatewayPlace,
        ): Problem? =
            when {
                !place.allowed(address) -> {
                    Problem(HttpStatusCode.Forbidden, "address_not_allowed", "Only for the local network")
                }

                // A web page can make its own name point to this phone, but it cannot change this header.
                call.request.headers[HttpHeaders.Host] !in place.hosts -> {
                    Problem(HttpStatusCode.Forbidden, "host_not_allowed", "Use the address that the phone shows")
                }

                else -> {
                    limit.add(address)?.let(::tooMany)
                }
            }

        private suspend fun authenticate(
            value: String?,
            address: InetAddress,
        ): ApiKeyRecord {
            // This does not try to guess the key. A web page can do it from the computer of a real client.
            if (value == null) throw unauthorized("The API key is missing in the Authorization header")
            val key = keys.matching(value)
            if (key == null) {
                if (failedAttempts.add(address)) {
                    audit.add(AuditAction.ADDRESS_BLOCKED, clock.millis(), address.hostAddress)
                }
                throw unauthorized("The API key is not valid")
            }
            failedAttempts.forget(address)
            return key
        }

        private fun ApplicationCall.token(): String? =
            request.headers[HttpHeaders.Authorization]
                ?.takeIf { it.startsWith(BEARER, ignoreCase = true) }
                ?.drop(BEARER.length)
                ?.trim()

        private fun unauthorized(title: String) =
            Problem(HttpStatusCode.Unauthorized, "unauthorized", title, mapOf(HttpHeaders.WWWAuthenticate to "Bearer"))

        private fun blocked(duration: Duration) =
            Problem(
                HttpStatusCode.TooManyRequests,
                "too_many_failed_attempts",
                "This address is blocked for a while, because it used keys that are not valid",
                retryAfter(duration),
            )

        private fun tooMany(duration: Duration) =
            Problem(
                HttpStatusCode.TooManyRequests,
                "too_many_requests",
                "This address sent more than ${RequestLimit.MAX_REQUESTS} requests in one minute",
                retryAfter(duration),
            )

        private fun retryAfter(duration: Duration) = mapOf(HttpHeaders.RetryAfter to (duration.seconds + 1).toString())

        companion object {
            const val HEALTH = "/v1/health"
            private const val BEARER = "Bearer "
        }
    }
