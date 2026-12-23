package app.opensms.core.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver

/** Repositories without files. The messages are in the [FakeMessageStore] that the test registers. */
class InMemoryRepositories(
    context: Context,
) {
    private val database =
        Room
            .inMemoryDatabaseBuilder<GatewayDatabase>(context)
            .setDriver(AndroidSQLiteDriver())
            .addAutoMigrationSpec(MoveSettings(context))
            .build()

    val webhooks = WebhookStore(database.webhooks())
    val outbox = WebhookOutbox(database.deliveries(), database.webhooks())
    val operations = Operations(database.operations(), webhooks)
    val outgoing = OutgoingRepository(database.messages(), database.operations(), SmsStore(context))
    val messages = MessageRepository(context, outgoing)
    val history = MessageHistory(context, database.messages())
    val settings = SettingsStore(database.settings())
    val sims = SimStore(database.sims())
    val keys = ApiKeyStore(database.keys())
    val audit = AuditLog(database.audit())
    val retention = Retention(settings, database.operations(), database.keys(), database.audit(), database.deliveries())
}
