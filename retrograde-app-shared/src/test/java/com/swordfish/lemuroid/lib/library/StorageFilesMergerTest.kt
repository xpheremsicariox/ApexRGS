package com.swordfish.lemuroid.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class StorageFilesMergerTest {
    @Test
    fun readsEachManifestOnceAndKeepsPlaylistOrder() {
        val files = listOf("b.bin", "b.CUE", "a.bin", "a.cue", "game.M3U", "other.nes")
        val reads = mutableListOf<String>()
        val groups =
            StorageFilesMerger.groupFiles(files, { it }) { name ->
                reads.add(name)
                when (name) {
                    "game.M3U" -> "\uFEFF#EXTM3U\r\na.cue\r\n\r\n# Disc 2\nb.CUE\n"
                    "b.CUE" -> "  file \"b.bin\" BINARY"
                    "a.cue" -> "FILE \"a.bin\" BINARY\n  TRACK 01 MODE1/2352"
                    else -> error("Unexpected read")
                }.byteInputStream()
            }
        assertEquals(listOf("b.CUE", "a.cue", "game.M3U"), reads)
        assertEquals(setOf("game.M3U", "other.nes"), groups.keys)
        assertEquals(listOf("a.cue", "a.bin", "b.CUE", "b.bin"), groups["game.M3U"])
    }

    @Test
    fun unquotedCueReferencesAreGrouped() {
        val groups =
            StorageFilesMerger.groupFiles(listOf("game.cue", "game.bin"), { it }) {
                "FILE game.bin BINARY\n  TRACK 01 MODE1/2352".byteInputStream()
            }
        assertEquals(setOf("game.cue"), groups.keys)
        assertEquals(listOf("game.bin"), groups["game.cue"])
    }

    @Test
    fun incompletePlaylistDoesNotHideAPlayableDisc() {
        val groups =
            StorageFilesMerger.groupFiles(listOf("game.m3u", "first.chd"), { it }) {
                "first.chd\nmissing.chd".byteInputStream()
            }
        assertEquals(setOf("first.chd"), groups.keys)
    }

    @Test
    fun unavailableManifestAbortsTheListing() {
        assertThrows(IOException::class.java) {
            StorageFilesMerger.groupFiles(listOf("game.cue", "data.bin"), { it }) { null }
        }
    }

    @Test
    fun sharedTrackAppearsOncePerDisc() {
        val groups =
            StorageFilesMerger.groupFiles(listOf("a.cue", "b.cue", "shared.bin"), { it }) {
                "FILE \"shared.bin\" BINARY\nFILE \"shared.bin\" BINARY".byteInputStream()
            }
        assertEquals(listOf("shared.bin"), groups["a.cue"])
        assertEquals(groups["a.cue"], groups["b.cue"])
    }
}
