package app.opensms.core.messaging

import app.opensms.core.telephony.IncomingSmsHandler
import app.opensms.core.telephony.SendReportHandler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface MessagingModule {
    @Binds
    fun incomingSmsHandler(recorder: IncomingSmsRecorder): IncomingSmsHandler

    companion object {
        /** The queue will handle the reports. Nothing sends messages before it exists. */
        @Provides
        fun sendReportHandler() = SendReportHandler {}
    }
}
