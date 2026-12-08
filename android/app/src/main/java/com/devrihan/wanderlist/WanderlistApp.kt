package com.devrihan.wanderlist

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.svg.SvgDecoder
import com.devrihan.wanderlist.data.Prefs
import com.devrihan.wanderlist.notify.Notify
import com.devrihan.wanderlist.ui.Haptics
import org.osmdroid.config.Configuration

class WanderlistApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Notify.init(this)
        Haptics.init(this)
        Configuration.getInstance().apply {
            load(this@WanderlistApp, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = "$packageName/${BuildConfig.VERSION_NAME}"
            osmdroidBasePath = cacheDir.resolve("osmdroid")
            osmdroidTileCache = cacheDir.resolve("osmdroid/tiles")
        }
    }

    /** Avatars are DiceBear SVGs: decode SVG, keep them on disk so the next launch is instant. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(SvgDecoder.Factory()) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.15).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("avatars")).maxSizeBytes(20L * 1024 * 1024).build() }
            .build()
}
