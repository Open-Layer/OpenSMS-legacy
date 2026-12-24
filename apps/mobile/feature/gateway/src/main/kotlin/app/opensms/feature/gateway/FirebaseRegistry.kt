package app.opensms.feature.gateway

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Tells Google that this phone wants the messages of a project. The tests have another one. */
internal interface FirebaseRegistry {
    /** Whether the phone has the services of Google, which receive the messages. */
    fun available(): Boolean

    /** @return where the project can find this phone. It is the same one after [unregister]. */
    suspend fun register(project: FirebaseProject): String

    /** The next messages do not arrive, and who sends them gets an error. */
    suspend fun unregister(project: FirebaseProject)
}

/** With the library of Google. Only this file and [FirebaseReceiver] know it. */
internal class GoogleRegistry
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : FirebaseRegistry {
        override fun available(): Boolean =
            GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

        override suspend fun register(project: FirebaseProject): String {
            open(project)
            FirebaseMessaging.getInstance().register().await()
            return FirebaseInstallations.getInstance().id.await()
        }

        override suspend fun unregister(project: FirebaseProject) {
            open(project)
            FirebaseMessaging.getInstance().unregister().await()
        }

        /** The project is not in the app, so the library cannot find it by itself. */
        private fun open(project: FirebaseProject) {
            val options =
                FirebaseOptions
                    .Builder()
                    .setProjectId(project.id)
                    .setGcmSenderId(project.senderId)
                    .setApplicationId(project.appId)
                    .setApiKey(project.apiKey)
                    .build()
            val current = FirebaseApp.getApps(context).find { it.name == FirebaseApp.DEFAULT_APP_NAME }
            if (current?.options == options) return
            current?.delete()
            FirebaseApp.initializeApp(context, options)
        }

        private suspend fun <T> Task<T>.await(): T =
            suspendCancellableCoroutine { continuation ->
                addOnSuccessListener { continuation.resume(it) }
                addOnFailureListener { continuation.resumeWithException(it) }
                addOnCanceledListener { continuation.cancel() }
            }
    }
