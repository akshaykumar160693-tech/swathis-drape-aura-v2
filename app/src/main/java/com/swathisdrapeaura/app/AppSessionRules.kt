package com.swathisdrapeaura.app

/**
 * Identifies the one existing owner account and defines app-exit session policy.
 *
 * Admin sessions are intentionally short-lived at the app level: a new app
 * launch or an explicit Exit clears the locally persisted Admin session.
 * Anonymous customer sessions are retained so guest booking ownership and
 * customer history remain available on the same device.
 */
internal object AppSessionRules {
    const val ADMIN_USER_ID = "8e7c6697-4829-43a6-82fc-388b3aa15a4c"

    fun shouldClearOnAppExit(userId: String?): Boolean =
        !userId.isNullOrBlank() && userId == ADMIN_USER_ID
}