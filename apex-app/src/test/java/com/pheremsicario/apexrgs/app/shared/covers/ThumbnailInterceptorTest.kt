package com.pheremsicario.apexrgs.app.shared.covers

import com.pheremsicario.apexrgs.lib.library.covers.LibretroArtwork
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ThumbnailInterceptorTest {
    private var now = 0L
    private val failures = ThumbnailFailures { now }
    private val url = LibretroArtwork.boxArt("MAME", "Test")
    private val requests = mutableListOf<String>()

    private fun client(vararg statuses: Int) =
        OkHttpClient.Builder()
            .addInterceptor(ThrottleFailedThumbnailsInterceptor(failures))
            .addInterceptor { chain ->
                val request = chain.request()
                requests.add(request.url.toString())
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(statuses[requests.lastIndex])
                    .message("Test")
                    .body("image".toResponseBody())
                    .build()
            }.build()

    private fun OkHttpClient.fetch() = newCall(Request.Builder().url(url).build()).execute().use { it.code }

    @Test
    fun missingBoxArtTriesOneTitleScreenAndAcceptsSuccess() {
        assertEquals(200, client(404, 200).fetch())
        assertEquals(listOf(url, LibretroArtwork.titleScreen(url)), requests)
        assertFalse(failures.shouldWait(url))
    }

    @Test
    fun serverFailureWaitsThenRetriesTheBoxArt() {
        val client = client(503, 200)
        assertEquals(503, client.fetch())
        now = 59999L
        assertThrows(IOException::class.java) { client.fetch() }
        now++
        assertEquals(200, client.fetch())
        assertEquals(listOf(url, url), requests)
    }

    @Test
    fun missingImagesRetryAfterThirtyMinutes() {
        assertEquals(404, client(404, 404).fetch())
        now = 29 * 60000L
        assertTrue(failures.shouldWait(url))
        now += 60000L
        assertFalse(failures.shouldWait(url))
    }

    @Test
    fun failureHistoryIsBoundedAndKeepsRecentlyUsedEntries() {
        repeat(512) { failures.record(it.toString(), 404) }
        assertTrue(failures.shouldWait("0"))
        failures.record("512", 404)
        assertFalse(failures.shouldWait("1"))
        assertTrue(failures.shouldWait("0"))
    }
}
