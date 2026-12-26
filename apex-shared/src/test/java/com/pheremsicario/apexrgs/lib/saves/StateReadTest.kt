package com.pheremsicario.apexrgs.lib.saves

import com.pheremsicario.apexrgs.common.kotlin.runCatchingWithRetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.util.zip.ZipException

class StateReadTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun checksCompatibilityBeforeAllocatingState() {
        assertThrows(IncompatibleStateException::class.java) {
            readCompatibleState("""{"version":1}""", 2) { error("Must not read incompatible state") }
        }
        assertThrows(SerializationException::class.java) {
            readCompatibleState("""{"version":""", 0) { error("Must not read state with broken metadata") }
        }
    }

    @Test
    fun keepsDiskIndexAndSupportsLegacyStatesWithoutMetadata() {
        val state = readCompatibleState("""{"diskIndex":2,"version":1}""", 1) { byteArrayOf(42) }
        assertEquals(SaveState.Metadata(2, 1), state.metadata)
        assertEquals(SaveState.Metadata(), readCompatibleState(null, 0) { byteArrayOf(42) }.metadata)
        assertThrows(IncompatibleStateException::class.java) {
            readCompatibleState(null, 1) { error("Must not read incompatible legacy state") }
        }
    }

    @Test
    fun interruptedAtomicWriteUsesTheBackupAndItsTimestamp() {
        val file = File(folder.root, "game.state")
        val backup = folder.newFile("game.state.bak")
        backup.writeText("committed")
        assertTrue(backup.setLastModified(1600000000000L))
        assertEquals(SaveInfo(true, backup.lastModified()), file.stateInfo())
        file.writeText("incomplete")
        assertEquals(backup, file.committedFile())
        assertEquals(backup.lastModified(), file.stateInfo().date)
        assertTrue(backup.delete())
        assertEquals(file, file.committedFile())
    }

    @Test
    fun emptySlotDoesNotShowAsLoadable() {
        assertFalse(folder.newFile("game.slot1").stateInfo().exists)
    }

    @Test
    fun retryTransientStorageFailureButNotDamagedOrIncompatibleStates() {
        for (failure in listOf(IOException(), ZipException(), EOFException(), IncompatibleStateException())) {
            var attempts = 0
            val result =
                runBlocking {
                    runCatchingWithRetry(3, ::isRetryableStateRead) {
                        attempts++
                        if (attempts == 1) throw failure
                        true
                    }
                }
            val transient = failure.javaClass == IOException::class.java
            assertEquals(if (transient) 2 else 1, attempts)
            assertEquals(transient, result.isSuccess)
        }
    }

    @Test
    fun cancellationIsPropagatedWithoutAnotherRead() {
        var attempts = 0
        assertThrows(CancellationException::class.java) {
            runBlocking {
                runCatchingWithRetry(3) {
                    attempts++
                    throw CancellationException()
                }
            }
        }
        assertEquals(1, attempts)
    }
}
