package com.swathisdrapeaura.app

/** Pure validation and authorization rules shared by Admin phone auth and unit tests. */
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

    fun isValidOtp(token: String): Boolean =
        token.length == 6 && token.all { it in '0'..'9' }

    fun canVerifyOtp(token: String, secondsRemaining: Int): Boolean =
        isValidOtp(token) && secondsRemaining > 0

    /** Admin access requires both a real Auth identity and an allowlist membership row. */
    fun isAllowlistedAdmin(userId: String?, membershipCount: Int): Boolean =
        !userId.isNullOrBlank() && membershipCount > 0

    fun otpDisabledHelp(rawMessage: String): String =
        if (rawMessage.contains("otp_disabled", ignoreCase = true) ||
            rawMessage.contains("signups not allowed for otp", ignoreCase = true)
        ) {
            "This mobile number is not linked to the existing Admin account yet. Use the first-time setup below. Phone Auth, phone confirmations and an SMS provider must be enabled in Supabase."
        } else {
            rawMessage.ifBlank { "Unable to send OTP. Check Supabase Phone Auth and SMS provider settings." }
        }
}
