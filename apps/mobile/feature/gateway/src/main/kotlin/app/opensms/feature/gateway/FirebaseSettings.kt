package app.opensms.feature.gateway

import app.opensms.core.data.AuditLog
import app.opensms.core.data.SettingsStore
import app.opensms.core.model.AuditAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** @property problem why it was rejected, or `null` if the phone accepted it. */
internal data class FirebaseResult(
    val receivedAt: Long,
    val problem: String?,
)

/**
 * What the app knows of the project of the user.
 *
 * @property enabled whether the user turned it on.
 * @property address where the project can find this phone, or `null` if Google did not give it yet.
 * @property last the last request that arrived.
 */
internal data class FirebaseSetup(
    val enabled: Boolean = false,
    val project: FirebaseProject? = null,
    val address: String? = null,
    val last: FirebaseResult? = null,
)

@Singleton
internal class FirebaseSettings
    @Inject
    constructor(
        private val store: SettingsStore,
        private val audit: AuditLog,
        private val clock: Clock,
    ) {
        private val mutex = Mutex()

        val setup: Flow<FirebaseSetup> = store.all.map(::read).distinctUntilChanged()

        suspend fun read(): FirebaseSetup = setup.first()

        suspend fun update(change: (FirebaseSetup) -> FirebaseSetup) =
            mutex.withLock {
                val previous = read()
                val setup = change(previous)
                require(!setup.enabled || setup.project != null) { "There is no project" }
                store.save(setup.toSettings())
                if (setup.enabled != previous.enabled) {
                    val action = if (setup.enabled) AuditAction.FIREBASE_ON else AuditAction.FIREBASE_OFF
                    audit.add(action, clock.millis(), (setup.project ?: previous.project)?.id)
                }
            }

        /** @param problem why the phone rejected the request that arrived now, if it did. */
        suspend fun record(problem: String?) = update { it.copy(last = FirebaseResult(clock.millis(), problem)) }

        private fun FirebaseSetup.toSettings() =
            mapOf(
                ENABLED to enabled.toString(),
                PROJECT to project?.id,
                SENDER to project?.senderId,
                APP to project?.appId,
                API_KEY to project?.apiKey,
                ADDRESS to address,
                LAST_AT to last?.receivedAt?.toString(),
                LAST_PROBLEM to last?.problem,
            ).mapValues { it.value.orEmpty() }

        private fun read(all: Map<String, String>): FirebaseSetup {
            fun value(name: String) = all[name]?.takeIf { it.isNotEmpty() }
            return FirebaseSetup(
                enabled = all[ENABLED].toBoolean(),
                project =
                    value(PROJECT)?.let {
                        FirebaseProject(it, value(SENDER).orEmpty(), value(APP).orEmpty(), value(API_KEY).orEmpty())
                    },
                address = value(ADDRESS),
                last = value(LAST_AT)?.toLongOrNull()?.let { FirebaseResult(it, value(LAST_PROBLEM)) },
            )
        }

        private companion object {
            const val ENABLED = "firebase_enabled"
            const val PROJECT = "firebase_project"
            const val SENDER = "firebase_sender"
            const val APP = "firebase_app"
            const val API_KEY = "firebase_api_key"
            const val ADDRESS = "firebase_address"
            const val LAST_AT = "firebase_last_at"
            const val LAST_PROBLEM = "firebase_last_problem"
        }
    }
