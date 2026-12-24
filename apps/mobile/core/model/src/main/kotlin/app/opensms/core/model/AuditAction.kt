package app.opensms.core.model

/** What the security log records. The database has these names, so they never change. */
enum class AuditAction {
    API_ON,
    API_OFF,
    KEY_CREATED,

    /** The previous value of the key stopped working. */
    KEY_REPLACED,
    KEY_REVOKED,

    /** An address used too many keys that are not valid. */
    ADDRESS_BLOCKED,

    /** The user let the API read all the SMS of the phone. */
    HISTORY_ON,
    HISTORY_OFF,

    /** The user let the API send to short codes and premium numbers. */
    SPECIAL_NUMBERS_ON,
    SPECIAL_NUMBERS_OFF,

    /** The user let the clients use the API through a VPN. */
    VPN_ON,
    VPN_OFF,

    /** Another system can know what happens to the messages. */
    WEBHOOK_CREATED,

    /** Its address, its events, its secret, or whether it works. */
    WEBHOOK_CHANGED,
    WEBHOOK_DELETED,

    /** The user let the clients send requests through a project of Firebase. */
    FIREBASE_ON,
    FIREBASE_OFF,
}
