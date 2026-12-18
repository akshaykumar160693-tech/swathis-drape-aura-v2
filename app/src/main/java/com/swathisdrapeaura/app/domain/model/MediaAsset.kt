package com.swathisdrapeaura.app.domain.model

/**
 * Publicly displayed media metadata. The image bytes live in Firebase Storage;
 * Firestore stores the published reference and presentation metadata.
 */
data class MediaAsset(
    val id: String,
    val collection: MediaCollection,
    val title: String,
    val storagePath: String,
    val downloadUrl: String,
    val sortOrder: Int,
    val published: Boolean,
    val version: Int,
    val contentType: String,
    val sizeBytes: Long,
    val updatedAtMillis: Long
)

enum class MediaCollection(val key: String, val displayName: String) {
    BANNERS("banners", "Homepage banners"),
    SERVICES("services", "Service images"),
    GALLERY("gallery", "Our Work gallery"),
    OFFERS("offers", "Promotional images");

    companion object {
        fun fromKey(value: String): MediaCollection? = entries.firstOrNull { it.key == value }
    }
}
