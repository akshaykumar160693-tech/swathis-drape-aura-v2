package com.swathisdrapeaura.app

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Phone
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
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

    /**
     * One-time migration for the already-confirmed email Admin identity.
     * The Edge Function validates this exact Auth user and allowlist membership,
     * then attaches and confirms the supplied phone using Auth Admin server-side.
     * The existing password is not changed and no SMS/OTP is sent.
     */
    suspend fun migrateExistingAdminPhone(emailAddress: String, emailPassword: String, mobileDigits: String) {
        val phoneE164 = AdminPhoneAuthRules.toIndianE164(mobileDigits)
            ?: throw IllegalArgumentException("Enter a valid 10-digit Indian mobile number.")
        require(emailAddress.trim().contains("@")) { "Enter the email used by the existing Admin account." }
        require(emailPassword.isNotBlank()) { "Enter the existing Admin email password." }

        client.auth.signInWith(Email) {
            email = emailAddress.trim()
            password = emailPassword
        }

        try {
            requireAdminMembership()
            val accessToken = client.auth.currentSessionOrNull()?.accessToken
                ?: error("The existing Admin sign-in did not return a session.")

            withContext(Dispatchers.IO) {
                val endpoint = BuildConfig.SUPABASE_URL.trimEnd('/') + "/functions/v1/migrate-admin-phone"
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    doOutput = true
                    setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                    setRequestProperty("Authorization", "Bearer $accessToken")
                    setRequestProperty("Content-Type", "application/json")
                }

                try {
                    connection.outputStream.bufferedWriter(Charsets.UTF_8).use {
                        it.write(JSONObject().put("phone", phoneE164).toString())
                    }
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    val response = runCatching { JSONObject(responseText) }.getOrNull()
                    if (status !in 200..299 || response?.optBoolean("success") != true) {
                        val message = response?.optString("error")?.takeIf { it.isNotBlank() }
                            ?: "Unable to configure phone login. Please try again."
                        throw IllegalStateException(message)
                    }
                } finally {
                    connection.disconnect()
                }
            }
        } finally {
            runCatching { client.auth.signOut() }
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
