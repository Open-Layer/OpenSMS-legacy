package app.opensms.feature.gateway

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/**
 * Receives what the project of the user sends to this phone.
 *
 * Google calls it outside of the main thread, and the phone can sleep when it ends. That is why it waits.
 */
@AndroidEntryPoint
internal class FirebaseReceiver : FirebaseMessagingService() {
    @Inject
    lateinit var requests: FirebaseRequests

    @Inject
    lateinit var settings: FirebaseSettings

    override fun onMessageReceived(message: RemoteMessage) =
        runBlocking { requests.receive(FirebasePush(message.data, message.messageId, message.sentTime)) }

    override fun onDeletedMessages() = runBlocking { requests.onLost() }

    /**
     * Also when the address changes. If the user turned it off in the meantime, the app needs the address to know that
     * it has to cancel the registration.
     */
    override fun onRegistered(installationId: String) =
        runBlocking { settings.update { if (it.project == null) it else it.copy(address = installationId) } }
}
