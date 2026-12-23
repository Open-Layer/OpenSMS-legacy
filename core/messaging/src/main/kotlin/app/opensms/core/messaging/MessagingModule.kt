package app.opensms.core.messaging

import app.opensms.core.telephony.IncomingSmsHandler
import app.opensms.core.telephony.SendReportHandler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock

@Module
@InstallIn(SingletonComponent::class)
internal interface MessagingModule {
    @Binds
    fun incomingSmsHandler(recorder: IncomingSmsRecorder): IncomingSmsHandler

    @Binds
    fun sendReportHandler(queue: SendQueue): SendReportHandler

    @Binds
    fun simBalancer(balancer: RoundRobin): SimBalancer

    companion object {
        @Provides
        fun clock(): Clock = Clock.systemUTC()
    }
}
