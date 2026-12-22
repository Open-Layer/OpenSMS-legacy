package app.opensms

/** Release builds do not request the role until they can store incoming messages. Otherwise they would be lost. */
internal const val SMS_ROLE_SUPPORTED = false
