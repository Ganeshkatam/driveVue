package com.drivevue.core.metadata.image

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import okio.Path.Companion.toOkioPath
import java.io.File

/**
 * Configures Coil 3 [ImageLoader] with bounded memory and disk caches for TMDB posters/backdrops.
 */
object TmdbImageLoaderFactory {

    private const val DISK_CACHE_DIR = "tmdb_image_cache"
    private const val MAX_DISK_CACHE_BYTES = 64L * 1024L * 1024L // 64 MiB
    private const val MEMORY_CACHE_PERCENT = 0.20

    fun create(context: Context): ImageLoader {
        val appContext = context.applicationContext
        val cacheDir = File(appContext.cacheDir, DISK_CACHE_DIR)

        return ImageLoader.Builder(appContext)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(appContext, MEMORY_CACHE_PERCENT)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.toOkioPath())
                    .maxSizeBytes(MAX_DISK_CACHE_BYTES)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
