package app.opensms.core.messaging

import android.app.Application
import android.app.role.RoleManager
import app.opensms.core.data.InMemoryRepositories
import app.opensms.core.model.FailureReason
import app.opensms.core.model.OutgoingMessage
import app.opensms.core.telephony.EmergencyNumbers
import app.opensms.core.telephony.Handover
import app.opensms.core.telephony.SimCards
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

    val transport = RecordingTransport()
    val sent: List<OutgoingMessage> get() = transport.sent
    val queue = newQueue()
    val limits = SendLimitSettings(application)
    val access = MessagingAccess(SmsRole(application))
    val sender =
        MessageSender(queue, repositories.outgoing, repositories.messages, SimCards(application), transport)
    val history = ApiHistory(repositories.history, repositories.outgoing, repositories.accepted, sender)
    val api = newApi()

    init {
        roles.addAvailableRole(RoleManager.ROLE_SMS)
        holdRole()
    }

    /** As after a restart of the app. */
    fun newQueue() = SendQueue(repositories.outgoing, transport, SmsRole(application), QueueAlarm(application), clock)

    fun newApi() = ApiMessages(newQueue(), history, repositories.accepted, sender, newRules(), clock)

    private fun newRules() =
        SendRules(
            limits,
            Destinations(EmergencyNumbers(application)),
            repositories.accepted,
            repositories.outgoing,
            clock,
        )

    /** @param reason `null` to accept the messages again. */
    fun rejectWith(reason: FailureReason?) {
        transport.handover = reason?.let(Handover::Rejected) ?: Handover.Accepted
    }

    fun holdRole() = roles.addHeldRole(RoleManager.ROLE_SMS)

    fun loseRole() = roles.removeHeldRole(RoleManager.ROLE_SMS)
}
