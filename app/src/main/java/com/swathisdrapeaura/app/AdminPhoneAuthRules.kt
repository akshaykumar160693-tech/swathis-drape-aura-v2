package com.swathisdrapeaura.app

/** Pure Admin login validation and authorization rules shared with unit tests. */
internal object AdminPhoneAuthRules {
    /** Accepts exactly ten ASCII digits for an Indian mobile number and returns E.164. */
    fun toIndianE164(mobileDigits: String): String? {
        if (mobileDigits.length != 10 || mobileDigits.any { it !in '0'..'9' }) return null
        if (mobileDigits.first() !in '6'..'9') return null
        return "+91$mobileDigits"
    }

    fun isValidIndianE164(phone: String): Boolean =
        phone.length == 13 &&
            phone.startsWith("+91") &&
            phone[3] in '6'..'9' &&
            phone.substring(3).all { it in '0'..'9' }

    fun canSubmitLogin(mobileDigits: String, password: String): Boolean =
        toIndianE164(mobileDigits) != null && password.isNotBlank()

    /** First-time migration requires the existing email credentials and target phone. */
    fun canSubmitMigration(mobileDigits: String, email: String, password: String): Boolean =
        toIndianE164(mobileDigits) != null &&
            email.trim().contains("@") &&
            password.isNotBlank()

    /** Admin access requires both a real Auth identity and an allowlist membership row. */
    fun isAllowlistedAdmin(userId: String?, membershipCount: Int): Boolean =
        !userId.isNullOrBlank() && membershipCount > 0
}
