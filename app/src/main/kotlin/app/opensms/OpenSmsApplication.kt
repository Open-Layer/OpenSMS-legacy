package app.opensms

import android.app.Application
import app.opensms.core.data.Retention
import app.opensms.core.messaging.SendQueue
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

@HiltAndroidApp
class OpenSmsApplication : Application() {
    @Inject
    lateinit var sendQueue: SendQueue

    @Inject
    lateinit var retention: Retention

    @Inject
    lateinit var clock: Clock

    override fun onCreate() {
        super.onCreate()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        sendQueue.start(scope)
        scope.launch { retention.run(clock) }
    }
}
