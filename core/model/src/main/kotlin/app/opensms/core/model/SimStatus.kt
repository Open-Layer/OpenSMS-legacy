package app.opensms.core.model

/** Whether a SIM can send now. See docs/adr/0021-sim-selection.md. */
enum class SimStatus {
    AVAILABLE,

    /** It is in the phone, but without signal or with the radio off. */
    NO_SERVICE,

    /** OpenSMS stopped using it because several messages in a row failed. The user decides when to continue. */
    PAUSED,

    /** It is not in the phone anymore, or the user turned it off in Android. */
    ABSENT,
}
