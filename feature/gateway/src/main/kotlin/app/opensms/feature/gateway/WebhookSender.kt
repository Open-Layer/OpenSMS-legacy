package app.opensms.feature.gateway

import app.opensms.core.data.DeliveryRecord
import app.opensms.core.data.Operations
import app.opensms.core.data.PendingDelivery
import app.opensms.core.data.WebAddress
import app.opensms.core.data.WebhookOutbox
import app.opensms.core.data.WebhookRecord
import app.opensms.core.messaging.Identifier
import app.opensms.core.model.DeliveryProblem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Tells the systems of the user what happens to the messages. See docs/adr/0023-webhooks-of-the-messages.md.
 *
 * Each webhook has its own turn, so a slow system does not delay the others.
 */
internal class WebhookSender
    @Inject
    constructor(
        private val webhooks: Webhooks,
        private val outbox: WebhookOutbox,
        private val operations: Operations,
        private val box: SecretBox,
        private val transport: WebhookTransport,
        private val timer: WebhookTimer,
    ) {
        /** Works until it is cancelled. What was not sent waits for the next time. */
        suspend fun run() =
            coroutineScope {
                launch { outbox.collect(Identifier.EVENT::create) }
                webhooks.all
                    .map { all -> all.filter { it.enabled }.map { it.id } }
                    .distinctUntilChanged()
                    .collectLatest { ids -> coroutineScope { ids.forEach { launch { serve(it) } } } }
            }

        private suspend fun serve(id: String) {
            var failures = 0
            while (true) {
                waitForNext(id)
                val webhook = webhooks.find(id)
                val next = outbox.next(id, timer.now)
                if (webhook == null || next == null) continue
                timer.keepAwake()
                val result = next.record.after(send(webhook, next), timer.now)
                outbox.update(result)
                failures = if (result.problem == null) 0 else failures + 1
                // If the system does not work, its other events do not insist either.
                if (failures > 0) timer.waitUntil(result.updatedAt + pauseAfter(failures), id)
            }
        }

        /** A new event can arrive during the wait, and go before the ones that failed. */
        @OptIn(ExperimentalCoroutinesApi::class)
        private suspend fun waitForNext(id: String) =
            outbox
                .nextAttempt(id)
                .mapLatest {
                    if (it ==
                        null
                    ) {
                        awaitCancellation()
                    } else {
                        timer.waitUntil(it, id)
                    }
                }.first()

        private suspend fun send(
            webhook: WebhookRecord,
            delivery: PendingDelivery,
        ): WebhookAnswer {
            val secret = box.open(webhook.secret) ?: return WebhookAnswer(problem = DeliveryProblem.NO_SECRET)
            val address =
                checkNotNull(WebAddress.parse(delivery.record.url ?: webhook.url)) { "The address is not valid" }
            val body = delivery.toJson(operations.find(delivery.record.operationId)).toString()
            val eventId = delivery.record.eventId
            val time = timer.now / SECOND
            val headers =
                mapOf(
                    "Content-Type" to "application/json",
                    "User-Agent" to "OpenSMS",
                    "webhook-id" to eventId,
                    "webhook-timestamp" to time.toString(),
                    "webhook-signature" to sign(secret, eventId, time, body),
                )
            return transport.post(address, headers, body)
        }
    }

/** @return the delivery after an attempt, with the date of the next one if it did not work. */
internal fun DeliveryRecord.after(
    answer: WebhookAnswer,
    now: Long,
): DeliveryRecord {
    val wait = WAITS.getOrElse(attempts) { WAITS.last() }
    // Without an answer, the next event can find out soon that the system is back.
    val next = now + if (answer.status == null) minOf(wait, LONGEST_PAUSE) else wait
    return copy(
        attempts = attempts + 1,
        nextAttemptAt = next.takeIf { answer.problem != null && it < createdAt + MAX_AGE },
        answer = answer.status,
        problem = answer.problem,
        updatedAt = now,
    )
}

/** @param failures how many in a row, at least one. */
internal fun pauseAfter(failures: Int): Long =
    (SECOND shl (failures - 1).coerceAtMost(MAX_DOUBLES)).coerceAtMost(LONGEST_PAUSE)

private const val SECOND = 1_000L
private const val MINUTE = 60 * SECOND
private const val HOUR = 60 * MINUTE

/** Between one attempt and the next one of the same event. The last one repeats. */
@Suppress("MagicNumber")
private val WAITS = listOf(10 * SECOND, 30 * SECOND, 2 * MINUTE, 10 * MINUTE, 30 * MINUTE, HOUR, 3 * HOUR)
private const val LONGEST_PAUSE = 5 * MINUTE
private const val MAX_DOUBLES = 10

/** After this time, nobody expects the event anymore. */
private const val MAX_AGE = 24 * HOUR
