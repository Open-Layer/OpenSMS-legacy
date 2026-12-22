package app.opensms

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.opensms.core.telephony.SmsRole
import app.opensms.feature.messaging.toMessageRequest
import app.opensms.theme.OpenSmsTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var smsRole: SmsRole

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OpenSmsTheme { OpenSmsApp(smsRole, intent.toMessageRequest()) }
        }
    }
}
