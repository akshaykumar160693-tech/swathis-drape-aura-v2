package com.swathisdrapeaura.app.data.remote

import com.swathisdrapeaura.app.domain.model.MediaAsset
import com.swathisdrapeaura.app.domain.model.MediaCollection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class SupabaseMediaSession(
    val accessToken: String,
    val userId: String,
    val email: String,
    val refreshToken: String,
    val expiresAtEpochSeconds: Long
)

/**
 * Supabase REST client intentionally uses only the public publishable key.
 * Admin mutations require a Supabase Auth access token and are independently
 * authorized by Postgres and Storage RLS policies.
 */
object SupabaseMediaRepository {
    private val baseUrl get() = SupabaseMediaConfig.PROJECT_URL.trimEnd('/')
    private val apiKey get() = SupabaseMediaConfig.PUBLISHABLE_KEY

    suspend fun loadPublishedAssets(): List<MediaAsset> = withContext(Dispatchers.IO) {
        val query = "select=id,collection,title,storage_path,source_url,sort_order,published" +
            "&published=eq.true&order=collection.asc,sort_order.asc,created_at.asc"
        parseAssets(request("/rest/v1/media_assets?$query", "GET"))
    }

    suspend fun requestPhoneOtp(mobile: String) = withContext(Dispatchers.IO) {
        val phone = normalizeIndianMobileNumber(mobile)
        val body = JSONObject().put("phone", phone).put("create_user", false).toString()
        request("/auth/v1/otp", "POST", body = body)
        Unit
    }

    suspend fun verifyPhoneOtp(mobile: String, code: String): SupabaseMediaSession = withContext(Dispatchers.IO) {
        val phone = normalizeIndianMobileNumber(mobile)
        val normalizedCode = code.trim()
        require(normalizedCode.length == 6 && normalizedCode.all(Char::isDigit)) {
            "Enter the six-digit SMS verification code."
        }
        val body = JSONObject().put("phone", phone).put("token", normalizedCode).put("type", "sms").toString()
        val response = JSONObject(request("/auth/v1/verify", "POST", body = body))
        sessionFromAuthResponse(response, phone)
    }

    suspend fun signInWithPhonePassword(mobile: String, password: String): SupabaseMediaSession = withContext(Dispatchers.IO) {
        val phone = normalizeIndianMobileNumber(mobile)
        require(password.isNotBlank()) { "Enter the Admin password." }
        val body = JSONObject().put("phone", phone).put("password", password).toString()
        val response = JSONObject(request("/auth/v1/token?grant_type=password", "POST", body = body))
        sessionFromAuthResponse(response, phone)
    }

    private fun normalizeIndianMobileNumber(input: String): String {
        val digits = input.filter(Char::isDigit)
        require(digits.length == 10) { "Enter a valid 10-digit mobile number." }
        return "+91$digits"
    }

