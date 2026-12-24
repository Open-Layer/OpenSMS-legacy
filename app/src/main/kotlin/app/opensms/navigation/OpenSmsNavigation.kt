package app.opensms.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.opensms.BuildConfig
import app.opensms.core.model.MessageStatus
import app.opensms.feature.gateway.ApiDocsScreen
import app.opensms.feature.gateway.DashboardLinks
import app.opensms.feature.gateway.DashboardScreen
import app.opensms.feature.gateway.DeliveriesScreen
import app.opensms.feature.gateway.EventsScreen
import app.opensms.feature.gateway.GatewayScreen
import app.opensms.feature.gateway.GatewaySetting
import app.opensms.feature.gateway.KeysScreen
import app.opensms.feature.gateway.MessageScreen
import app.opensms.feature.gateway.MessagesScreen
import app.opensms.feature.gateway.OperationScreen
import app.opensms.feature.gateway.OperationsScreen
import app.opensms.feature.gateway.ResumeGateway
import app.opensms.feature.gateway.SecurityLogScreen
import app.opensms.feature.gateway.SimsScreen
import app.opensms.feature.gateway.WebhookScreen
import app.opensms.feature.gateway.WebhooksScreen
import app.opensms.feature.messaging.ConversationScreen
import app.opensms.feature.messaging.ConversationsScreen
import app.opensms.feature.messaging.NewMessageScreen
import app.opensms.feature.messaging.SearchScreen
import app.opensms.feature.messaging.SettingsScreen

/** @param request the screen that a notification or another app wants to open. */
@Composable
internal fun OpenSmsNavigation(
    request: NavKey?,
    onOpened: () -> Unit,
) {
    // The first time, it is there from the start, so that the list does not appear before it. This must be a single
    // call: with one for each case, the screens would be lost when the request ends.
    @Suppress("SpreadOperator")
    val backStack = rememberNavBackStack(*listOfNotNull(Conversations, request).toTypedArray())
    LaunchedEffect(request) {
        if (request != null) {
            backStack.show(request)
            onOpened()
        }
    }
    ResumeGateway()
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
                        onSearch = { backStack.open(Search) },
                        onSettings = { backStack.open(Settings) },
                    )
                }
                entry<NewMessage> { destination ->
                    NewMessageScreen(
                        recipients = destination.recipients,
                        text = destination.text,
                        // From the conversation, the user goes back to the list.
                        onOpen = { id, text -> backStack[backStack.lastIndex] = Conversation(id, text) },
                        onSent = backStack::close,
                        onBack = backStack::close,
                    )
                }
                entry<Conversation> { ConversationScreen(it.id, it.text, it.foundSmsId, onBack = backStack::close) }
                entry<Search> {
                    SearchScreen(
                        onOpen = { id, smsId -> backStack.open(Conversation(id, foundSmsId = smsId)) },
                        onBack = backStack::close,
                    )
                }
                entry<Settings> {
                    SettingsScreen(BuildConfig.VERSION_NAME, onBack = backStack::close) {
                        GatewaySetting(onClick = { backStack.open(Gateway) })
                    }
                }
                gateway(backStack)
            },
    )
}

private fun EntryProviderScope<NavKey>.gateway(backStack: NavBackStack<NavKey>) {
    val links =
        object : DashboardLinks {
            override fun openSettings() = backStack.open(GatewaySettings)

            override fun openOperations() = backStack.open(Operations)

            override fun openMessages(status: MessageStatus?) = backStack.open(ApiMessages(status))

            override fun openEvents() = backStack.open(Events)

            override fun openSims() = backStack.open(Sims)

            override fun openDocs() = backStack.open(ApiDocs)
        }
    val openMessage = { id: String -> backStack.open(ApiMessage(id)) }
    entry<Gateway> { DashboardScreen(links, onBack = backStack::close) }
    entry<GatewaySettings> {
        GatewayScreen(
            onKeys = { backStack.open(ApiKeys) },
            onLog = { backStack.open(SecurityLog) },
            onWebhooks = { backStack.open(Webhooks) },
            onBack = backStack::close,
        )
    }
    entry<ApiKeys> { KeysScreen(onBack = backStack::close) }
    entry<SecurityLog> { SecurityLogScreen(onBack = backStack::close) }
    entry<Webhooks> {
        WebhooksScreen(
            onEdit = { backStack.open(Webhook(it)) },
            onLog = { backStack.open(Deliveries) },
            onBack = backStack::close,
        )
    }
    entry<Webhook> { WebhookScreen(it.id, onBack = backStack::close) }
    entry<Deliveries> { DeliveriesScreen(onBack = backStack::close) }
    entry<Operations> { OperationsScreen(onOpen = { backStack.open(Operation(it)) }, onBack = backStack::close) }
    entry<Operation> { OperationScreen(it.id, onMessage = openMessage, onBack = backStack::close) }
    entry<ApiMessages> { MessagesScreen(it.status, onOpen = openMessage, onBack = backStack::close) }
    entry<ApiMessage> { MessageScreen(it.id, onBack = backStack::close) }
    entry<Sims> { SimsScreen(onBack = backStack::close) }
    entry<ApiDocs> { ApiDocsScreen(onBack = backStack::close) }
    entry<Events> { EventsScreen(onOpen = openMessage, onBack = backStack::close) }
}

/** Goes back to the conversation if it is already open, so that what the user was writing in it is still there. */
private fun NavBackStack<NavKey>.show(destination: NavKey) {
    val open = indexOfLast { it == destination || (it is Conversation && it.id == (destination as? Conversation)?.id) }
    if (open < 0) add(destination) else while (lastIndex > open) removeAt(lastIndex)
}

/** Two quick taps must not open the same screen twice. */
private fun NavBackStack<NavKey>.open(destination: NavKey) {
    if (last() != destination) add(destination)
}

/** The first screen is never closed, even with two quick taps. */
private fun NavBackStack<NavKey>.close() {
    if (size > 1) removeAt(lastIndex)
}
