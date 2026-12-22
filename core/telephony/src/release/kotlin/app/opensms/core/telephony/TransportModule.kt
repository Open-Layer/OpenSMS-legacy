package app.opensms.core.telephony

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Release builds cannot send messages until the real transport exists. */
@Module
@InstallIn(SingletonComponent::class)
internal interface TransportModule {
    @Binds
    fun transport(transport: UnavailableMessageTransport): MessageTransport
}
