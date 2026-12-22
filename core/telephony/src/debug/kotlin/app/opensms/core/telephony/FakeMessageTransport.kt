package app.opensms.core.telephony

import app.opensms.core.model.OutgoingMessage
import app.opensms.core.telephony.SendReport.Outcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/** Records messages instead of sending them, and reports them as sent and delivered. */
@Singleton
class FakeMessageTransport internal constructor(
    private val handler: Provider<SendReportHandler>,
    private val scope: CoroutineScope,
) : MessageTransport {
    @Inject
    constructor(handler: Provider<SendReportHandler>) : this(handler, CoroutineScope(Dispatchers.Default))

    private val recorded = mutableListOf<OutgoingMessage>()

    val messages: List<OutgoingMessage>
        get() = synchronized(recorded) { recorded.toList() }

    override val sendsRealMessages = false

    override suspend fun send(
        message: OutgoingMessage,
        attempt: Int,
    ): Handover {
        synchronized(recorded) { recorded += message }
        val parts = countSmsParts(message.text)
        scope.launch {
            for (outcome in listOf(Outcome.Sent, Outcome.Delivered)) {
                delay(REPORT_MILLIS)
                repeat(parts) { handler.get().onReport(SendReport(message.id, attempt, it, parts, outcome)) }
            }
        }
        return Handover.Accepted
    }

    private companion object {
        const val REPORT_MILLIS = 1_000L
    }
}