    suspend fun refreshSessionIfNeeded(session: SupabaseMediaSession): SupabaseMediaSession = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis() / 1000
        if (session.expiresAtEpochSeconds > now + 120) return@withContext session
        require(session.refreshToken.isNotBlank()) {
            "Your Admin session has expired. Sign in again with SMS OTP or your password."
        }
        val body = JSONObject().put("refresh_token", session.refreshToken).toString()
        val response = JSONObject(request("/auth/v1/token?grant_type=refresh_token", "POST", body = body))
        val user = response.optJSONObject("user")
        SupabaseMediaSession(
            accessToken = response.getString("access_token"),
            userId = user?.optString("id")?.takeIf { it.isNotBlank() } ?: session.userId,
            email = user?.optString("email")?.takeIf { it.isNotBlank() } ?: session.email,
            refreshToken = response.optString("refresh_token").ifBlank { session.refreshToken },
            expiresAtEpochSeconds = response.optLong("expires_at").takeIf { it > 0 }
                ?: now + response.optLong("expires_in", 3600)
        )
    }

    suspend fun signOut(session: SupabaseMediaSession) = withContext(Dispatchers.IO) {
        request("/auth/v1/logout", "POST", bearer = session.accessToken)
        Unit
    }

    suspend fun isMediaAdmin(session: SupabaseMediaSession): Boolean = withContext(Dispatchers.IO) {
        val query = "select=user_id&user_id=eq.${encodeQuery(session.userId)}&limit=1"
        JSONArray(request("/rest/v1/media_admins?$query", "GET", bearer = session.accessToken)).length() == 1
    }

    suspend fun loadAdminAssets(session: SupabaseMediaSession): List<MediaAsset> = withContext(Dispatchers.IO) {
        val query = "select=id,collection,title,storage_path,source_url,sort_order,published" +
            "&order=collection.asc,sort_order.asc,created_at.asc"
        parseAssets(request("/rest/v1/media_assets?$query", "GET", bearer = session.accessToken))
    }

    suspend fun uploadImage(
        session: SupabaseMediaSession,
        collection: MediaCollection,
        title: String,
        sortOrder: Int,
        bytes: ByteArray,
        mimeType: String,
        extension: String
    ): MediaAsset = withContext(Dispatchers.IO) {
        require(bytes.isNotEmpty()) { "The selected image is empty." }
        require(bytes.size <= 8 * 1024 * 1024) { "Choose an image smaller than 8 MB." }
        require(mimeType in setOf("image/jpeg", "image/png", "image/webp")) {
            "Choose a JPG, PNG or WebP image."
        }
        val objectPath = "${collection.key}/${UUID.randomUUID()}.$extension"
        val encodedPath = objectPath.split("/").joinToString("/") {
            URLEncoder.encode(it, Charsets.UTF_8.name()).replace("+", "%20")
        }
        requestBytes(
            path = "/storage/v1/object/${SupabaseMediaConfig.MEDIA_BUCKET}/$encodedPath",
            method = "POST",
            bearer = session.accessToken,
            bytes = bytes,
            contentType = mimeType,
            extraHeaders = mapOf("x-upsert" to "false")
        )
        try {
            val record = JSONObject()
                .put("collection", collection.key)
                .put("title", title.trim().ifBlank { "Untitled ${collection.displayName}" })
                .put("storage_path", objectPath)
                .put("source_url", JSONObject.NULL)
                .put("sort_order", sortOrder)
                .put("published", true)
            val response = request(
                "/rest/v1/media_assets",
                "POST",
                bearer = session.accessToken,
                body = record.toString(),
                extraHeaders = mapOf("Prefer" to "return=representation")
            )
            parseAssets(response).firstOrNull() ?: error("Image uploaded, but its media record was not returned.")
        } catch (error: Throwable) {
            runCatching {
                request(
                    "/storage/v1/object/${SupabaseMediaConfig.MEDIA_BUCKET}",
                    "DELETE",
                    bearer = session.accessToken,
                    body = JSONObject().put("prefixes", JSONArray().put(objectPath)).toString()
                )
            }
            throw error
        }
    }

    suspend fun setPublished(session: SupabaseMediaSession, asset: MediaAsset, published: Boolean) =
        withContext(Dispatchers.IO) {
            request(
                "/rest/v1/media_assets?id=eq.${encodeQuery(asset.id)}&collection=eq.${encodeQuery(asset.collection.key)}",
                "PATCH",
                bearer = session.accessToken,
                body = JSONObject().put("published", published).toString(),
                extraHeaders = mapOf("Prefer" to "return=minimal")
            )
        }

    suspend fun updateSortOrder(session: SupabaseMediaSession, asset: MediaAsset, sortOrder: Int) =
        withContext(Dispatchers.IO) {
            request(
                "/rest/v1/media_assets?id=eq.${encodeQuery(asset.id)}&collection=eq.${encodeQuery(asset.collection.key)}",
                "PATCH",
                bearer = session.accessToken,
                body = JSONObject().put("sort_order", sortOrder).toString(),
                extraHeaders = mapOf("Prefer" to "return=minimal")
            )
        }

    suspend fun deleteAsset(session: SupabaseMediaSession, asset: MediaAsset) = withContext(Dispatchers.IO) {
        // A Storage object can be shared by records in more than one collection
        // (for example, the same photo can appear in Gallery and Services).
        // Delete this metadata reference first, then remove the object only when
        // no other media record points to it.
        request(
            "/rest/v1/media_assets?id=eq.${encodeQuery(asset.id)}&collection=eq.${encodeQuery(asset.collection.key)}",
            "DELETE",
            bearer = session.accessToken,
            extraHeaders = mapOf("Prefer" to "return=minimal")
        )

        asset.storagePath?.let { objectPath ->
            val query = "select=id&storage_path=eq.${encodeQuery(objectPath)}&limit=1"
            val remainingReferences = JSONArray(
                request("/rest/v1/media_assets?$query", "GET", bearer = session.accessToken)
            )
            if (remainingReferences.length() == 0) {
                request(
                    "/storage/v1/object/${SupabaseMediaConfig.MEDIA_BUCKET}",
                    "DELETE",
                    bearer = session.accessToken,
                    body = JSONObject().put("prefixes", JSONArray().put(objectPath)).toString()
                )
            }
        }
    }

    private fun sessionFromAuthResponse(response: JSONObject, fallbackEmail: String): SupabaseMediaSession {
        val user = response.optJSONObject("user") ?: error("Supabase did not return an authenticated user.")
        val now = System.currentTimeMillis() / 1000
        return SupabaseMediaSession(
            accessToken = response.getString("access_token"),
            userId = user.getString("id"),
            email = user.optString("email", fallbackEmail),
            refreshToken = response.optString("refresh_token"),
            expiresAtEpochSeconds = response.optLong("expires_at").takeIf { it > 0 }
                ?: now + response.optLong("expires_in", 3600)
        )
    }

    private fun parseAssets(raw: String): List<MediaAsset> =
        SupabaseMediaAssetParser.parse(raw, baseUrl, SupabaseMediaConfig.MEDIA_BUCKET)

    private fun encodeQuery(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun request(
        path: String,
        method: String,
        bearer: String = apiKey,
        body: String? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val connection = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12000
            readTimeout = 20000
            setRequestProperty("apikey", apiKey)
            setRequestProperty("Authorization", "Bearer $bearer")
            setRequestProperty("Accept", "application/json")
            extraHeaders.forEach { (name, value) -> setRequestProperty(name, value) }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        return try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching {
                    val errorJson = JSONObject(response)
                    listOf("message", "msg", "error_description", "error")
                        .firstNotNullOfOrNull { key ->
                            errorJson.optString(key).takeIf { it.isNotBlank() && it != "null" }
                        }
                }.getOrNull().orEmpty()
                error(message.ifBlank { "Supabase request failed (HTTP $code)." })
            }
            response
        } finally {
            connection.disconnect()
        }
    }

    private fun requestBytes(
        path: String,
        method: String,
        bearer: String,
        bytes: ByteArray,
        contentType: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val connection = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("apikey", apiKey)
            setRequestProperty("Authorization", "Bearer $bearer")
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("x-upsert", "false")
            extraHeaders.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        return try {
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching { JSONObject(response).optString("message") }.getOrDefault("")
                error(message.ifBlank { "Image upload failed (HTTP $code)." })
            }
            response
        } finally {
            connection.disconnect()
        }
    }
}
