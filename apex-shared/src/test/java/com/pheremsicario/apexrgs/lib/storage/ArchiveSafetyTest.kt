package com.pheremsicario.apexrgs.lib.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveSafetyTest {
    @Test
    fun harmfulExtensionsAreBlockedCaseInsensitively() {
        for (extension in ArchiveSafety.harmfulExtensions) {
            assertTrue(extension, ArchiveSafety.isHarmful("folder/evil.$extension"))
            assertTrue(extension, ArchiveSafety.isHarmful("EVIL.${extension.uppercase()}"))
        }
        for (sidecar in ArchiveSafety.sidecarExtensions) {
            assertFalse(sidecar, ArchiveSafety.isHarmful("Game.$sidecar"))
        }
        assertFalse(ArchiveSafety.isHarmful("Game.iso"))
        assertFalse(ArchiveSafety.isHarmful("noextension"))
        assertFalse(ArchiveSafety.isHarmful("archive.tar.gz"))
    }

    @Test
    fun unsafePathsAreDetected() {
        for (
        path in listOf(
            "../escape.iso",
            "a/../../escape.iso",
            "a\\..\\escape.iso",
            "/absolute/Game.iso",
            "\\absolute\\Game.iso",
            "C:\\Games\\Game.iso",
            "\\\\server\\share\\Game.iso",
            "link -> /etc/passwd",
            "bad\u0001name.iso",
            "",
        )
        ) {
            assertTrue(path, ArchiveSafety.hasUnsafePath(path))
        }
        for (path in listOf("Game.iso", "folder/Game (USA).iso", "folder/sub/Track 01.bin")) {
            assertFalse(path, ArchiveSafety.hasUnsafePath(path))
        }
    }

    @Test
    fun ratioGuardOnlyBlocksLargeBombs() {
        val mb = 1024L * 1024
        assertFalse(ArchiveSafety.exceedsRatio(100 * mb, 1))
        assertTrue(ArchiveSafety.exceedsRatio(101 * mb, mb))
        assertFalse(ArchiveSafety.exceedsRatio(101 * mb, 2 * mb))
        assertFalse(ArchiveSafety.exceedsRatio(500 * mb, 0))
        assertFalse(ArchiveSafety.exceedsRatio(500 * mb, -1))
    }

    @Test
    fun reportSummaryIsPlain() {
        val report =
            ImportReport(listOf("Game.iso"), listOf("Readme.txt"), listOf("evil.exe")) +
                ImportReport(listOf("Track.cue"))
        assertEquals(2, report.keptCount)
        assertEquals(1, report.removedCount)
        assertEquals(1, report.blockedCount)
        assertEquals(
            "Kept 2 file(s), removed 1 unnecessary, blocked 1 harmful.",
            report.summary(),
        )
    }
}
