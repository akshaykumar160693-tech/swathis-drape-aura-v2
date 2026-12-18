package com.swathisdrapeaura.app.ui.media

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import coil.compose.AsyncImage
import com.swathisdrapeaura.app.data.remote.FirebaseMediaRepositoryProvider
import com.swathisdrapeaura.app.domain.model.MediaAsset
import com.swathisdrapeaura.app.domain.model.MediaCollection
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf

/**
 * Uses the published Firebase image when configured; otherwise renders the
 * existing bundled asset. Coil supplies memory/disk caching and downsampling.
 */
@Composable
fun FirebaseMediaImage(
    collection: MediaCollection,
    assetId: String,
    @DrawableRes fallbackRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    val repository = remember(context) { FirebaseMediaRepositoryProvider.get(context) }
    val assetFlow = remember(repository, collection, assetId) {
        repository?.observePublishedAsset(collection, assetId)?.catch { emit(null) } ?: flowOf(null)
    }
    val asset by assetFlow.collectAsState(initial = null)
    val fallback = painterResource(fallbackRes)

    if (asset?.downloadUrl.isNullOrBlank()) {
        Image(
            painter = fallback,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        AsyncImage(
            model = asset?.downloadUrl,
            contentDescription = contentDescription,
            placeholder = fallback,
            error = fallback,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}

/** Observes the published collection once for ordered carousel/gallery consumers. */
@Composable
fun rememberPublishedMediaAssets(collection: MediaCollection): List<MediaAsset> {
    val context = LocalContext.current
    val repository = remember(context) { FirebaseMediaRepositoryProvider.get(context) }
    val assetsFlow = remember(repository, collection) {
        repository?.observePublishedAssets(collection)?.catch { emit(emptyList()) } ?: flowOf(emptyList())
    }
    val assets by assetsFlow.collectAsState(initial = emptyList())
    return assets
}
