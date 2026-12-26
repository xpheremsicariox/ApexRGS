package com.pheremsicario.apexrgs.lib.library.covers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibretroArtworkTest {
    private val system = "Nintendo - Game Boy"
    private val base = "https://raw.githubusercontent.com/libretro-thumbnails/Nintendo_-_Game_Boy/master"

    @Test
    fun newAndPreviouslyIndexedGamesResolveToTheSamePath() {
        val title = "A+B #1 50% (USA)"
        val expected = "$base/Named_Boxarts/A%2BB%20%231%2050%25%20%28USA%29.png"
        assertEquals(expected, LibretroArtwork.boxArt(system, title))
        for (scheme in listOf("http", "https")) {
            val old = "$scheme://thumbnails.libretro.com/$system/Named_Boxarts/$title.png"
            assertEquals(expected, LibretroArtwork.resolve(old))
        }
        assertEquals(expected, LibretroArtwork.resolve(expected))
    }

    @Test
    fun followsLibretroNamingAndEncodesUnicode() {
        assertEquals("$base/Named_Boxarts/Caf%C3%A9_A_B_C_D.png", LibretroArtwork.boxArt(system, "Café:A&B/C?D"))
    }

    @Test
    fun titleFallbackOnlyAppliesToLibretroBoxArt() {
        val title = "$base/Named_Titles/Test.png"
        assertEquals(title, LibretroArtwork.titleScreen(LibretroArtwork.boxArt(system, "Test")))
        assertNull(LibretroArtwork.titleScreen(title))
        for (url in listOf("file:///cover_1.png", "https://example.org/Named_Boxarts/Test.png")) {
            assertEquals(url, LibretroArtwork.resolve(url))
            assertNull(LibretroArtwork.titleScreen(url))
        }
        assertNull(LibretroArtwork.resolve(null))
    }
}
