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
    fun membershipRegistrationCreatesNewIdentityWhenNoGuestSessionExists() {
        assertEquals(
            CustomerMemberRegistrationRules.IdentityMode.CREATE_NEW_MEMBER,
            CustomerMemberRegistrationRules.mode(null, AppSessionRules.ADMIN_USER_ID)
        )
        assertEquals(
            CustomerMemberRegistrationRules.IdentityMode.CREATE_NEW_MEMBER,
            CustomerMemberRegistrationRules.mode("", AppSessionRules.ADMIN_USER_ID)
        )
        assertEquals(
            "new-member-id",
            CustomerMemberRegistrationRules.expectedUserId(
                CustomerMemberRegistrationRules.IdentityMode.CREATE_NEW_MEMBER,
                null,
                "new-member-id"
            )
        )
    }

    @Test
    fun membershipRegistrationPreservesExistingGuestIdentity() {
        assertEquals(
            CustomerMemberRegistrationRules.IdentityMode.UPGRADE_GUEST,
            CustomerMemberRegistrationRules.mode("guest-user-id", AppSessionRules.ADMIN_USER_ID)
        )
        assertEquals(
            "guest-user-id",
            CustomerMemberRegistrationRules.expectedUserId(
                CustomerMemberRegistrationRules.IdentityMode.UPGRADE_GUEST,
                "guest-user-id",
                "unexpected-server-id"
            )
        )
    }

    @Test
    fun membershipRegistrationRejectsAdminAndMissingIdentity() {
        try {
            CustomerMemberRegistrationRules.mode(AppSessionRules.ADMIN_USER_ID, AppSessionRules.ADMIN_USER_ID)
            throw AssertionError("Admin identity should not be convertible.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        try {
            CustomerMemberRegistrationRules.expectedUserId(
                CustomerMemberRegistrationRules.IdentityMode.CREATE_NEW_MEMBER,
                null,
                null
            )
            throw AssertionError("A missing server user ID should fail.")
        } catch (_: IllegalStateException) {
            // Expected.
        }
    }

}
