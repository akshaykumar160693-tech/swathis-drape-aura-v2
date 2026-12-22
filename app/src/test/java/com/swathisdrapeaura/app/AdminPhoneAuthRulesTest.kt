package com.swathisdrapeaura.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminPhoneAuthRulesTest {
    @Test
    fun normalizesValidIndianMobileToE164() {
        assertEquals("+919790924803", AdminPhoneAuthRules.toIndianE164("9790924803"))
        assertEquals("+916123456789", AdminPhoneAuthRules.toIndianE164("6123456789"))
    }

    @Test
    fun rejectsInvalidIndianMobileNumbers() {
        assertEquals(null, AdminPhoneAuthRules.toIndianE164("979092480"))
        assertEquals(null, AdminPhoneAuthRules.toIndianE164("97909248030"))
        assertEquals(null, AdminPhoneAuthRules.toIndianE164("5790924803"))
        assertEquals(null, AdminPhoneAuthRules.toIndianE164("97A0924803"))
        assertEquals(null, AdminPhoneAuthRules.toIndianE164("+919790924803"))
    }

    @Test
    fun validatesIndianE164Numbers() {
        assertTrue(AdminPhoneAuthRules.isValidIndianE164("+919790924803"))
        assertFalse(AdminPhoneAuthRules.isValidIndianE164("9790924803"))
        assertFalse(AdminPhoneAuthRules.isValidIndianE164("+915790924803"))
        assertFalse(AdminPhoneAuthRules.isValidIndianE164("+91979092480"))
    }

    @Test
    fun acceptsOnlySixAsciiOtpDigits() {
        assertTrue(AdminPhoneAuthRules.isValidOtp("123456"))
        assertFalse(AdminPhoneAuthRules.isValidOtp("12345"))
        assertFalse(AdminPhoneAuthRules.isValidOtp("1234567"))
        assertFalse(AdminPhoneAuthRules.isValidOtp("12A456"))
    }

    @Test
    fun otpVerificationRequiresAnUnexpiredWindow() {
        assertTrue(AdminPhoneAuthRules.canVerifyOtp("123456", 1))
        assertFalse(AdminPhoneAuthRules.canVerifyOtp("123456", 0))
        assertFalse(AdminPhoneAuthRules.canVerifyOtp("123456", -1))
        assertFalse(AdminPhoneAuthRules.canVerifyOtp("12345", 120))
    }

    @Test
    fun adminAccessRequiresAnAuthenticatedAllowlistedIdentity() {
        assertTrue(AdminPhoneAuthRules.isAllowlistedAdmin("auth-user-id", 1))
        assertFalse(AdminPhoneAuthRules.isAllowlistedAdmin(null, 1))
        assertFalse(AdminPhoneAuthRules.isAllowlistedAdmin("", 1))
        assertFalse(AdminPhoneAuthRules.isAllowlistedAdmin("auth-user-id", 0))
    }

    @Test
    fun otpDisabledErrorExplainsExistingAccountLinking() {
        val message = AdminPhoneAuthRules.otpDisabledHelp("otp_disabled: Signups not allowed for otp")
        assertTrue(message.contains("not linked to the existing Admin account"))
        assertTrue(message.contains("SMS provider"))
    }
}
