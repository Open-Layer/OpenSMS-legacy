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
import app.opensms.feature.gateway.AccessScreen
import app.opensms.feature.gateway.ApiDocsScreen
import app.opensms.feature.gateway.ConnectionScreen
import app.opensms.feature.gateway.DashboardLinks
import app.opensms.feature.gateway.DashboardScreen
import app.opensms.feature.gateway.DeliveriesScreen
import app.opensms.feature.gateway.EventsScreen
import app.opensms.feature.gateway.FirebaseScreen
import app.opensms.feature.gateway.GatewayGroup
import app.opensms.feature.gateway.GatewayLinks
import app.opensms.feature.gateway.MessageGroup
import app.opensms.feature.gateway.MessageScreen
import app.opensms.feature.gateway.MessagesScreen
import app.opensms.feature.gateway.OperationScreen
import app.opensms.feature.gateway.OperationsScreen
import app.opensms.feature.gateway.ResumeGateway
import app.opensms.feature.gateway.SecurityLogScreen
import app.opensms.feature.gateway.SendingScreen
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
                        bar = { MainBar(Conversations, backStack::switchTo) },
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
                    SettingsScreen(
                        version = BuildConfig.VERSION_NAME,
                        bar = { MainBar(Settings, backStack::switchTo) },
                        gateway = { GatewayGroup(gatewayLinks(backStack)) },
                    )
                }
                gateway(backStack)
            },
    )
}

private fun gatewayLinks(backStack: NavBackStack<NavKey>) =
    object : GatewayLinks {
        override fun openConnection() = backStack.open(GatewayConnection)

        override fun openAccess() = backStack.open(GatewayAccess)

        override fun openSending() = backStack.open(GatewaySending)

        override fun openWebhooks() = backStack.open(Webhooks)
    }

private fun dashboardLinks(backStack: NavBackStack<NavKey>) =
    object : DashboardLinks {
        override fun openOperations() = backStack.open(Operations)

        override fun openMessages(group: MessageGroup?) = backStack.open(ApiMessages(group))

        override fun openEvents() = backStack.open(Events)

        override fun openDocs() = backStack.open(ApiDocs)
    }

private fun EntryProviderScope<NavKey>.gateway(backStack: NavBackStack<NavKey>) {
    val openMessage = { id: String -> backStack.open(ApiMessage(id)) }
    entry<Gateway> {
        DashboardScreen(dashboardLinks(backStack), bar = { MainBar(Gateway, backStack::switchTo) })
    }
    entry<GatewayConnection> {
        ConnectionScreen(onFirebase = { backStack.open(GatewayFirebase) }, onBack = backStack::close)
    }
    entry<GatewayFirebase> { FirebaseScreen(onBack = backStack::close) }
    entry<GatewayAccess> { AccessScreen(onLog = { backStack.open(SecurityLog) }, onBack = backStack::close) }
    entry<GatewaySending> { SendingScreen(onBack = backStack::close) }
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
    entry<ApiMessages> { MessagesScreen(it.group, onOpen = openMessage, onBack = backStack::close) }
    entry<ApiMessage> { MessageScreen(it.id, onBack = backStack::close) }
    entry<ApiDocs> { ApiDocsScreen(onBack = backStack::close) }
    entry<Events> { EventsScreen(onOpen = openMessage, onBack = backStack::close) }
}

/** Goes back to the conversation if it is already open, so that what the user was writing in it is still there. */
private fun NavBackStack<NavKey>.show(destination: NavKey) {
    val open = indexOfLast { it == destination || (it is Conversation && it.id == (destination as? Conversation)?.id) }
    if (open < 0) add(destination) else while (lastIndex > open) removeAt(lastIndex)
}

/** Goes to one of the main screens. From the others, going back always leads to the first one. */
private fun NavBackStack<NavKey>.switchTo(main: NavKey) {
    if (last() == main) return
    while (size > 1) removeAt(lastIndex)
    if (main != first()) add(main)
}

/** Two quick taps must not open the same screen twice. */
private fun NavBackStack<NavKey>.open(destination: NavKey) {
    if (last() != destination) add(destination)
}

/** The first screen is never closed, even with two quick taps. */
private fun NavBackStack<NavKey>.close() {
    if (size > 1) removeAt(lastIndex)
}
