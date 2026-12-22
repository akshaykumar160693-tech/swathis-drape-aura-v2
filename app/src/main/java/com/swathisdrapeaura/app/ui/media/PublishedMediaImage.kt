package com.swathisdrapeaura.app.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.swathisdrapeaura.app.data.remote.PublishedMediaRepository
import com.swathisdrapeaura.app.domain.model.MediaAsset
import com.swathisdrapeaura.app.domain.model.MediaCollection

/**
 * Loads published photography and brand artwork from Supabase Storage and its Postgres media manifest.
 * No photographic or logo fallback is bundled in the APK; the neutral surface preserves
 * the layout footprint while offline or while the remote manifest is loading.
 */
@Composable
fun PublishedMediaImage(
    collection: MediaCollection,
    assetId: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val cacheRevision by PublishedMediaRepository.cacheRevision.collectAsState()
    val assets by produceState<List<MediaAsset>>(initialValue = emptyList(), collection, assetId, cacheRevision) {
        while (true) {
            value = runCatching { PublishedMediaRepository.loadAssets() }.getOrDefault(emptyList())
            delay(60_000L)
        }
    }
    val asset = assets.firstOrNull { it.collection == collection && it.id == assetId }

    if (asset == null) {
        Box(modifier = modifier.background(Color(0xFF241A23)))
    } else {
        AsyncImage(
            model = asset.downloadUrl,
            contentDescription = contentDescription ?: asset.title,
            contentScale = contentScale,
            modifier = modifier.background(Color(0xFF241A23))
        )
    }
}

/** Loads the ordered public assets for carousel and gallery consumers. */
@Composable
fun rememberPublishedMediaAssets(collection: MediaCollection): List<MediaAsset> {
    val cacheRevision by PublishedMediaRepository.cacheRevision.collectAsState()
    val assets by produceState<List<MediaAsset>>(initialValue = emptyList(), collection, cacheRevision) {
        while (true) {
            value = runCatching { PublishedMediaRepository.loadAssets() }.getOrDefault(emptyList())
            delay(60_000L)
        }
    }
    return assets.filter { it.collection == collection }.sortedBy { it.sortOrder }
}
