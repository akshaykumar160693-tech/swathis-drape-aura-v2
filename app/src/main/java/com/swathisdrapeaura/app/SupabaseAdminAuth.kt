package com.swathisdrapeaura.app

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Phone
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import com.swathisdrapeaura.app.data.remote.SupabaseMediaSession
import kotlinx.serialization.json.JsonObject

/**
 * Supabase Auth is the sole identity provider for the app.
 * Admin authorization is checked against the server-controlled media_admins allowlist;
 * the client never writes its own role or trusts user-editable metadata.
 *
 * Admin authentication is phone + password only. Phone linking/confirmation for the
 * existing Admin identity is an operator-managed, server-side migration; the APK never
 * creates an Admin identity or contains a Supabase service-role key.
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
