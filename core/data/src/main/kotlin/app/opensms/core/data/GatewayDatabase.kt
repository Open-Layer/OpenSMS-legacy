package app.opensms.core.data

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Data that does not belong in the message store. See docs/adr/0010-persistence-and-data-protection.md. */
@Database(
    entities = [OutgoingRecord::class, OutgoingPart::class, AcceptedMessage::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
internal abstract class GatewayDatabase : RoomDatabase() {
    abstract fun outgoing(): OutgoingDao

    abstract fun accepted(): AcceptedDao
}

@Module
@InstallIn(SingletonComponent::class)
internal object DatabaseModule {
    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
    ): GatewayDatabase =
        Room.databaseBuilder<GatewayDatabase>(context, "gateway.db").setDriver(AndroidSQLiteDriver()).build()

    @Provides
    fun outgoing(database: GatewayDatabase): OutgoingDao = database.outgoing()

    @Provides
    fun accepted(database: GatewayDatabase): AcceptedDao = database.accepted()
}
