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
    val email: String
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

    suspend fun signIn(email: String, password: String): SupabaseMediaSession = withContext(Dispatchers.IO) {
        require(email.isNotBlank() && password.isNotBlank()) { "Enter your admin email and password." }
        val body = JSONObject().put("email", email.trim()).put("password", password).toString()
        val json = JSONObject(request("/auth/v1/token?grant_type=password", "POST", body = body))
        val user = json.optJSONObject("user") ?: error("Supabase did not return an authenticated user.")
        SupabaseMediaSession(
            accessToken = json.getString("access_token"),
            userId = user.getString("id"),
            email = user.optString("email", email.trim())
        )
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
        // Remove the Storage object first. Legacy seeded assets have no Storage object.
        asset.storagePath?.let { objectPath ->
            request(
                "/storage/v1/object/${SupabaseMediaConfig.MEDIA_BUCKET}",
                "DELETE",
                bearer = session.accessToken,
                body = JSONObject().put("prefixes", JSONArray().put(objectPath)).toString()
            )
        }
        request(
            "/rest/v1/media_assets?id=eq.${encodeQuery(asset.id)}&collection=eq.${encodeQuery(asset.collection.key)}",
            "DELETE",
            bearer = session.accessToken,
            extraHeaders = mapOf("Prefer" to "return=minimal")
        )
    }

    private fun parseAssets(raw: String): List<MediaAsset> {
        val array = JSONArray(raw)
        return buildList {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val collection = MediaCollection.fromKey(row.optString("collection")) ?: continue
                val storagePath = row.optString("storage_path").takeIf { it.isNotBlank() && it != "null" }
                val sourceUrl = row.optString("source_url").takeIf { it.startsWith("https://") }
                val imageUrl = sourceUrl ?: storagePath?.let { path ->
                    val encoded = path.split("/").joinToString("/") {
                        URLEncoder.encode(it, Charsets.UTF_8.name()).replace("+", "%20")
                    }
                    "$baseUrl/storage/v1/object/public/${SupabaseMediaConfig.MEDIA_BUCKET}/$encoded"
                } ?: continue
                add(
                    MediaAsset(
                        id = row.optString("id"),
                        collection = collection,
                        title = row.optString("title"),
                        downloadUrl = imageUrl,
                        sortOrder = row.optInt("sort_order"),
                        published = row.optBoolean("published"),
                        storagePath = storagePath,
                        sourceUrl = sourceUrl
                    )
                )
            }
        }
    }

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
                val message = runCatching { JSONObject(response).optString("message") }.getOrDefault("")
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
