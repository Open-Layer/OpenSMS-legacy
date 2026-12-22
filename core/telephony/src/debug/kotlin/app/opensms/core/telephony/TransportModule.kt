package app.opensms.core.telephony

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Debug builds never send real messages. */
@Module
@InstallIn(SingletonComponent::class)
internal interface TransportModule {
    @Binds
    fun transport(transport: FakeMessageTransport): MessageTransport
}
