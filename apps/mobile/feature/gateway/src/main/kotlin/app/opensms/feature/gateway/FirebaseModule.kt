package app.opensms.feature.gateway

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface FirebaseModule {
    @Binds
    fun registry(registry: GoogleRegistry): FirebaseRegistry
}
