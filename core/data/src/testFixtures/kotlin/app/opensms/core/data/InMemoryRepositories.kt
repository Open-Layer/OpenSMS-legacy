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
            .build()
    private val dao = database.outgoing()

    val accepted = AcceptedMessages(database.accepted())
    val outgoing = OutgoingRepository(dao, SmsStore(context))
    val messages = MessageRepository(context, dao)
    val history = MessageHistory(context, dao)
}
