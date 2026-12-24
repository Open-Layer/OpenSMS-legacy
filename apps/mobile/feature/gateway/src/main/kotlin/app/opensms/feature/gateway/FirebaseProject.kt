package app.opensms.feature.gateway

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The project of the user in Firebase. These values are not secrets, because any app that uses Firebase has its own
 * ones inside.
 */
internal data class FirebaseProject(
    val id: String,
    val senderId: String,
    val appId: String,
    val apiKey: String,
)

/** What the file that the user chose has. */
internal sealed interface FirebaseFile {
    data class Valid(
        val project: FirebaseProject,
    ) : FirebaseFile

    /** The project does not have an app with the name of this one. */
    data object OtherApp : FirebaseFile

    /** It is not the `google-services.json` that Firebase gives. */
    data object NotValid : FirebaseFile

    companion object {
        /** The real ones have a few kilobytes. */
        const val MAX_BYTES = 256 * 1024L

        /** @param packageName the name of this app, because the file can have several ones. */
        fun parse(
            text: String,
            packageName: String,
        ): FirebaseFile =
            try {
                val file = Json.parseToJsonElement(text)
                val clients = requireNotNull(file["client"] as? JsonArray)
                val app =
                    clients.find {
                        it["client_info"]["android_client_info"]["package_name"].text() == packageName
                    }
                if (app == null) OtherApp else Valid(read(file["project_info"], app))
            } catch (_: IllegalArgumentException) {
                // It is not JSON, or something is missing.
                NotValid
            }

        private fun read(
            project: JsonElement?,
            app: JsonElement,
        ) = FirebaseProject(
            id = requireNotNull(project["project_id"].text()),
            senderId = requireNotNull(project["project_number"].text()),
            appId = requireNotNull(app["client_info"]["mobilesdk_app_id"].text()),
            apiKey = requireNotNull((app["api_key"] as? JsonArray)?.firstOrNull()["current_key"].text()),
        )

        private operator fun JsonElement?.get(name: String): JsonElement? = (this as? JsonObject)?.get(name)

        private fun JsonElement?.text(): String? =
            (this as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
    }
}
