package com.swathisdrapeaura.app.data.remote

import android.content.Context
import android.net.Uri
import com.swathisdrapeaura.app.domain.model.MediaAsset
import com.swathisdrapeaura.app.domain.model.MediaCollection
import kotlinx.coroutines.flow.Flow

interface MediaRepository {
    fun observePublishedAssets(collection: MediaCollection): Flow<List<MediaAsset>>
    fun observePublishedAsset(collection: MediaCollection, assetId: String): Flow<MediaAsset?>
    suspend fun signInAdmin(email: String, password: String): String
    suspend fun isCurrentUserAdmin(): Boolean
    fun currentUserEmail(): String?
    suspend fun listAssetsForAdmin(collection: MediaCollection): List<MediaAsset>
    suspend fun uploadAndPublish(
        context: Context,
        uri: Uri,
        collection: MediaCollection,
        assetId: String,
        title: String,
        sortOrder: Int
    ): MediaAsset
    suspend fun setPublished(collection: MediaCollection, assetId: String, published: Boolean)
    suspend fun setDisplayOrder(collection: MediaCollection, orderedAssetIds: List<String>)
    suspend fun signOut()
}
