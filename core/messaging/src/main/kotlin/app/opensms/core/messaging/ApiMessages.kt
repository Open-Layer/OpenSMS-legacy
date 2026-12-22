package app.opensms.core.messaging

import app.opensms.core.data.AcceptedMessage
import app.opensms.core.data.AcceptedMessages
import app.opensms.core.data.OutgoingRecord
import app.opensms.core.data.OutgoingRepository
import app.opensms.core.model.FailureReason
import app.opensms.core.model.MessageAddress
import app.opensms.core.model.MessageStatus
import app.opensms.core.model.OutgoingMessage
import app.opensms.core.model.SimCard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What a client of the API wants to send.
 *
 * It is not a data class on purpose: a generated `toString` would expose the text in logs.
 *
 * @property simSlot `null` to use the default SIM.
 * @property client its address.
 * @property key two requests with the same one are the same message.
 */
class ApiRequest(
    val recipient: MessageAddress,
    val text: String,
    val simSlot: Int?,
    val client: String,
    val key: String?,
)

/** A message that was sent through the API. As [ApiRequest], it is not a data class. */
class ApiMessage internal constructor(
    private val accepted: AcceptedMessage,
    private val record: OutgoingRecord,
    private val content: OutgoingMessage,
) {
    val id: String get() = accepted.id
    val recipient: MessageAddress get() = content.recipient
    val text: String get() = content.text
    val simSlot: Int? get() = accepted.simSlot
    val parts: Int get() = accepted.parts
    val status: MessageStatus get() = record.status

    /** Why the last attempt failed, also while the message waits for another one. */
    val failure: FailureReason? get() = record.failure
    val acceptedAt: Instant get() = Instant.ofEpochMilli(accepted.acceptedAt)
    val updatedAt: Instant get() = Instant.ofEpochMilli(record.updatedAt)
}

sealed interface ApiResult {
    class Accepted(
        val message: ApiMessage,
    ) : ApiResult

    /** The client had already asked for it, so it was not sent again. */
    class Repeated(
        val message: ApiMessage,
    ) : ApiResult

    sealed interface Rejected : ApiResult

    /** The same key was used with another content. */
    data object KeyReused : Rejected

    /** The client had already asked for it, and then the user deleted it from the phone. */
    data object Deleted : Rejected

    data object SimUnavailable : Rejected

    data object EmergencyNumber : Rejected

    /** Short codes and premium numbers need that the user allows them. */
    data object SpecialNumber : Rejected

    /** The text is longer than one of the limits. */
    data object TooManyParts : Rejected

    class LimitReached(
        val retryAfter: Duration,
    ) : Rejected

    /** The message store failed. The client can repeat the request, with the same key. */
    data object Unavailable : Rejected
}

/** Who asked for a message through the API. */
class ApiOrigin internal constructor(
    internal val client: String,
    internal val keyHash: String?,
    internal val contentHash: String?,
)

/**
 * The messages of the API. It only shows the ones that were sent through it.
 *
 * See docs/adr/0007-rest-api-contract-v1.md and docs/adr/0008-outbound-queue-and-delivery-status.md.
 */
@Singleton
class ApiMessages
    @Inject
    internal constructor(
        private val queue: SendQueue,
        private val outgoing: OutgoingRepository,
        private val accepted: AcceptedMessages,
        private val sender: MessageSender,
        private val rules: SendRules,
        private val clock: Clock,
    ) {
        /** Two simultaneous requests with the same key must not send two messages. */
        private val mutex = Mutex()

        /** What the clients sent, from the newest to the oldest. */
        val activity: Flow<List<AcceptedMessage>> get() = accepted.activity

        fun sims(): List<SimCard> = sender.sims()

        fun defaultSim(): SimCard? = sender.defaultSim()

        suspend fun send(request: ApiRequest): ApiResult =
            mutex.withLock {
                accepted.forgetOld(clock.millis())
                val origin = ApiOrigin(request.client, request.key?.let(::hash), request.contentHash())
                val previous = origin.keyHash?.let { accepted.withKey(it) }
                if (previous == null) accept(request, origin) else repeat(previous, origin)
            }

        /** @return `null` if it does not exist or was not sent through the API. */
        suspend fun find(id: String): ApiMessage? = accepted.find(id)?.takeIf { it.client != null }?.let { read(it) }

        private suspend fun accept(
            request: ApiRequest,
            origin: ApiOrigin,
        ): ApiResult {
            val sim = if (request.simSlot == null) defaultSim() else sims().find { it.slot == request.simSlot }
            val problem =
                if (sim == null && request.simSlot != null) {
                    ApiResult.SimUnavailable
                } else {
                    rules.problemOf(request.recipient, sim?.slot, sender.countParts(request.text))
                }
            return problem ?: send(request, sim, origin)
        }

        private suspend fun send(
            request: ApiRequest,
            sim: SimCard?,
            origin: ApiOrigin,
        ): ApiResult {
            val id = queue.enqueue(request.recipient, request.text, sim, origin)
            return id?.let { find(it) }?.let(ApiResult::Accepted) ?: ApiResult.Unavailable
        }

        private suspend fun repeat(
            previous: AcceptedMessage,
            origin: ApiOrigin,
        ): ApiResult =
            when {
                previous.contentHash != origin.contentHash -> ApiResult.KeyReused
                else -> read(previous)?.let(ApiResult::Repeated) ?: missing(previous)
            }

        private suspend fun missing(message: AcceptedMessage): ApiResult =
            if (outgoing.find(message.id) == null) ApiResult.Deleted else ApiResult.Unavailable

        private suspend fun read(accepted: AcceptedMessage): ApiMessage? =
            outgoing.find(accepted.id)?.let { record ->
                outgoing.message(record)?.let { ApiMessage(accepted, record, it) }
            }

        /** The key of the client protects it, because the text and the number could be guessed from a simple hash. */
        private fun ApiRequest.contentHash(): String? {
            if (key == null) return null
            val mac = Mac.getInstance(HMAC).apply { init(SecretKeySpec(key.encodeToByteArray(), HMAC)) }
            return mac.doFinal("$simSlot\n${recipient.value}\n$text".encodeToByteArray()).toHex()
        }

        private fun hash(key: String): String =
            MessageDigest.getInstance("SHA-256").digest(key.encodeToByteArray()).toHex()

        private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

        private companion object {
            const val HMAC = "HmacSHA256"
        }
    }
