package com.swathisdrapeaura.app

/**
 * Selects how membership registration establishes a durable Auth identity.
 *
 * A valid anonymous guest session is upgraded in place, preserving its UUID
 * and therefore its RLS-owned bookings/payments. When no session exists (for
 * example, anonymous sign-ins are disabled), registration creates a new member.
 */
internal object CustomerMemberRegistrationRules {
    enum class IdentityMode {
        CREATE_NEW_MEMBER,
        UPGRADE_GUEST
    }

    fun mode(currentUserId: String?, adminUserId: String): IdentityMode {
        require(currentUserId != adminUserId) {
            "Admin accounts cannot be converted to customer membership."
        }
        return if (currentUserId.isNullOrBlank()) {
            IdentityMode.CREATE_NEW_MEMBER
        } else {
            IdentityMode.UPGRADE_GUEST
        }
    }

    fun expectedUserId(
        mode: IdentityMode,
        guestUserId: String?,
        createdUserId: String?
    ): String = when (mode) {
        IdentityMode.CREATE_NEW_MEMBER -> createdUserId
            ?.takeIf { it.isNotBlank() }
            ?: error("The membership service did not return the new customer ID.")
        IdentityMode.UPGRADE_GUEST -> guestUserId
            ?.takeIf { it.isNotBlank() }
            ?: error("The original guest identity could not be verified.")
    }
}
