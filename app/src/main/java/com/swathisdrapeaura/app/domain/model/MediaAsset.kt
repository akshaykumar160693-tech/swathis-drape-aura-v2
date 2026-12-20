package com.swathisdrapeaura.app.domain.model

/** Public media metadata loaded from Supabase, with legacy GitHub URL support during migration. */
data class MediaAsset(
    val id: String,
    val collection: MediaCollection,
    val title: String,
    val downloadUrl: String,
    val sortOrder: Int,
    val published: Boolean,
    val storagePath: String? = null,
    val sourceUrl: String? = null
)

enum class MediaCollection(val key: String, val displayName: String) {
    BANNERS("banners", "Homepage banners"),
    SERVICES("services", "Service images"),
    GALLERY("gallery", "Our Work gallery"),
    OFFERS("offers", "Promotional images"),
    BRANDING("branding", "Brand identity"),
    EDITORIAL("editorial", "Editorial photography");

    companion object {
        fun fromKey(value: String): MediaCollection? = entries.firstOrNull { it.key == value }
    }
}
