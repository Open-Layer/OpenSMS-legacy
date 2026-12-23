package app.opensms.core.model

/** Why a system did not receive an event. */
enum class DeliveryProblem {
    /** The phone could not reach it. */
    NO_CONNECTION,

    /** It did not answer in time. */
    TIMEOUT,

    /** Android does not trust its certificate. */
    BAD_CERTIFICATE,

    /** The address uses HTTP and is not in the local network. */
    NOT_LOCAL,

    /** It answered with an error or with a redirect. */
    REJECTED,

    /** The phone cannot read the secret of the webhook. The user has to create another one. */
    NO_SECRET,
}
