package com.pheremsicario.apexrgs.app.shared.covers

import android.os.SystemClock
import com.pheremsicario.apexrgs.lib.library.covers.LibretroArtwork
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/** A temporary server error should not disable a cover until the next app restart. */
internal class ThumbnailFailures(private val now: () -> Long) {
    private val retryAt =
        object : LinkedHashMap<String, Long>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 512
        }

    @Synchronized
    fun shouldWait(url: String): Boolean {
        val deadline = retryAt[url] ?: return false
        if (now() < deadline) return true
        retryAt.remove(url)
        return false
    }

    @Synchronized
    fun record(
        url: String,
        status: Int,
    ) {
        when (status) {
            in 200..299 -> retryAt.remove(url)
            404, 410 -> retryAt[url] = now() + 30 * 60_000L
            else -> retryAt[url] = now() + 60_000L
        }
    }
}

internal class ThrottleFailedThumbnailsInterceptor(
    private val failures: ThumbnailFailures = ThumbnailFailures(SystemClock::elapsedRealtime),
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url.toString()
        if (failures.shouldWait(url)) throw IOException("Thumbnail retry delayed")
        val first = chain.proceed(request)
        val alternative = if (first.code == 404) LibretroArtwork.titleScreen(url) else null
        val result =
            if (alternative == null) {
                first
            } else {
                first.close()
                chain.proceed(request.newBuilder().url(alternative).build())
            }
        failures.record(url, result.code)
        return result
    }
}
