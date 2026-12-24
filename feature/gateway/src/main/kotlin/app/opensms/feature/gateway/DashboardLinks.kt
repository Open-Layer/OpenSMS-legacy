package app.opensms.feature.gateway

/** What the user can open from the dashboard. */
interface DashboardLinks {
    fun openOperations()

    /** @param group the only ones to show, or `null` for all of them. */
    fun openMessages(group: MessageGroup?)

    fun openEvents()

    fun openDocs()
}
