package com.swathisdrapeaura.app.data.remote

import com.swathisdrapeaura.app.domain.model.MediaAsset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Single-source published media loader.
 *
 * Supabase Postgres is the manifest and Supabase Storage is the image origin.
 * A short in-memory cache avoids refetching the manifest for every image tile.
 * On a transient refresh failure, the last successful in-memory snapshot is
 * retained; no alternate GitHub manifest or URL source is consulted.
 */
internal object PublishedMediaRepository {
    private const val CACHE_TTL_MS = 60_000L

    @Volatile private var cachedAssets: List<MediaAsset> = emptyList()
    @Volatile private var cachedAtMillis: Long = 0L

    suspend fun loadAssets(): List<MediaAsset> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cachedAtMillis > 0L && now - cachedAtMillis < CACHE_TTL_MS) {
            return@withContext cachedAssets
        }

        try {
            SupabaseMediaRepository.loadPublishedAssets().also { assets ->
                cachedAssets = assets
                cachedAtMillis = now
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (cachedAssets.isNotEmpty()) cachedAssets else throw failure
        }
    }
}
