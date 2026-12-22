package com.swathisdrapeaura.app

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import com.swathisdrapeaura.app.data.remote.SupabaseMediaSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Shared Supabase identity for the app.
 *
 * Admins enter a mobile-number alias and their existing password. A protected
 * Edge Function resolves that alias to the single existing Admin email identity,
 * authenticates through Supabase Email/Password Auth, and returns a normal
 * Supabase session. Phone Auth and SMS delivery are not used.
 */
internal object SupabaseAdminAuth {
    private const val ADMIN_USER_ID = AppSessionRules.ADMIN_USER_ID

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

    /**
     * Authenticates the supplied mobile alias through the server-side login
     * function and imports the returned ordinary Supabase email/password
     * session. The function verifies the phone mapping and exact Admin UUID.
     */
    suspend fun signInWithPassword(phoneE164: String, password: String) {
        require(AdminPhoneAuthRules.isValidIndianE164(phoneE164)) {
            "Enter a valid Indian mobile number."
        }
        require(password.isNotBlank()) { "Enter your Admin password." }

        val (status, response) = postJson(
            endpoint = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/functions/v1/admin-phone-password-login",
            bearerToken = null,
            body = JSONObject()
                .put("phone", phoneE164)
                .put("password", password)
        )
        if (status !in 200..299) {
            val message = response.optString("error")
                .takeIf { it.isNotBlank() }
                ?: "Invalid mobile number or password."
            throw IllegalArgumentException(message)
        }

        val accessToken = response.optString("access_token")
        val refreshToken = response.optString("refresh_token")
        val expiresIn = response.optLong("expires_in", 0L)
        val tokenType = response.optString("token_type", "bearer")
        check(accessToken.isNotBlank() && refreshToken.isNotBlank() && expiresIn > 0L) {
            "The Admin authentication service returned an incomplete session."
        }

        try {
            client.auth.importSession(
                UserSession(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresIn = expiresIn,
                    tokenType = tokenType,
                    user = null
                )
            )
            client.auth.retrieveUserForCurrentSession(updateSession = true)
            requireAdminMembership()
        } catch (failure: Throwable) {
            runCatching { client.auth.signOut() }
            throw failure
        }
    }

    suspend fun isAdminSession(): Boolean = runCatching {
        requireAdminMembership()
    }.isSuccess

    private suspend fun requireAdminMembership() {
        val userId = client.auth.currentSessionOrNull()?.user?.id
        val memberships = if (userId.isNullOrBlank()) emptyList() else {
            client.postgrest.from("media_admins").select(columns = Columns.list("user_id")) {
                filter { eq("user_id", userId) }
            }.decodeList<JsonObject>()
        }
        check(
            userId == ADMIN_USER_ID &&
                AdminPhoneAuthRules.isAllowlistedAdmin(userId, memberships.size)
        ) {
            "This Supabase account is not authorised for Admin access."
        }
    }

    /**
     * One-time setup for the existing email/password Admin identity.
     * The email credentials are used only to prove control of the existing
     * Auth user. The server stores the phone alias on media_admins; it does
     * not modify auth.users.phone, enable Phone Auth, or send SMS/OTP.
     */
    suspend fun migrateExistingAdminPhone(emailAddress: String, emailPassword: String, mobileDigits: String) {
        val phoneE164 = AdminPhoneAuthRules.toIndianE164(mobileDigits)
            ?: throw IllegalArgumentException("Enter a valid 10-digit Indian mobile number.")
        val normalizedEmail = emailAddress.trim()
        require(normalizedEmail.contains("@")) { "Enter the email used by the existing Admin account." }
        require(emailPassword.isNotBlank()) { "Enter the existing Admin email password." }

        val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
        val (loginStatus, loginResponse) = postJson(
            endpoint = "$baseUrl/auth/v1/token?grant_type=password",
            bearerToken = null,
            body = JSONObject()
                .put("email", normalizedEmail)
                .put("password", emailPassword)
        )
        if (loginStatus !in 200..299) {
            throw IllegalArgumentException("The existing Admin email/password could not be verified.")
        }

        val accessToken = loginResponse.optString("access_token")
        val userId = loginResponse.optJSONObject("user")?.optString("id").orEmpty()
        check(accessToken.isNotBlank() && userId == ADMIN_USER_ID) {
            "Use the email credentials for the existing Admin account."
        }

        val (migrationStatus, migrationResponse) = postJson(
            endpoint = "$baseUrl/functions/v1/migrate-admin-phone",
            bearerToken = accessToken,
            body = JSONObject().put("phone", phoneE164)
        )
        if (migrationStatus !in 200..299 || !migrationResponse.optBoolean("success")) {
            val message = migrationResponse.optString("error")
                .takeIf { it.isNotBlank() }
                ?: "Unable to configure mobile login. Please try again."
            throw IllegalStateException(message)
        }
    }

    private suspend fun postJson(
        endpoint: String,
        bearerToken: String?,
        body: JSONObject
    ): Pair<Int, JSONObject> = withContext(Dispatchers.IO) {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
        }

        try {
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(body.toString()) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val response = runCatching { JSONObject(responseText) }.getOrNull() ?: JSONObject()
            status to response
        } finally {
            connection.disconnect()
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
            userId = userId
        )
    }

    /**
     * Clear only the owner's Admin session when the app is explicitly exited
     * or starts as a fresh task. Keep anonymous customer sessions so existing
     * guest bookings remain associated with the same device identity.
     */
    suspend fun clearAdminSessionForAppExit() {
        val currentUserId = client.auth.currentSessionOrNull()?.user?.id
        if (AppSessionRules.shouldClearOnAppExit(currentUserId)) {
            client.auth.signOut()
        }
    }

    suspend fun signOut() {
        client.auth.signOut()
    }
}
