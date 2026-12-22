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
import app.opensms.feature.messaging.MessageRequest
import app.opensms.feature.messaging.NewMessageScreen

/** @param request what another app wants to write. It is only used the first time, and not when the screen rotates. */
@Composable
fun OpenSmsNavigation(request: MessageRequest?) {
    val backStack =
        if (request == null) {
            rememberNavBackStack(Conversations)
        } else {
            rememberNavBackStack(Conversations, NewMessage(request.recipients, request.text))
        }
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
                entry<Conversations> {
                    ConversationsScreen(
                        onOpen = { backStack.open(Conversation(it)) },
                        onWrite = { backStack.open(NewMessage()) },
                    )
                }
                entry<NewMessage> { destination ->
                    NewMessageScreen(
                        recipients = destination.recipients,
                        // From the conversation, the user goes back to the list.
                        onOpen = { backStack[backStack.lastIndex] = Conversation(it, destination.text) },
                        onBack = backStack::close,
                    )
                }
                entry<Conversation> { ConversationScreen(it.id, it.text, onBack = backStack::close) }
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
