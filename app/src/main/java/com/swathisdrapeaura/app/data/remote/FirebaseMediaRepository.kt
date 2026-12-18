package com.swathisdrapeaura.app.data.remote

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.swathisdrapeaura.app.domain.model.MediaAsset
import com.swathisdrapeaura.app.domain.model.MediaCollection
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirebaseMediaRepository private constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val storage: FirebaseStorage
) : MediaRepository {

    override fun observePublishedAssets(collection: MediaCollection): Flow<List<MediaAsset>> = callbackFlow {
        val registration = mediaItems(collection)
            .whereEqualTo("published", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                } else {
                    val assets = snapshot?.documents.orEmpty()
                        .mapNotNull { document -> document.toMediaAsset(collection) }
                        .sortedBy { it.sortOrder }
                    trySend(assets)
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observePublishedAsset(
        collection: MediaCollection,
        assetId: String
    ): Flow<MediaAsset?> = callbackFlow {
        // Query by ID and published=true so a missing or draft asset resolves to local fallback
        // without granting public access to unpublished document reads.
        val registration = mediaItems(collection)
            .whereEqualTo(FieldPath.documentId(), assetId)
            .whereEqualTo("published", true)
            .limit(1)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                } else {
                    trySend(snapshot?.documents?.firstOrNull()?.toMediaAsset(collection))
                }
            }
        awaitClose { registration.remove() }
    }

    override suspend fun signInAdmin(email: String, password: String): String {
        require(email.isNotBlank()) { "Enter the admin email address." }
        require(password.isNotBlank()) { "Enter the admin password." }
        val user = auth.signInWithEmailAndPassword(email.trim(), password).await().user
            ?: throw IllegalStateException("Firebase did not return a signed-in user.")
        if (!hasAdminClaim(user.getIdToken(true).await().claims)) {
            auth.signOut()
            throw SecurityException("This Firebase account does not have the Owner Admin role.")
        }
        return user.email ?: email.trim()
    }

    override suspend fun isCurrentUserAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return runCatching { hasAdminClaim(user.getIdToken(true).await().claims) }.getOrDefault(false)
    }

    override fun currentUserEmail(): String? = auth.currentUser?.email

    override suspend fun listAssetsForAdmin(collection: MediaCollection): List<MediaAsset> {
        requireAdmin()
        return mediaItems(collection).get().await().documents
            .mapNotNull { it.toMediaAsset(collection) }
            .sortedBy { it.sortOrder }
    }

    override suspend fun uploadAndPublish(
        context: Context,
        uri: Uri,
        collection: MediaCollection,
        assetId: String,
        title: String,
        sortOrder: Int
    ): MediaAsset {
        requireAdmin()
        require(assetId.matches(ASSET_ID_PATTERN)) {
            "Asset ID must use lowercase letters, numbers, underscores or hyphens."
        }
        require(title.isNotBlank() && title.length <= 100) { "Enter a title of up to 100 characters." }
        require(sortOrder >= 0) { "Display order cannot be negative." }

        val resolver = context.contentResolver
        val contentType = resolver.getType(uri)?.lowercase()
            ?: throw IllegalArgumentException("The selected file type could not be identified.")
        require(contentType in ALLOWED_CONTENT_TYPES) {
            "Choose a JPG, PNG or WebP image."
        }
        val sizeBytes = queryFileSize(context, uri)
        require(sizeBytes in 1..MAX_IMAGE_BYTES) {
            "Image must be smaller than 12 MB."
        }

        val document = mediaItems(collection).document(assetId)
        val existing = document.get().await()
        val version = ((existing.getLong("version") ?: 0L).toInt() + 1).coerceAtLeast(1)
        val extension = when (contentType) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            else -> "webp"
        }
        val storagePath = "public/${collection.key}/$assetId/v$version.$extension"
        val storageReference = storage.reference.child(storagePath)
        val metadata = StorageMetadata.Builder().setContentType(contentType).build()

        storageReference.putFile(uri, metadata).await()
        try {
            val downloadUrl = storageReference.downloadUrl.await().toString()
            val values = mapOf(
                "assetId" to assetId,
                "collection" to collection.key,
                "title" to title.trim(),
                "storagePath" to storagePath,
                "downloadUrl" to downloadUrl,
                "sortOrder" to sortOrder,
                "published" to true,
                "version" to version,
                "contentType" to contentType,
                "sizeBytes" to sizeBytes,
                "updatedAt" to FieldValue.serverTimestamp(),
                "updatedBy" to (auth.currentUser?.uid ?: error("Admin session ended."))
            )
            document.set(values).await()
            return MediaAsset(
                id = assetId,
                collection = collection,
                title = title.trim(),
                storagePath = storagePath,
                downloadUrl = downloadUrl,
                sortOrder = sortOrder,
                published = true,
                version = version,
                contentType = contentType,
                sizeBytes = sizeBytes,
                updatedAtMillis = System.currentTimeMillis()
            )
        } catch (error: Exception) {
            runCatching { storageReference.delete().await() }
            throw error
        }
    }

    override suspend fun setPublished(
        collection: MediaCollection,
        assetId: String,
        published: Boolean
    ) {
        requireAdmin()
        mediaItems(collection).document(assetId)
            .update(
                mapOf(
                    "published" to published,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "updatedBy" to (auth.currentUser?.uid ?: error("Admin session ended."))
                )
            ).await()
    }

    override suspend fun setDisplayOrder(collection: MediaCollection, orderedAssetIds: List<String>) {
        requireAdmin()
        require(orderedAssetIds.distinct().size == orderedAssetIds.size) { "Media order contains duplicate IDs." }
        val batch = firestore.batch()
        orderedAssetIds.forEachIndexed { index, id ->
            batch.update(
                mediaItems(collection).document(id),
                mapOf(
                    "sortOrder" to index,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "updatedBy" to (auth.currentUser?.uid ?: error("Admin session ended."))
                )
            )
        }
        batch.commit().await()
    }

    override suspend fun signOut() {
        auth.signOut()
    }

    private suspend fun requireAdmin() {
        val user = auth.currentUser ?: throw SecurityException("Sign in with the Owner Admin account first.")
        if (!hasAdminClaim(user.getIdToken(false).await().claims)) {
            auth.signOut()
            throw SecurityException("Owner Admin permission is required for media changes.")
        }
    }

    private fun mediaItems(collection: MediaCollection) =
        firestore.collection("media").document(collection.key).collection("items")

    private fun hasAdminClaim(claims: Map<String, Any>?): Boolean =
        claims?.get("role") == ADMIN_ROLE

    private fun queryFileSize(context: Context, uri: Uri): Long {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (column >= 0 && !cursor.isNull(column)) {
                    val reportedSize = cursor.getLong(column)
                    if (reportedSize > 0L) return reportedSize
                }
            }
        }
        val descriptorSize = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        if (descriptorSize > 0L) return descriptorSize

        // Some content providers do not report file length. Count bytes from the stream
        // instead of rejecting valid SAF/Photo Picker URIs with an unknown size.
        val input = context.contentResolver.openInputStream(uri) ?: return -1L
        input.use { stream ->
            val buffer = ByteArray(8 * 1024)
            var total = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_IMAGE_BYTES) return total
            }
            return total
        }
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toMediaAsset(
        collection: MediaCollection
    ): MediaAsset? {
        val path = getString("storagePath") ?: return null
        val url = getString("downloadUrl") ?: return null
        return MediaAsset(
            id = id,
            collection = collection,
            title = getString("title").orEmpty(),
            storagePath = path,
            downloadUrl = url,
            sortOrder = (getLong("sortOrder") ?: 0L).toInt(),
            published = getBoolean("published") ?: false,
            version = (getLong("version") ?: 1L).toInt(),
            contentType = getString("contentType").orEmpty(),
            sizeBytes = getLong("sizeBytes") ?: 0L,
            updatedAtMillis = getTimestamp("updatedAt")?.toDate()?.time ?: 0L
        )
    }

    companion object {
        private const val ADMIN_ROLE = "admin"
        private const val MAX_IMAGE_BYTES = 12L * 1024L * 1024L
        private val ALLOWED_CONTENT_TYPES = setOf("image/jpeg", "image/png", "image/webp")
        private val ASSET_ID_PATTERN = Regex("[a-z0-9][a-z0-9_-]{0,63}")

        fun createOrNull(context: Context): FirebaseMediaRepository? {
            val firebaseApp = FirebaseApp.getApps(context).firstOrNull() ?: return null
            return runCatching {
                FirebaseMediaRepository(
                    auth = FirebaseAuth.getInstance(firebaseApp),
                    firestore = FirebaseFirestore.getInstance(firebaseApp),
                    storage = FirebaseStorage.getInstance(firebaseApp)
                )
            }.getOrNull()
        }
    }
}
