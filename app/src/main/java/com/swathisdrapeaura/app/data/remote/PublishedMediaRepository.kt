package com.swathisdrapeaura.app.data.remote

import com.swathisdrapeaura.app.domain.model.MediaAsset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val mutableCacheRevision = MutableStateFlow(0L)
    private val refreshMutex = Mutex()
    val cacheRevision: StateFlow<Long> = mutableCacheRevision.asStateFlow()

    /** Invalidates the public manifest and notifies active image composables to reload it. */
    fun invalidateCache() {
        cachedAssets = emptyList()
        cachedAtMillis = 0L
        mutableCacheRevision.value = mutableCacheRevision.value + 1L
    }

    suspend fun loadAssets(): List<MediaAsset> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cachedAtMillis > 0L && now - cachedAtMillis < CACHE_TTL_MS) {
            return@withContext cachedAssets
        }

        // Many image tiles observe the same revision and can request refresh together.
        // Serialize the fetch so a single manifest request repopulates the shared cache.
        refreshMutex.withLock {
            val currentTime = System.currentTimeMillis()
            if (cachedAtMillis > 0L && currentTime - cachedAtMillis < CACHE_TTL_MS) {
                return@withLock cachedAssets
            }
            try {
                SupabaseMediaRepository.loadPublishedAssets().also { assets ->
                    cachedAssets = assets
                    cachedAtMillis = System.currentTimeMillis()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (cachedAssets.isNotEmpty()) cachedAssets else throw failure
            }
        }
    }
}
