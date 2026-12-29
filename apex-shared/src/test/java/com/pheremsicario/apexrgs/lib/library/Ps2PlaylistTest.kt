package com.pheremsicario.apexrgs.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Ps2PlaylistTest {
    @Test
    fun keepsDiscsAvailableAndFollowsPlaylistOrder() {
        val members = listOf("One.iso", "Two.iso", "Game.m3u")
        val play = "#EXTM3U\nTwo.iso\nOne.iso\n"
        val grouped = StorageFilesMerger.groupFiles(members, { it }, { "primary:PS2/$it" }) { play.byteInputStream() }
        assertEquals(members, grouped.groups.keys.toList())
        assertEquals(listOf("Two.iso", "One.iso"), grouped.groups["Game.m3u"])
        val root = Files.createTempDirectory("playlist").toFile()
        try {
            val source =
                listOf(File("src/test/resources/ps2"), File("apex-shared/src/test/resources/ps2"))
                    .first { it.isDirectory }.resolve("StarCatch.iso")
            val discs = members.take(2).map { source.copyTo(root.resolve(it)) }
            val playlist = root.resolve("Game.m3u").apply { writeText(play) }
            val boot = Ps2Playlist.prepare(listOf(playlist) + discs, root.resolve("private"))
            assertEquals(discs.reversed().map { it.absolutePath }, boot.file.readLines())
            assertEquals(2, boot.discs.size)
            assertEquals(8, boot.disc.crc?.length)
            assertEquals(play, playlist.readText())
            discs[0].writeText("invalid")
            assertThrows(Ps2Iso.Invalid::class.java) {
                Ps2Playlist.prepare(listOf(playlist) + discs, root.resolve("private"))
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsUntrustedPathsAndAmbiguousEntries() {
        for (entry in listOf("../a.iso", "/a.iso", "a.cue", "a.m3u", "a.7z", "B.ISO", "file:a.iso")) {
            assertThrows(Ps2Iso.Invalid::class.java) { Ps2Playlist.names("$entry\nb.iso".byteInputStream()) }
        }
    }
}
