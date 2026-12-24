package app.opensms.feature.messaging

import app.opensms.core.messaging.IncomingMessageListener
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface NotificationsModule {
    @Binds
    fun incomingMessageListener(notifications: MessageNotifications): IncomingMessageListener
}
