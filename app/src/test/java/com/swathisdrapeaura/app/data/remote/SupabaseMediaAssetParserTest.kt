package com.swathisdrapeaura.app.data.remote

import com.swathisdrapeaura.app.domain.model.MediaCollection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseMediaAssetParserTest {
    private val baseUrl = "https://example.supabase.co/"
    private val bucket = "sda-media"

    @Test
    fun buildsPublicStorageUrlAndEncodesPathSegments() {
        val assets = SupabaseMediaAssetParser.parse(
            """[{"id":"one","collection":"services","title":"Drape","storage_path":"services/bridal look.png","source_url":null,"sort_order":2,"published":true}]""",
            baseUrl,
            bucket
        )
        assertEquals(1, assets.size)
        assertEquals(
            "https://example.supabase.co/storage/v1/object/public/sda-media/services/bridal%20look.png",
            assets.single().downloadUrl
        )
        assertEquals("services/bridal look.png", assets.single().storagePath)
        assertNull(assets.single().sourceUrl)
    }

    @Test
    fun prefersHttpsSourceUrlOverStoragePath() {
        val assets = SupabaseMediaAssetParser.parse(
            """[{"id":"one","collection":"banners","storage_path":"banners/new.png","source_url":"https://cdn.example.com/banner.png","sort_order":0,"published":true}]""",
            baseUrl,
            bucket
        )
        assertEquals("https://cdn.example.com/banner.png", assets.single().downloadUrl)
        assertEquals("https://cdn.example.com/banner.png", assets.single().sourceUrl)
    }

    @Test
    fun ignoresUnknownCollectionsAndRowsWithoutUsableImageLocation() {
        val assets = SupabaseMediaAssetParser.parse(
            """[
                {"id":"bad-collection","collection":"unknown","source_url":"https://cdn.example.com/a.png"},
                {"id":"no-url","collection":"gallery","source_url":"http://insecure.example/a.png","storage_path":null},
                {"id":"missing-id","collection":"gallery","source_url":"https://cdn.example.com/b.png"},
                {"id":"good","collection":"gallery","source_url":"https://cdn.example.com/good.png"}
            ]""",
            baseUrl,
            bucket
        )
        assertEquals(listOf("good"), assets.map { it.id })
        assertEquals(MediaCollection.GALLERY, assets.single().collection)
    }

    @Test
    fun preservesSameAssetIdAcrossDifferentCollections() {
        val assets = SupabaseMediaAssetParser.parse(
            """[
                {"id":"logo","collection":"branding","source_url":"https://cdn.example.com/logo.png"},
                {"id":"logo","collection":"gallery","source_url":"https://cdn.example.com/work.png"}
            ]""",
            baseUrl,
            bucket
        )
        assertEquals(2, assets.size)
        assertEquals(setOf(MediaCollection.BRANDING, MediaCollection.GALLERY), assets.map { it.collection }.toSet())
    }

    @Test
    fun preservesPublishedStateAndSortOrderFromServer() {
        val assets = SupabaseMediaAssetParser.parse(
            """[
                {"id":"draft","collection":"offers","source_url":"https://cdn.example.com/draft.png","sort_order":7,"published":false},
                {"id":"live","collection":"offers","source_url":"https://cdn.example.com/live.png","sort_order":3,"published":true}
            ]""",
            baseUrl,
            bucket
        )
        assertFalse(assets.first().published)
        assertEquals(7, assets.first().sortOrder)
        assertTrue(assets.last().published)
        assertEquals(3, assets.last().sortOrder)
    }
}
