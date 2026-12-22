package app.opensms.core.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver

/** A repository without files. The messages go to the provider that the test registers. */
fun createInMemoryOutgoingRepository(context: Context): OutgoingRepository =
    OutgoingRepository(
        Room
            .inMemoryDatabaseBuilder<GatewayDatabase>(context)
            .setDriver(AndroidSQLiteDriver())
            .build()
            .outgoing(),
        SmsStore(context),
    )
