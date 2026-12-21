package com.swathisdrapeaura.app

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.gotrue.GoTrue
import io.github.jan.supabase.gotrue.OtpType
import io.github.jan.supabase.gotrue.providers.builtin.Phone
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.json.JsonObject

/**
 * Supabase Auth is the sole identity provider for the app.
 * Admin authorization is checked against the server-controlled media_admins allowlist;
 * the client never writes its own role or trusts user-editable metadata.
 */
internal object SupabaseAdminAuth {
    private val client by lazy {
        require(BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()) {
            "Supabase is not configured. Add SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY to local.properties."
        }
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
        ) {
            install(GoTrue)
            install(Postgrest)
        }
    }

    suspend fun sendOtp(phoneE164: String) {
        client.gotrue.sendOtpTo(Phone) {
            phoneNumber = phoneE164
        }
    }

    suspend fun verifyOtp(phoneE164: String, token: String) {
        client.gotrue.verifyPhoneOtp(
            type = OtpType.Phone.SMS,
            phoneNumber = phoneE164,
            token = token
        )
        requireAdminMembership()
    }

    suspend fun signInWithPassword(phoneE164: String, password: String) {
        client.gotrue.loginWith(Phone) {
            phoneNumber = phoneE164
            this.password = password
        }
        requireAdminMembership()
    }

    suspend fun isAdminSession(): Boolean = runCatching {
        requireAdminMembership()
    }.isSuccess

    private suspend fun requireAdminMembership() {
        val userId = client.gotrue.currentSessionOrNull()?.user?.id
            ?: error("No authenticated Supabase session was created.")
        val memberships = client.postgrest.from("media_admins").select {
            filter { eq("user_id", userId) }
        }.decodeList<JsonObject>()
        check(memberships.isNotEmpty()) {
            "This Supabase account is not authorised for Admin access."
        }
    }

    suspend fun signOut() {
        client.gotrue.logout()
    }
}
