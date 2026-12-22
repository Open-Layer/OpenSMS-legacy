package app.opensms.core.telephony

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface TransportModule {
    @Binds
    fun transport(transport: SmsTransport): MessageTransport
}
