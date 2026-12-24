package app.opensms.feature.gateway

import android.app.Application
import app.opensms.core.messaging.FakeMessaging
import kotlinx.coroutines.runBlocking

/** The API with simulated messages, and one key that works. */
internal class TestGateway(
    private val application: Application,
    val clock: TestClock = TestClock(),
) {
    val messaging = FakeMessaging(application, clock = clock)
    val repositories = messaging.repositories
    val keys = ApiKeys(repositories.keys, repositories.audit, clock)
    val webhooks = Webhooks(repositories.webhooks, TestBox, repositories.audit, clock)
    val settings = newSettings()
    val firebase = FirebaseSettings(repositories.settings, repositories.audit, clock)
    val api =
        GatewayApi(
            GatewayAccess(keys, RequestLimit(clock), FailedAttempts(clock), repositories.audit, clock),
            PhoneApi(application, messaging.api, repositories.operations),
            MessagesApi(messaging.api, repositories.operations),
            HistoryApi(messaging.history, settings),
        )

    /** As after a restart of the app. */
    fun newSettings() = GatewaySettings(application, repositories.settings, repositories.audit, clock)

    fun createKey(name: String? = "Test"): String = runBlocking { keys.create(name) }
}

/** The tests do not have the Keystore of Android. */
internal object TestBox : SecretBox {
    override fun close(secret: String): String = secret.reversed()

    override fun open(box: String): String? = box.reversed().takeIf { it.startsWith("whsec_") }
}
