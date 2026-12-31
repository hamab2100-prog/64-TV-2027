package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy

class SoloIPTVApplication : Application(), ImageLoaderFactory {
    companion object {
        lateinit var instance: SoloIPTVApplication
            private set
    }

    private lateinit var appImageLoader: ImageLoader

    override fun onCreate() {
        super.onCreate()
        instance = this
        com.example.util.AppDiagnostics.initialize(this)

        try {
            val cacheBase = cacheDir.resolve("WebView/Default/HTTP Cache/Code Cache")
            java.io.File(cacheBase, "js").mkdirs()
            java.io.File(cacheBase, "wasm").mkdirs()
        } catch (_: Exception) {}
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                // Bound in-memory poster/backdrop bitmaps for low-memory TV boxes.
                MemoryCache.Builder(this)
                    .maxSizePercent(0.12)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
            .also { appImageLoader = it }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::appImageLoader.isInitialized &&
            (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        ) {
            // Clear RAM copies only; disk cache and catalog/plugin data remain intact.
            appImageLoader.memoryCache?.clear()
        }
    }
}
