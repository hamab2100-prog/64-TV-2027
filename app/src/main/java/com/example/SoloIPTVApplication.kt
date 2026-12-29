package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.example.plugins.PluginHostController

class SoloIPTVApplication : Application(), ImageLoaderFactory {
    companion object {
        lateinit var instance: SoloIPTVApplication
            private set
    }

    /** One CS3 host shared by the legacy Compose UI and the embedded Flutter screen. */
    val pluginHostController: PluginHostController by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        PluginHostController(this)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        try {
            val cacheBase = cacheDir.resolve("WebView/Default/HTTP Cache/Code Cache")
            java.io.File(cacheBase, "js").mkdirs()
            java.io.File(cacheBase, "wasm").mkdirs()
        } catch (_: Exception) {}
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25) // Use up to 25% of available application memory
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100 * 1024 * 1024) // 100 Megabytes disk cache
                    .build()
            }
            .respectCacheHeaders(false) // Always cache everything aggressively for maximum offline speed
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .crossfade(true) // Smooth fade transitions
            .build()
    }
}
