package com.swordfish.lemuroid.lib.saves

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class SaveRamFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val primary by lazy { File(folder.newFolder("saves"), "game.srm") }
    private val backup by lazy { File(folder.root, "save-backups/game.srm") }
    private val saves by lazy { SaveRamFile(primary, backup) }
    private val first = byteArrayOf(4, 2)
    private val second = byteArrayOf(3, 1)

    @Test
    fun noSramDoesNotCreateFilesOrReplaceProgress() {
        saves.write(byteArrayOf())
        assertNull(saves.read())
        assertFalse(primary.exists())
        assertFalse(backup.exists())
        saves.write(first)
        saves.write(byteArrayOf())
        assertArrayEquals(first, primary.readBytes())
    }

    @Test
    fun firstSaveCanRecoverAfterDeletion() {
        saves.write(first)
        assertTrue(primary.delete())
        val restored = checkNotNull(saves.read())
        assertTrue(restored.recovered)
        assertArrayEquals(first, restored.data)
        assertArrayEquals(first, primary.readBytes())
        assertFalse(checkNotNull(saves.read()).recovered)
    }

    @Test
    fun repeatedSnapshotsPreservePreviousDistinctSaveAndItsAge() {
        primary.writeBytes(first)
        assertTrue(primary.setLastModified(1600000000000L))
        val originalTime = primary.lastModified()
        saves.write(second)
        saves.write(second)
        assertArrayEquals(first, backup.readBytes())
        assertArrayEquals(second, checkNotNull(saves.read()).data)
        primary.writeBytes(byteArrayOf())
        assertTrue(checkNotNull(saves.read()).recovered)
        assertArrayEquals(first, primary.readBytes())
        assertEquals(originalTime, primary.lastModified())
    }

    @Test
    fun interruptedLegacyAtomicWriteRestoresOldCopyBeforePartialPrimary() {
        primary.writeBytes(second)
        val old = File(primary.path + ".bak")
        old.writeBytes(first)
        assertArrayEquals(first, checkNotNull(saves.read()).data)
        assertFalse(old.exists())
        assertArrayEquals(first, primary.readBytes())
    }

    @Test
    fun failedBackupLeavesOriginalSaveAndReportsFailure() {
        primary.writeBytes(first)
        assertTrue(backup.mkdirs())
        assertThrows(IOException::class.java) { saves.write(second) }
        assertArrayEquals(first, primary.readBytes())
        assertFalse(File(backup.path + ".tmp").exists())
    }

    @Test
    fun eachDistinctSaveReplacesOnlyTheOlderBackup() {
        saves.write(first)
        saves.write(second)
        saves.write(byteArrayOf(9))
        assertArrayEquals(second, backup.readBytes())
        assertArrayEquals(byteArrayOf(9), primary.readBytes())
    }

    @Test
    fun failedStagingDoesNotRotateEitherFile() {
        saves.write(first)
        saves.write(second)
        val blocked = File(backup.path + ".tmp")
        assertTrue(blocked.mkdir())
        File(blocked, "occupied").writeText("x")
        assertThrows(IOException::class.java) { saves.write(byteArrayOf(9)) }
        assertArrayEquals(first, backup.readBytes())
        assertArrayEquals(second, primary.readBytes())
    }

    @Test
    fun partialStagingFilesAreNeverLoaded() {
        saves.write(first)
        File(backup.path + ".tmp").writeBytes(second)
        assertTrue(primary.delete())
        assertArrayEquals(first, checkNotNull(saves.read()).data)
        assertArrayEquals(first, backup.readBytes())
    }
}
