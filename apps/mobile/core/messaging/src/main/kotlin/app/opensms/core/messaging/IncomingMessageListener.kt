package app.opensms.core.messaging

/** Knows when a message arrives. The interface implements it to notify the user. */
interface IncomingMessageListener {
    /** @param smsId identifier of the message in the message store. It must not fail: the message is already stored. */
    suspend fun onStored(smsId: Long)
}
