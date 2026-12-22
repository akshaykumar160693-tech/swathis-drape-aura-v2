package com.swathisdrapeaura.app.data.remote

import com.swathisdrapeaura.app.BuildConfig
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
    val userId: String
)

/**
 * Supabase REST client intentionally uses only the public publishable key.
 * Admin mutations require a Supabase Auth access token and are independently
 * authorized by Postgres and Storage RLS policies.
 */
object SupabaseMediaRepository {
    private val baseUrl get() = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val apiKey get() = BuildConfig.SUPABASE_PUBLISHABLE_KEY

    suspend fun loadPublishedAssets(): List<MediaAsset> = withContext(Dispatchers.IO) {
        val query = "select=id,collection,title,storage_path,source_url,sort_order,published" +
            "&published=eq.true&order=collection.asc,sort_order.asc,created_at.asc"
        parseAssets(request("/rest/v1/media_assets?$query", "GET"))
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
            val saved = parseAssets(response).firstOrNull()
                ?: error("Image uploaded, but its media record was not returned.")
            PublishedMediaRepository.invalidateCache()
            saved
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
            val response = request(
                "/rest/v1/media_assets?id=eq.${encodeQuery(asset.id)}&collection=eq.${encodeQuery(asset.collection.key)}",
                "PATCH",
                bearer = session.accessToken,
                body = JSONObject().put("published", published).toString(),
                extraHeaders = mapOf("Prefer" to "return=representation")
            )
            val rows = JSONArray(response)
            check(rows.length() == 1) {
                "The image was not updated. Verify Admin access and refresh the media list."
            }
            val saved = rows.getJSONObject(0)
            check(
                saved.optString("id") == asset.id &&
                    saved.optString("collection") == asset.collection.key &&
                    saved.optBoolean("published", !published) == published
            ) {
                "Supabase did not confirm the requested visibility change. Refresh the collection and try again."
            }
            PublishedMediaRepository.invalidateCache()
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

    /**
     * Reorders every asset in one collection in a single database transaction.
     * The server verifies the Admin allowlist and rejects stale/incomplete lists.
     */
    suspend fun reorderCollection(
        session: SupabaseMediaSession,
        collection: MediaCollection,
        orderedAssetIds: List<String>
    ) = withContext(Dispatchers.IO) {
        require(orderedAssetIds.distinct().size == orderedAssetIds.size) {
            "The media order contains duplicate assets. Refresh and try again."
        }
        val response = request(
            "/rest/v1/rpc/admin_reorder_media_collection",
            "POST",
            bearer = session.accessToken,
            body = JSONObject()
                .put("p_collection", collection.key)
                .put("p_ordered_asset_ids", JSONArray(orderedAssetIds))
                .toString()
        )
        val updatedRows = response.trim().toIntOrNull()
            ?: error("The server did not confirm the new banner priority.")
        check(updatedRows == orderedAssetIds.size) {
            "The media order changed on the server. Refresh the collection and try again."
        }
        PublishedMediaRepository.invalidateCache()
    }

    suspend fun deleteAsset(session: SupabaseMediaSession, asset: MediaAsset) = withContext(Dispatchers.IO) {
        // A Storage object can be shared by records in more than one collection
        // (for example, the same photo can appear in Gallery and Services).
        // Delete this metadata reference first, then remove the object only when
        // no other media record points to it.
        val deletedRows = request(
            "/rest/v1/media_assets?id=eq.${encodeQuery(asset.id)}&collection=eq.${encodeQuery(asset.collection.key)}",
            "DELETE",
            bearer = session.accessToken,
            extraHeaders = mapOf("Prefer" to "return=representation")
        )
        check(JSONArray(deletedRows).length() == 1) {
            "The image was not deleted. Verify Admin access and refresh the media list."
        }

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
        PublishedMediaRepository.invalidateCache()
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
