package com.pheremsicario.apexrgs.app.shared.startup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkerRenameMigrationTest {
    @Test
    fun runsOnlyUntilMarkedDone() {
        assertTrue(WorkerRenameMigration.shouldRun(alreadyDone = false))
        assertFalse(WorkerRenameMigration.shouldRun(alreadyDone = true))
    }

    @Test
    fun coversEveryWorkerUniqueNameExactlyOnce() {
        assertEquals(
            listOf(
                "CoreUpdateWork",
                "LibraryIndexWork",
                "SaveSyncWork",
                "SaveSyncWorkPeriodic",
                "CacheCleanerWork",
                "ChannelUpdateWork",
            ),
            WorkerRenameMigration.UNIQUE_WORK_NAMES,
        )
        assertEquals(
            WorkerRenameMigration.UNIQUE_WORK_NAMES.size,
            WorkerRenameMigration.UNIQUE_WORK_NAMES.toSet().size,
        )
    }
}
