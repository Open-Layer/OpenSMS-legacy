package app.opensms

import android.app.Application
import app.opensms.core.messaging.SendQueue
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Inject

@HiltAndroidApp
class OpenSmsApplication : Application() {
    @Inject
    lateinit var sendQueue: SendQueue

    override fun onCreate() {
        super.onCreate()
        sendQueue.start(CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }
}
