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

/** Data that does not belong in the message store. See docs/adr/0020-operations-and-bulk-sending.md. */
@Database(
    entities = [
        OperationRecord::class,
        MessageRecord::class,
        AttemptRecord::class,
        PartRecord::class,
        EventRecord::class,
        SettingRecord::class,
        SimRecord::class,
        ApiKeyRecord::class,
        AuditRecord::class,
        WebhookRecord::class,
        DeliveryRecord::class,
        PositionRecord::class,
    ],
    version = 7,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5, spec = MoveSettings::class),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
    ],
)
internal abstract class GatewayDatabase : RoomDatabase() {
    abstract fun messages(): MessageDao

    abstract fun operations(): OperationDao

    abstract fun settings(): SettingDao

    abstract fun sims(): SimDao

    abstract fun keys(): ApiKeyDao

    abstract fun audit(): AuditDao

    abstract fun webhooks(): WebhookDao

    abstract fun deliveries(): DeliveryDao
}

@Module
@InstallIn(SingletonComponent::class)
internal object DatabaseModule {
    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
    ): GatewayDatabase = open(context, "gateway.db")

    fun open(
        context: Context,
        name: String,
    ): GatewayDatabase =
        Room
            .databaseBuilder<GatewayDatabase>(context, name)
            .setDriver(AndroidSQLiteDriver())
            .addMigrations(AddOperations)
            .addAutoMigrationSpec(MoveSettings(context))
            .addCallback(DeleteOldSettings(context))
            .build()

    @Provides
    fun messages(database: GatewayDatabase): MessageDao = database.messages()

    @Provides
    fun operations(database: GatewayDatabase): OperationDao = database.operations()

    @Provides
    fun settings(database: GatewayDatabase): SettingDao = database.settings()

    @Provides
    fun sims(database: GatewayDatabase): SimDao = database.sims()

    @Provides
    fun keys(database: GatewayDatabase): ApiKeyDao = database.keys()

    @Provides
    fun audit(database: GatewayDatabase): AuditDao = database.audit()

    @Provides
    fun webhooks(database: GatewayDatabase): WebhookDao = database.webhooks()

    @Provides
    fun deliveries(database: GatewayDatabase): DeliveryDao = database.deliveries()
}
