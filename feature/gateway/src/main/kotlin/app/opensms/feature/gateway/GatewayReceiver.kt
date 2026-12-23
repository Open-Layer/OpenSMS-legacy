package app.opensms.feature.gateway

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Continues with the API after an update of the app, or after a reboot if the user wants it. */
@AndroidEntryPoint
internal class GatewayReceiver : BroadcastReceiver() {
    @Inject
    lateinit var gateway: Gateway

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action !in ACTIONS) return
        val result = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                gateway.resume()
            } finally {
                result.finish()
            }
        }
    }

    private companion object {
        val ACTIONS = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)
    }
}
