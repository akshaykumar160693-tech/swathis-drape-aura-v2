package com.swathisdrapeaura.app

/**
 * Guards the guest-to-member upgrade path. Keeping the same Auth UUID is what
 * preserves RLS-owned bookings and payment history during membership creation.
 */
internal object CustomerMemberRegistrationRules {
    fun requireValidName(value: String): String {
        val normalized = value.trim()
        require(normalized.length in 3..60) {
            "Name must contain at least 3 characters and no more than 60."
        }
        return normalized
    }

    fun requireGuestUserId(currentUserId: String?, adminUserId: String): String {
        val userId = currentUserId?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException(
                "A secure guest session is required before membership can be created."
            )
        require(userId != adminUserId) {
            "Admin accounts cannot be converted to customer membership."
        }
        return userId
    }
}
