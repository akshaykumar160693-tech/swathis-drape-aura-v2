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
        assertEquals(null, AdminPhoneAuthRules.toIndianE164(" 9790924803"))
    }

    @Test
    fun validatesIndianE164Numbers() {
        assertTrue(AdminPhoneAuthRules.isValidIndianE164("+919790924803"))
        assertFalse(AdminPhoneAuthRules.isValidIndianE164("9790924803"))
        assertFalse(AdminPhoneAuthRules.isValidIndianE164("+915790924803"))
        assertFalse(AdminPhoneAuthRules.isValidIndianE164("+91979092480"))
        assertFalse(AdminPhoneAuthRules.isValidIndianE164("+919790924803 "))
    }

    @Test
    fun passwordLoginRequiresValidIndianMobileAndNonBlankPassword() {
        assertTrue(AdminPhoneAuthRules.canSubmitLogin("9790924803", "secure-password"))
        assertFalse(AdminPhoneAuthRules.canSubmitLogin("9790924803", ""))
        assertFalse(AdminPhoneAuthRules.canSubmitLogin("9790924803", "   "))
        assertFalse(AdminPhoneAuthRules.canSubmitLogin("5790924803", "secure-password"))
        assertFalse(AdminPhoneAuthRules.canSubmitLogin("979092480", "secure-password"))
    }


    @Test
    fun smsOtpRequiresExactlySixAsciiDigits() {
        assertTrue(AdminPhoneAuthRules.isValidOtp("123456"))
        assertFalse(AdminPhoneAuthRules.isValidOtp("12345"))
        assertFalse(AdminPhoneAuthRules.isValidOtp("1234567"))
        assertFalse(AdminPhoneAuthRules.isValidOtp("12A456"))
        assertFalse(AdminPhoneAuthRules.isValidOtp("１２３４５６"))
    }

    @Test
    fun otpRequestAndVerificationRequireValidIndianMobile() {
        assertTrue(AdminPhoneAuthRules.canRequestOtp("9790924803"))
        assertFalse(AdminPhoneAuthRules.canRequestOtp("5790924803"))
        assertTrue(AdminPhoneAuthRules.canVerifyOtp("9790924803", "123456"))
        assertFalse(AdminPhoneAuthRules.canVerifyOtp("979092480", "123456"))
        assertFalse(AdminPhoneAuthRules.canVerifyOtp("9790924803", "12345"))
    }

    @Test
    fun appExitClearsOnlyTheAdminSession() {
        assertTrue(AppSessionRules.shouldClearOnAppExit(AppSessionRules.ADMIN_USER_ID))
        assertFalse(AppSessionRules.shouldClearOnAppExit(null))
        assertFalse(AppSessionRules.shouldClearOnAppExit(""))
        assertFalse(AppSessionRules.shouldClearOnAppExit("anonymous-customer-user"))
    }

    @Test
    fun adminAccessRequiresAnAuthenticatedAllowlistedIdentity() {
        assertTrue(AdminPhoneAuthRules.isAllowlistedAdmin("auth-user-id", 1))
        assertTrue(AdminPhoneAuthRules.isAllowlistedAdmin("auth-user-id", 3))
        assertFalse(AdminPhoneAuthRules.isAllowlistedAdmin(null, 1))
        assertFalse(AdminPhoneAuthRules.isAllowlistedAdmin("", 1))
        assertFalse(AdminPhoneAuthRules.isAllowlistedAdmin("auth-user-id", 0))
    }

    @Test
    fun membershipRegistrationRequiresANameOfAtLeastThreeCharacters() {
        assertEquals("Swathi Sri", CustomerMemberRegistrationRules.requireValidName("  Swathi Sri  "))
        assertEquals("Amy", CustomerMemberRegistrationRules.requireValidName("Amy"))
    }

    @Test
    fun membershipRegistrationRejectsBlankOrShortNames() {
        listOf("", " ", "A", "AB").forEach { name ->
            try {
                CustomerMemberRegistrationRules.requireValidName(name)
                throw AssertionError("Name '$name' should be rejected.")
            } catch (_: IllegalArgumentException) {
                // Expected.
            }
        }
    }

    @Test
    fun membershipRegistrationRequiresTheExistingGuestIdentity() {
        assertEquals(
            "guest-user-id",
            CustomerMemberRegistrationRules.requireGuestUserId("guest-user-id", AppSessionRules.ADMIN_USER_ID)
        )
    }

    @Test
    fun membershipRegistrationRejectsMissingOrAdminIdentity() {
        try {
            CustomerMemberRegistrationRules.requireGuestUserId(null, AppSessionRules.ADMIN_USER_ID)
            throw AssertionError("Missing guest identity should fail.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        try {
            CustomerMemberRegistrationRules.requireGuestUserId(
                AppSessionRules.ADMIN_USER_ID,
                AppSessionRules.ADMIN_USER_ID
            )
            throw AssertionError("Admin identity should not be convertible.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }

}
