package com.swathisdrapeaura.app.ui.media

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import com.swathisdrapeaura.app.data.remote.GitHubMediaRepository
import com.swathisdrapeaura.app.domain.model.MediaAsset
import com.swathisdrapeaura.app.domain.model.MediaCollection

/**
 * Loads a public image from the GitHub manifest and always retains the bundled
 * drawable as an offline/error fallback.
 */
@Composable
fun GitHubMediaImage(
    collection: MediaCollection,
    assetId: String,
    @DrawableRes fallbackRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val assets by produceState<List<MediaAsset>>(initialValue = emptyList(), collection, assetId) {
        value = runCatching { GitHubMediaRepository.loadAssets() }.getOrDefault(emptyList())
    }
    val asset = assets.firstOrNull { it.collection == collection && it.id == assetId }
    val fallback = painterResource(fallbackRes)

    if (asset == null) {
        Image(fallback, contentDescription, modifier = modifier, contentScale = contentScale)
    } else {
        AsyncImage(
            model = asset.downloadUrl,
            contentDescription = contentDescription ?: asset.title,
            placeholder = fallback,
            error = fallback,
            contentScale = contentScale,
            modifier = modifier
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
