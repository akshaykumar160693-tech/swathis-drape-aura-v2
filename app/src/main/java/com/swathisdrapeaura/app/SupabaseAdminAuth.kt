package com.swathisdrapeaura.app

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import com.swathisdrapeaura.app.data.remote.SupabaseMediaSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Shared Supabase identity for the app.
 *
 * Admins can authenticate through either the registered phone's Supabase SMS
 * OTP flow or the existing mobile-alias/password Edge Function. Both paths
 * import a normal Supabase session and enforce the same Admin UUID allowlist.
 * Customer membership registration and sign-in remain separate flows.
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
        awaitStableSessionStatus()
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

        importAdminSession(response)
    }

    /**
     * Requests a one-time SMS code for the existing, allowlisted Admin identity.
     * Account creation is explicitly disabled so an arbitrary mobile number
     * cannot create a new Admin Auth identity.
     */
    suspend fun requestPhoneOtp(phoneE164: String) {
        awaitStableSessionStatus()
        require(AdminPhoneAuthRules.isValidIndianE164(phoneE164)) {
            "Enter a valid 10-digit Indian Admin mobile number."
        }
        val (status, response) = postJson(
            endpoint = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/otp",
            bearerToken = null,
            body = JSONObject()
                .put("phone", phoneE164)
                .put("create_user", false)
        )
        if (status !in 200..299) {
            throw IllegalArgumentException(
                response.optString("msg").takeIf { it.isNotBlank() }
                    ?: response.optString("error_description").takeIf { it.isNotBlank() }
                    ?: "Unable to send the SMS code. Check the Admin phone and Supabase SMS configuration."
            )
        }
    }

    /** Verifies the SMS code, imports the returned session, and enforces Admin allowlisting. */
    suspend fun verifyPhoneOtp(phoneE164: String, code: String) {
        awaitStableSessionStatus()
        require(AdminPhoneAuthRules.isValidIndianE164(phoneE164)) {
            "Enter a valid 10-digit Indian Admin mobile number."
        }
        require(AdminPhoneAuthRules.isValidOtp(code)) {
            "Enter the six-digit SMS verification code."
        }
        val (status, response) = postJson(
            endpoint = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/verify",
            bearerToken = null,
            body = JSONObject()
                .put("phone", phoneE164)
                .put("token", code.trim())
                .put("type", "sms")
        )
        if (status !in 200..299) {
            throw IllegalArgumentException(
                response.optString("msg").takeIf { it.isNotBlank() }
                    ?: response.optString("error_description").takeIf { it.isNotBlank() }
                    ?: "The SMS code is invalid or has expired. Request a new code and try again."
            )
        }
        importAdminSession(response)
    }

    private suspend fun importAdminSession(response: JSONObject) {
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

    suspend fun registerCustomerMember(
        phoneE164: String,
        password: String,
        fullName: String,
        ageYears: Int?,
        sex: String?,
        heightCm: Double?
    ) {
        require(AdminPhoneAuthRules.isValidIndianE164(phoneE164)) { "Enter a valid 10-digit mobile number." }
        require(password.length >= 8) { "Use a password with at least 8 characters." }
        val normalizedName = CustomerMemberRegistrationRules.requireValidName(fullName)
        // Upgrade the current anonymous Auth identity instead of creating a
        // second account. This preserves the same UUID used by existing bookings
        // and payment rows, which remain visible through the customer's RLS policies.
        awaitStableSessionStatus()
        try {
            ensureCustomerSession()
        } catch (failure: Throwable) {
            val errorText = generateSequence(failure) { it.cause }
                .joinToString(" ") { it.message.orEmpty() }
            if ("anonymous_provider_disabled" in errorText) {
                throw IllegalStateException(
                    "Customer guest sign-in is disabled in Supabase. Enable Authentication → Sign-In Providers → Anonymous Sign-Ins, then try again."
                )
            }
            throw failure
        }
        val guestSession = client.auth.currentSessionOrNull()
            ?: error("A secure guest session could not be created. Please try again.")
        val guestUserId = CustomerMemberRegistrationRules.requireGuestUserId(
            guestSession.user?.id,
            ADMIN_USER_ID
        )

        val (status, response) = postJson(
            endpoint = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/functions/v1/customer-member-register",
            bearerToken = guestSession.accessToken,
            body = JSONObject()
                .put("phone", phoneE164)
                .put("password", password)
                .put("fullName", normalizedName)
                .put("ageYears", ageYears)
                .put("sex", sex)
                .put("heightCm", heightCm)
        )
        if (status !in 200..299) {
            throw IllegalArgumentException(
                response.optString("error").takeIf { it.isNotBlank() }
                    ?: "Unable to register your membership."
            )
        }
        importCustomerSession(response, guestUserId)
    }

    suspend fun signInCustomerMember(phoneE164: String, password: String) {
        awaitStableSessionStatus()
        require(AdminPhoneAuthRules.isValidIndianE164(phoneE164)) { "Enter a valid 10-digit mobile number." }
        require(password.isNotBlank()) { "Enter your password." }
        val (status, response) = postJson(
            endpoint = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/functions/v1/customer-member-password-login",
            bearerToken = null,
            body = JSONObject()
                .put("phone", phoneE164)
                .put("password", password)
        )
        if (status !in 200..299) {
            throw IllegalArgumentException(
                response.optString("error").takeIf { it.isNotBlank() }
                    ?: "Invalid mobile number or password."
            )
        }
        importCustomerSession(response, response.optString("user_id").takeIf { it.isNotBlank() })
    }

    private suspend fun importCustomerSession(response: JSONObject, expectedUserId: String?) {
        val accessToken = response.optString("access_token")
        val refreshToken = response.optString("refresh_token")
        val expiresIn = response.optLong("expires_in", 0L)
        val tokenType = response.optString("token_type", "bearer")
        check(accessToken.isNotBlank() && refreshToken.isNotBlank() && expiresIn > 0L) {
            "The membership service returned an incomplete session."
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
            val activeUserId = client.auth.currentSessionOrNull()?.user?.id
            check(!activeUserId.isNullOrBlank()) { "Unable to verify the customer session." }
            if (!expectedUserId.isNullOrBlank()) {
                check(activeUserId == expectedUserId) { "The returned customer account did not match this login." }
            }
            check(activeUserId != ADMIN_USER_ID) { "Admin credentials cannot be used as a customer account." }
        } catch (failure: Throwable) {
            runCatching { client.auth.signOut() }
            throw failure
        }
    }

    suspend fun isAdminSession(): Boolean = runCatching {
        awaitStableSessionStatus()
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

    /**
     * Wait until the Auth plugin has restored its persisted session (or confirmed
     * that there is none) before reading or replacing it. On Android the SDK can
     * emit Initializing again when the app returns from the background.
     */
    private suspend fun awaitStableSessionStatus(): SessionStatus = withTimeout(30_000L) {
        client.auth.sessionStatus.first { status ->
            status !is SessionStatus.Initializing && status !is SessionStatus.RefreshFailure
        }
    }

    suspend fun ensureCustomerSession() {
        val status = awaitStableSessionStatus()
        if (status is SessionStatus.NotAuthenticated) {
            client.auth.signInAnonymously()
            val signedInStatus = awaitStableSessionStatus()
            check(signedInStatus is SessionStatus.Authenticated) {
                "Unable to create a secure guest session. Please check your connection and try again."
            }
        }
        check(!client.auth.currentSessionOrNull()?.user?.id.isNullOrBlank()) {
            "Your customer session is still initializing. Please try again."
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
        awaitStableSessionStatus()
        val currentUserId = client.auth.currentSessionOrNull()?.user?.id
        if (AppSessionRules.shouldClearOnAppExit(currentUserId)) {
            client.auth.signOut()
        }
    }

    suspend fun signOut() {
        // Sign-out is triggered only from an authenticated screen. Do not wait for
        // session restoration here; the caller clears its UI immediately and starts
        // anonymous guest-session restoration after this local sign-out completes.
        client.auth.signOut()
    }
}
