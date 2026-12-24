package app.opensms.feature.gateway

import app.opensms.core.model.MessageStatus

/** What the user can open from the dashboard. */
interface DashboardLinks {
    fun openSettings()

    fun openOperations()

    /** @param status the only one to show, or `null` for all of them. */
    fun openMessages(status: MessageStatus?)

    fun openEvents()

    fun openSims()

    fun openDocs()
}
