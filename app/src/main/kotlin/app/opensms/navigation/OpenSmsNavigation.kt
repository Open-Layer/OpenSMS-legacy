package app.opensms.navigation

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import app.opensms.feature.messaging.ConversationsScreen

@Composable
fun OpenSmsNavigation() {
    val backStack = rememberNavBackStack(Conversations)
    NavDisplay(
        backStack = backStack,
        entryProvider =
            entryProvider {
                entry<Conversations> { ConversationsScreen() }
            },
    )
}
