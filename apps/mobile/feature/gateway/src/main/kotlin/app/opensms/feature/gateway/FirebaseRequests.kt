package app.opensms.feature.gateway

import android.util.Log
import app.opensms.core.messaging.ApiClient
import app.opensms.core.messaging.ApiMessages
import app.opensms.core.messaging.SendResult
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import java.time.Clock
import java.time.Duration
import javax.inject.Inject

/**
 * What arrives from Firebase.
 *
 * @property data what the client wrote.
 * @property id the one that Google gave it.
 * @property sentAt when Google received it.
 */
internal class FirebasePush(
    val data: Map<String, String>,
    val id: String?,
    val sentAt: Long,
)

/** Accepts the requests that arrive through Firebase, with the same rules as the ones of the network. */
internal class FirebaseRequests
    @Inject
    constructor(
        private val settings: FirebaseSettings,
        private val gateway: Gateway,
        private val keys: ApiKeys,
        private val messages: ApiMessages,
        private val clock: Clock,
    ) {
        /** Nobody waits for an answer, so the phone remembers the result for the user. */
        @Suppress("TooGenericExceptionCaught") // As in the API, an error does not stop the app.
        suspend fun receive(push: FirebasePush) {
            // The last ones can arrive after the user turned it off.
            if (!settings.read().enabled) return
            val problem =
                try {
                    accept(push)
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Problem) {
                    e.code
                } catch (e: Exception) {
                    // The message of the exception could contain data of the request.
                    Log.e(TAG, "Unexpected error with Firebase: ${e.javaClass.simpleName}")
                    INTERNAL_ERROR
                }
            settings.record(problem)
        }

        /** Google discards the messages that wait if there are too many. It does not say how many they were. */
        suspend fun onLost() = settings.record(LOST)

        private suspend fun accept(push: FirebasePush) {
            val client = ApiClient(CLIENT, check(push))
            val idempotencyKey =
                push.data[IDEMPOTENCY_KEY]?.also(::checkIdempotencyKey)
                    // Google can deliver the same message twice.
                    ?: push.id?.let { "$CLIENT:$it" }
            val body = parseObject(push.data[REQUEST].orEmpty().encodeToByteArray())
            val result = messages.send(body.toRequest(client, idempotencyKey))
            if (result is SendResult.Rejected) throw result.problem()
            // Android could have stopped it. It lets the apps start again when an urgent message arrives.
            if (gateway.status.value == GatewayStatus.Off) gateway.resume()
        }

        /** @return the key of the client. */
        private suspend fun check(push: FirebasePush): String {
            val key = push.data[KEY]?.let { keys.matching(it) }
            val problem =
                when {
                    !gateway.isOn() -> API_OFF

                    key == null -> UNAUTHORIZED

                    // The phone remembers the requests for the same time. After it, a repeated one would send again.
                    clock.millis() - push.sentAt > LONGEST_DELAY.toMillis() -> TOO_OLD

                    else -> return key.id
                }
            throw Problem(HttpStatusCode.Forbidden, problem, "The phone does not accept this request")
        }

        companion object {
            const val API_OFF = "api_off"
            const val UNAUTHORIZED = "unauthorized"
            const val TOO_OLD = "request_too_old"
            const val LOST = "requests_lost"
            const val INTERNAL_ERROR = "internal_error"

            /** Instead of the address of the client, which Google does not say. */
            const val CLIENT = "firebase"
            private const val KEY = "apiKey"
            private const val REQUEST = "request"
            private const val IDEMPOTENCY_KEY = "idempotencyKey"
            private const val TAG = "OpenSMS"
            private val LONGEST_DELAY = Duration.ofDays(1)
        }
    }
