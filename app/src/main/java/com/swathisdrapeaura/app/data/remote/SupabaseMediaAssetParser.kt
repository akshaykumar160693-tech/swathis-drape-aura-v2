package com.swathisdrapeaura.app.data.remote

import com.swathisdrapeaura.app.domain.model.MediaAsset
import com.swathisdrapeaura.app.domain.model.MediaCollection
import org.json.JSONArray
import java.net.URLEncoder

/**
 * Pure response-to-model mapping kept separate from network access so media
 * payload handling can be verified with local JVM unit tests.
 */
internal object SupabaseMediaAssetParser {
    fun parse(raw: String, baseUrl: String, bucket: String): List<MediaAsset> {
        val array = JSONArray(raw)
        return buildList {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val collection = MediaCollection.fromKey(row.optString("collection")) ?: continue
                val id = row.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: continue
                val storagePath = row.optString("storage_path").takeIf { it.isNotBlank() && it != "null" }
                val sourceUrl = row.optString("source_url").takeIf { it.startsWith("https://") }
                val imageUrl = sourceUrl ?: storagePath?.let { path ->
                    val encoded = path.split("/").joinToString("/") {
                        URLEncoder.encode(it, Charsets.UTF_8.name()).replace("+", "%20")
                    }
                    "${baseUrl.trimEnd('/')}/storage/v1/object/public/$bucket/$encoded"
                } ?: continue
                add(
                    MediaAsset(
                        id = id,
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
}
