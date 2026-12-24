package app.opensms.feature.gateway

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface WebhookModule {
    @Binds
    fun box(box: KeystoreBox): SecretBox

    @Binds
    fun transport(client: WebhookClient): WebhookTransport
}
