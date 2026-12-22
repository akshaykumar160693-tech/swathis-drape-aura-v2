package com.swathisdrapeaura.app

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.providers.builtin.Phone
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import com.swathisdrapeaura.app.data.remote.SupabaseMediaSession
import kotlinx.serialization.json.JsonObject

/**
 * Supabase Auth is the sole identity provider for the app.
 * Admin authorization is checked against the server-controlled media_admins allowlist;
 * the client never writes its own role or trusts user-editable metadata.
 */
internal object SupabaseAdminAuth {
    internal val client by lazy {
        require(BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()) {
            "Supabase is not configured. Add SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY to local.properties."
        }
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
        ) {
            install(Auth)
            install(Postgrest)
        }
    }

    suspend fun sendOtp(phoneE164: String) {
        require(AdminPhoneAuthRules.isValidIndianE164(phoneE164)) {
            "Enter a valid Indian mobile number."
        }
        client.auth.signInWith(OTP) {
            phone = phoneE164
            // Never let the Admin login screen create a new Auth identity.
            createUser = false
        }
    }

    suspend fun verifyOtp(phoneE164: String, token: String) {
        require(AdminPhoneAuthRules.isValidIndianE164(phoneE164)) {
            "Enter a valid Indian mobile number."
        }
        require(AdminPhoneAuthRules.isValidOtp(token)) { "Enter the six-digit OTP." }
        client.auth.verifyPhoneOtp(
            type = OtpType.Phone.SMS,
            phone = phoneE164,
            token = token
        )
        requireAdminMembership()
    }

    suspend fun signInWithPassword(phoneE164: String, password: String) {
        require(AdminPhoneAuthRules.isValidIndianE164(phoneE164)) {
            "Enter a valid Indian mobile number."
        }
        require(password.isNotBlank()) { "Enter your Admin password." }
        client.auth.signInWith(Phone) {
            phone = phoneE164
            this.password = password
        }
        requireAdminMembership()
    }

    /**
     * One-time migration for the already-allowlisted Admin account.
     *
     * The Admin first proves control of the existing, confirmed email/password identity.
     * We then require that same Auth UUID to be in media_admins before requesting a
     * phone change. Supabase sends the confirmation OTP to the new number; no user is
     * created and no privileged key is present in the Android app.
     */
    suspend fun beginExistingAdminPhoneLink(emailAddress: String, password: String, phoneE164: String) {
        require(emailAddress.isNotBlank() && emailAddress.contains("@")) {
            "Enter the email address already registered to the Admin account."
        }
        require(password.isNotBlank()) { "Enter the existing Admin password." }
        require(AdminPhoneAuthRules.isValidIndianE164(phoneE164)) {
            "Enter a valid Indian mobile number."
        }

        try {
            client.auth.signInWith(Email) {
                email = emailAddress.trim()
                this.password = password
            }
            // A valid email/password alone is not sufficient: it must be the existing
            // user UUID already approved by the server-controlled Admin allowlist.
            requireAdminMembership()
            client.auth.updateUser {
                phone = phoneE164
            }
        } catch (error: Throwable) {
            runCatching { client.auth.signOut() }
            throw error
        }
    }

    /** Completes the pending phone_change confirmation on the same Auth user. */
    suspend fun verifyExistingAdminPhoneLink(phoneE164: String, token: String) {
        require(AdminPhoneAuthRules.isValidIndianE164(phoneE164)) {
            "Enter a valid Indian mobile number."
        }
        require(AdminPhoneAuthRules.isValidOtp(token)) { "Enter the six-digit OTP." }
        client.auth.verifyPhoneOtp(
            type = OtpType.Phone.PHONE_CHANGE,
            phone = phoneE164,
            token = token
        )
        requireAdminMembership()
    }

    suspend fun isAdminSession(): Boolean = runCatching {
        requireAdminMembership()
    }.isSuccess

    private suspend fun requireAdminMembership() {
        val userId = client.auth.currentSessionOrNull()?.user?.id
        val memberships = if (userId.isNullOrBlank()) emptyList() else {
            client.postgrest.from("media_admins").select {
                filter { eq("user_id", userId) }
            }.decodeList<JsonObject>()
        }
        check(AdminPhoneAuthRules.isAllowlistedAdmin(userId, memberships.size)) {
            "This Supabase account is not authorised for Admin access."
        }
    }

    suspend fun ensureCustomerSession() {
        if (client.auth.currentSessionOrNull() == null) {
            client.auth.signInAnonymously()
        }
    }

    fun mediaSessionOrNull(): SupabaseMediaSession? {
        val session = client.auth.currentSessionOrNull() ?: return null
        val userId = session.user?.id ?: return null
        return SupabaseMediaSession(
            accessToken = session.accessToken,
            userId = userId,
            email = "Admin session"
        )
    }

    suspend fun signOut() {
        client.auth.signOut()
    }
}
