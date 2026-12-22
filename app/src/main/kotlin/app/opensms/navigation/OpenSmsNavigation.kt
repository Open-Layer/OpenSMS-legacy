package app.opensms.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.opensms.feature.messaging.ConversationScreen
import app.opensms.feature.messaging.ConversationsScreen

@Composable
fun OpenSmsNavigation() {
    val backStack = rememberNavBackStack(Conversations)
    NavDisplay(
        backStack = backStack,
        onBack = backStack::close,
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                // Each screen has its own data, and loses it when it is closed.
                rememberViewModelStoreNavEntryDecorator(),
            ),
        entryProvider =
            entryProvider {
                entry<Conversations> { ConversationsScreen(onOpen = { backStack.open(Conversation(it)) }) }
                entry<Conversation> { ConversationScreen(it.id, onBack = backStack::close) }
            },
    )
}

/** Two quick taps must not open the same screen twice. */
private fun NavBackStack<NavKey>.open(destination: NavKey) {
    if (last() != destination) add(destination)
}

/** The first screen is never closed, even with two quick taps. */
private fun NavBackStack<NavKey>.close() {
    if (size > 1) removeAt(lastIndex)
}
