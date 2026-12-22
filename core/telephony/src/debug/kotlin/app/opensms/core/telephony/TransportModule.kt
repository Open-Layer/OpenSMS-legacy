package app.opensms.core.telephony

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider

/** Debug builds only send real messages when they are built with `-Popensms.realTransport=true`. */
@Module
@InstallIn(SingletonComponent::class)
internal object TransportModule {
    @Provides
    fun transport(
        fake: Provider<FakeMessageTransport>,
        real: Provider<SmsTransport>,
    ): MessageTransport = if (BuildConfig.REAL_TRANSPORT) real.get() else fake.get()
}
