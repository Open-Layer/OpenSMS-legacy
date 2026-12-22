package app.opensms.core.messaging

import app.opensms.core.telephony.IncomingSmsHandler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface MessagingModule {
    @Binds
    fun incomingSmsHandler(recorder: IncomingSmsRecorder): IncomingSmsHandler
}
