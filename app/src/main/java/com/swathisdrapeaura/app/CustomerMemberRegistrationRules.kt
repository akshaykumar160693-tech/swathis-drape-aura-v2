package com.swathisdrapeaura.app

/**
 * Guards the guest-to-member upgrade path. Keeping the same Auth UUID is what
 * preserves RLS-owned bookings and payment history during membership creation.
 */
internal object CustomerMemberRegistrationRules {
    fun requireGuestUserId(currentUserId: String?, adminUserId: String): String {
        require(!currentUserId.isNullOrBlank()) {
            "A secure guest session is required before membership can be created."
        }
        require(currentUserId != adminUserId) {
            "Admin accounts cannot be converted to customer membership."
        }
        return currentUserId
    }
}
