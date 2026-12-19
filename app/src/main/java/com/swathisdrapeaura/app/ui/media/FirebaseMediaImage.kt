package com.swathisdrapeaura.app.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.swathisdrapeaura.app.data.remote.GitHubMediaRepository
import com.swathisdrapeaura.app.domain.model.MediaAsset
import com.swathisdrapeaura.app.domain.model.MediaCollection

/**
 * Loads photography and brand artwork exclusively from the public GitHub media manifest.
 * No photographic or logo fallback is bundled in the APK; the neutral surface preserves
 * the layout footprint while offline or while the remote manifest is loading.
 */
@Composable
fun GitHubMediaImage(
    collection: MediaCollection,
    assetId: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val assets by produceState<List<MediaAsset>>(initialValue = emptyList(), collection, assetId) {
        value = runCatching { GitHubMediaRepository.loadAssets() }.getOrDefault(emptyList())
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
    val assets by produceState<List<MediaAsset>>(initialValue = emptyList(), collection) {
        value = runCatching { GitHubMediaRepository.loadAssets() }.getOrDefault(emptyList())
    }
    return assets.filter { it.collection == collection }.sortedBy { it.sortOrder }
}
