package app.opensms.core.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver

/** Repositories without files. The messages are in the [FakeMessageStore] that the test registers. */
class InMemoryRepositories(
    context: Context,
) {
    private val dao =
        Room
            .inMemoryDatabaseBuilder<GatewayDatabase>(context)
            .setDriver(AndroidSQLiteDriver())
            .build()
            .outgoing()

    val outgoing = OutgoingRepository(dao, SmsStore(context))
    val messages = MessageRepository(context, dao)
}
