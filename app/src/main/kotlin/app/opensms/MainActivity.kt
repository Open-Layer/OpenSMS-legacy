package app.opensms

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavKey
import app.opensms.core.telephony.SmsRole
import app.opensms.navigation.toDestination
import app.opensms.theme.OpenSmsTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var smsRole: SmsRole

    /** The screen that a notification or another app wants to open, until it is open. */
    private var request by mutableStateOf<NavKey?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The intent is the same after rotating the screen, but the user could have closed that screen.
        if (savedInstanceState?.getBoolean(OPENED) != true) request = intent.toDestination()
        setContent {
            OpenSmsTheme { OpenSmsApp(smsRole, request, onOpened = { request = null }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.toDestination()?.let { request = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(OPENED, request == null)
    }

    private companion object {
        const val OPENED = "opened"
    }
}
