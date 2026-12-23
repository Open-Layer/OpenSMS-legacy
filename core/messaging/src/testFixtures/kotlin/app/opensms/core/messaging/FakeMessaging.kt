package app.opensms.core.messaging

import android.app.Application
import android.app.role.RoleManager
import app.opensms.core.data.InMemoryRepositories
import app.opensms.core.model.FailureReason
import app.opensms.core.model.OutgoingMessage
import app.opensms.core.telephony.EmergencyNumbers
import app.opensms.core.telephony.Handover
import app.opensms.core.telephony.SimCards
import app.opensms.core.telephony.SimMonitor
import app.opensms.core.telephony.SmsRole
import org.robolectric.Shadows.shadowOf
import java.time.Clock

/** The queue with simulated messages. The app starts as the default one. */
class FakeMessaging(
    private val application: Application,
    val repositories: InMemoryRepositories = InMemoryRepositories(application),
    private val clock: Clock = Clock.systemUTC(),
) {
    private val roles = shadowOf(application.getSystemService(RoleManager::class.java))
    private val sims = SimCards(application)
    private val timer = QueueTimer(application, clock)

    val pool = SimPool(sims, SimMonitor(application, sims), repositories.sims, SimTurns(RoundRobin(), timer), timer)

    val transport = RecordingTransport()
    val sent: List<OutgoingMessage> get() = transport.sent
    val settings = SendingSettings(repositories.settings)
    val queue = newQueue()
    val destinations = DestinationSettings(repositories.settings, repositories.audit, clock)
    val access = MessagingAccess(SmsRole(application))
    val sender = MessageSender(queue, repositories.outgoing, repositories.messages, sims, transport)
    val history = ApiHistory(repositories.history, sender)
    val api = newApi(queue)

    init {
        roles.addAvailableRole(RoleManager.ROLE_SMS)
        holdRole()
    }

    /** As after a restart of the app. */
    fun newQueue() =
        SendQueue(
            repositories.outgoing,
            transport,
            SmsRole(application),
            pool,
            settings,
            timer,
        )

    fun newApi(queue: SendQueue = newQueue()): ApiMessages {
        val numbers = PhoneNumbers(destinations, Destinations(EmergencyNumbers(application)))
        return ApiMessages(queue, repositories.operations, sender, numbers, pool, clock)
    }

    /** Sends what the API has to send now, as while it is on. */
    suspend fun sendDue() {
        queue.apiOpen = true
        queue.step()
    }

    /** @param reason `null` to accept the messages again. */
    fun rejectWith(reason: FailureReason?) {
        transport.handover = reason?.let(Handover::Rejected) ?: Handover.Accepted
    }

    fun holdRole() = roles.addHeldRole(RoleManager.ROLE_SMS)

    fun loseRole() = roles.removeHeldRole(RoleManager.ROLE_SMS)
}
