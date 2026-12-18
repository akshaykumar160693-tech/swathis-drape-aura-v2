package com.swathisdrapeaura.app.data.remote

import android.content.Context

/**
 * Shares one lightweight repository instance for the process. Returns null when
 * google-services.json has not been supplied, so the preview can keep using local assets.
 */
object FirebaseMediaRepositoryProvider {
    @Volatile
    private var cached: FirebaseMediaRepository? = null

    fun get(context: Context): FirebaseMediaRepository? {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: FirebaseMediaRepository.createOrNull(context.applicationContext)?.also {
                cached = it
            }
        }
    }
}
