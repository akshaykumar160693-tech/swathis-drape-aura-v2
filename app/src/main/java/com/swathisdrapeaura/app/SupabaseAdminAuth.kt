package com.swathisdrapeaura.app

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.OtpType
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
        client.auth.signInWith(OTP) {
            phone = phoneE164
            createUser = false
        }
    }

    suspend fun verifyOtp(phoneE164: String, token: String) {
        client.auth.verifyPhoneOtp(
            type = OtpType.Phone.SMS,
            phone = phoneE164,
            token = token
        )
        requireAdminMembership()
    }

    suspend fun signInWithPassword(phoneE164: String, password: String) {
        client.auth.signInWith(Phone) {
            phone = phoneE164
            this.password = password
        }
        requireAdminMembership()
    }

    suspend fun isAdminSession(): Boolean = runCatching {
        requireAdminMembership()
    }.isSuccess

    private suspend fun requireAdminMembership() {
        val userId = client.auth.currentSessionOrNull()?.user?.id
            ?: error("No authenticated Supabase session was created.")
        val memberships = client.postgrest.from("media_admins").select {
            filter { eq("user_id", userId) }
        }.decodeList<JsonObject>()
        check(memberships.isNotEmpty()) {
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
