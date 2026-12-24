package app.opensms.feature.gateway

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Whether the requests can arrive through Firebase. */
internal enum class FirebaseStatus {
    /** Also when the API is off. */
    OFF,
    CONNECTING,
    READY,

    /** The phone does not have the services of Google. */
    NOT_AVAILABLE,

    /** It tries again by itself. */
    FAILED,
}

/**
 * Keeps the phone registered in the project of the user while the API is on.
 *
 * See docs/adr/0027-firebase-requests.md.
 */
@Singleton
class FirebaseLink
    @Inject
    internal constructor(
        private val settings: FirebaseSettings,
        private val gateway: GatewaySettings,
        private val registry: FirebaseRegistry,
    ) {
        private val state = MutableStateFlow(FirebaseStatus.OFF)
        internal val status: StateFlow<FirebaseStatus> = state

        /** Works until it is cancelled. Without a project, it does nothing. */
        suspend fun run() {
            combine(settings.setup, gateway.options) { setup, options ->
                setup.project.takeIf { setup.enabled && options.enabled }
            }.distinctUntilChanged()
                .collectLatest { project -> if (project == null) disconnect() else connect(project) }
        }

        /** The user does not want this project anymore. */
        internal suspend fun forget() {
            settings.update { it.copy(enabled = false) }
            disconnect()
            settings.update { FirebaseSetup() }
        }

        private suspend fun connect(project: FirebaseProject) {
            if (!registry.available()) {
                state.value = FirebaseStatus.NOT_AVAILABLE
                return
            }
            state.value = FirebaseStatus.CONNECTING
            var wait = FIRST_WAIT
            // Google recommends to do it each time that the app starts, because the address can change.
            while (!tryTo("connect") { register(project) }) {
                state.value = FirebaseStatus.FAILED
                delay(wait)
                wait = (wait * 2).coerceAtMost(LONGEST_WAIT)
            }
            state.value = FirebaseStatus.READY
        }

        private suspend fun register(project: FirebaseProject) {
            val address = registry.register(project)
            settings.update { it.copy(address = address) }
        }

        /** Without internet, it tries again the next time that the app starts. Until then, the phone ignores them. */
        private suspend fun disconnect() {
            state.value = FirebaseStatus.OFF
            val setup = settings.read()
            if (setup.project == null || setup.address == null) return
            tryTo("disconnect") {
                registry.unregister(setup.project)
                settings.update { it.copy(address = null) }
            }
        }

        @Suppress("TooGenericExceptionCaught") // The library does not say which ones it has.
        private suspend fun tryTo(
            name: String,
            action: suspend () -> Unit,
        ): Boolean =
            try {
                action()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OpenSMS", "Firebase could not $name: ${e.javaClass.simpleName}")
                false
            }

        private companion object {
            val FIRST_WAIT = 10.seconds
            val LONGEST_WAIT = 10.minutes
        }
    }
