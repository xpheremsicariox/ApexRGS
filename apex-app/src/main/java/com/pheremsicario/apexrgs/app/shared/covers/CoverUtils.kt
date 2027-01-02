package com.pheremsicario.apexrgs.app.shared.covers

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.widget.ImageView
import coil.ImageLoader
import coil.disk.DiskCache
import coil.imageLoader
import coil.load
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.pheremsicario.apexrgs.common.drawable.TextDrawable
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import java.io.File
import java.net.URLEncoder

object CoverUtils {
    fun loadCover(
        game: Game,
        imageView: ImageView?,
    ) {
        if (imageView == null) return

        imageView.load(game.displayCoverUrl(), imageView.context.imageLoader) {
            val fallbackDrawable = getFallbackDrawable(game)
            fallback(fallbackDrawable)
            error(fallbackDrawable)
        }
    }

    suspend fun writeCover(
        context: Context,
        source: Uri,
        destination: File,
    ) {
        require(source.scheme == "content")
        val request =
            ImageRequest
                .Builder(context)
                .data(source)
                .size(768, 768)
                .scale(Scale.FIT)
                .precision(Precision.EXACT)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.DISABLED)
                .build()
        val image = context.imageLoader.execute(request).drawable as? BitmapDrawable
        val bitmap = checkNotNull(image).bitmap
        destination.outputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            output.fd.sync()
        }
    }

    fun buildImageLoader(applicationContext: Context): ImageLoader {
        val lowRam = applicationContext.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        return ImageLoader
            .Builder(applicationContext)
            .diskCache(
                DiskCache
                    .Builder()
                    .directory(applicationContext.cacheDir.resolve("image_cache"))
                    .maxSizePercent(0.20)
                    .build(),
            ).memoryCache {
                MemoryCache
                    .Builder(applicationContext)
                    .maxSizePercent(if (lowRam) 0.10 else 0.20)
                    .build()
            }.okHttpClient {
                OkHttpClient
                    .Builder()
                    .addInterceptor(ThrottleFailedThumbnailsInterceptor())
                    .build()
            }.apply { if (lowRam) bitmapFactoryMaxParallelism(1) }
            .crossfade(!lowRam)
            .interceptorDispatcher(Dispatchers.IO)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .respectCacheHeaders(false)
            .build()
    }

    // Black/crimson fallback art with the full title, never a flat
    // colored initials block.
    fun getFallbackDrawable(game: Game) = TextDrawable(computeTitle(game), FALLBACK_CRIMSON)

    fun getFallbackRemoteUrl(game: Game): String {
        val title = URLEncoder.encode(computeTitle(game), "UTF-8")
        return "https://fakeimg.pl/512x512/14050a/ffffff/?font=bebas&text=$title"
    }

    private fun computeTitle(game: Game): String =
        game
            .displayName()
            .replace(Regex("\\(.*\\)"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { game.displayName() }

    private const val FALLBACK_CRIMSON = 0xFFE1062C.toInt()
}
