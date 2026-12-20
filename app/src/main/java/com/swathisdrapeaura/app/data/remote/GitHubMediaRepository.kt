package com.swathisdrapeaura.app.data.remote

import com.swathisdrapeaura.app.domain.model.MediaAsset
import com.swathisdrapeaura.app.domain.model.MediaCollection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Supabase is the primary source for published media. The GitHub manifest is
 * retained as a temporary availability fallback until the Supabase schema is
 * installed and the initial media rows are available.
 */
object GitHubMediaRepository {
    private const val LEGACY_MANIFEST_URL =
        "https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/media.json"
    private const val CACHE_TTL_MS = 60 * 1000L

    @Volatile private var cachedAssets: List<MediaAsset> = emptyList()
    @Volatile private var cachedAtMillis: Long = 0L

    suspend fun loadAssets(): List<MediaAsset> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cachedAtMillis > 0L && now - cachedAtMillis < CACHE_TTL_MS) {
            return@withContext cachedAssets
        }

        val loaded = runCatching { SupabaseMediaRepository.loadPublishedAssets() }
            .getOrElse { loadLegacyManifest() }
        cachedAssets = loaded
        cachedAtMillis = now
        loaded
    }

    private fun loadLegacyManifest(): List<MediaAsset> {
        val connection = (URL(LEGACY_MANIFEST_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7000
            readTimeout = 10000
            useCaches = false
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Legacy media manifest request failed: HTTP ${connection.responseCode}")
            }
            val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val array = root.optJSONArray("assets")
            return buildList {
                if (array != null) {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val id = item.optString("id").trim()
                        val collection = MediaCollection.fromKey(item.optString("collection")) ?: continue
                        val imageUrl = item.optString("url").trim()
                        if (id.isBlank() || !imageUrl.startsWith("https://")) continue
                        add(
                            MediaAsset(
                                id = id,
                                collection = collection,
                                title = item.optString("title", id),
                                downloadUrl = imageUrl,
                                sortOrder = item.optInt("sortOrder", 0),
                                published = item.optBoolean("published", true),
                                sourceUrl = imageUrl
                            )
                        )
                    }
                }
            }.filter { it.published }.sortedWith(
                compareBy<MediaAsset> { it.collection.key }.thenBy { it.sortOrder }
            )
        } finally {
            connection.disconnect()
        }
    }
}
