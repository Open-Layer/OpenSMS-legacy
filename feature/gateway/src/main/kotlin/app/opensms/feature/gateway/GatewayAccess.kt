package app.opensms.feature.gateway

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.path
import java.net.InetAddress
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
        private val token: GatewayToken,
        private val failedAttempts: FailedAttempts,
    ) {
        /** @return why the client cannot continue, or `null` if it can. */
        fun problemOf(
            call: ApplicationCall,
            place: GatewayPlace,
        ): Problem? {
            // It is always an address, so this does not look for a name in the network.
            val address = InetAddress.getByName(call.request.local.remoteAddress)
            return when {
                !place.allowed(address) -> {
                    Problem(HttpStatusCode.Forbidden, "address_not_allowed", "Only for the local network")
                }

                // A web page can make its own name point to this phone, but it cannot change this header.
                call.request.headers[HttpHeaders.Host] !in place.hosts -> {
                    Problem(HttpStatusCode.Forbidden, "host_not_allowed", "Use the address that the phone shows")
                }

                call.request.path() == HEALTH -> {
                    null
                }

                else -> {
                    failedAttempts.blockOf(address)?.let(::blocked) ?: authenticate(call.token(), address)
                }
            }
        }

        private fun authenticate(
            value: String?,
            address: InetAddress,
        ): Problem? =
            when {
                // This does not try to guess the token. A web page can do it from the computer of a real client.
                value == null -> {
                    unauthorized("The token is missing in the Authorization header")
                }

                token.matches(value) -> {
                    failedAttempts.forget(address)
                    null
                }

                else -> {
                    failedAttempts.add(address)
                    unauthorized("The token is not valid")
                }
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
                "This address is blocked for a while, because it used tokens that are not valid",
                mapOf(HttpHeaders.RetryAfter to (duration.seconds + 1).toString()),
            )

        companion object {
            const val HEALTH = "/v1/health"
            private const val BEARER = "Bearer "
        }
    }
