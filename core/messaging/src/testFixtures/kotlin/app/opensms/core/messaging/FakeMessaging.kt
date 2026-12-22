package app.opensms.core.messaging

import android.app.Application
import android.app.role.RoleManager
import app.opensms.core.data.InMemoryRepositories
import app.opensms.core.model.OutgoingMessage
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
    val access = MessagingAccess(SmsRole(application))
    val sender =
        MessageSender(queue, repositories.outgoing, repositories.messages, SimCards(application), transport)

    init {
        roles.addAvailableRole(RoleManager.ROLE_SMS)
        holdRole()
    }

    /** As after a restart of the app. */
    fun newQueue() = SendQueue(repositories.outgoing, transport, SmsRole(application), QueueAlarm(application), clock)

    fun holdRole() = roles.addHeldRole(RoleManager.ROLE_SMS)

    fun loseRole() = roles.removeHeldRole(RoleManager.ROLE_SMS)
}
