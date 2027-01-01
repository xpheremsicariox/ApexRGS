package com.pheremsicario.apexrgs.lib.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupGameKeysTest {
    private val release = "com.pheremsicario.apexrgs"
    private val debug = "$release.debug"
    private val legacy = "com.swordfish.lemuroid.debug"

    private fun key(id: String) =
        "ps2_disc|file:///storage/emulated/0/Android/data/$id/files/roms/ps2/$release/My%20Game.iso"

    @Test
    fun releaseRecognizesBothTestPackagesAndPreservesGameFolder() {
        assertEquals(listOf(key(debug), key(legacy)), previousGameKeys(key(release), release))
        assertEquals(listOf(key(legacy), key(release)), previousGameKeys(key(debug), debug))
    }

    @Test
    fun leavesSharedGamesAlone() {
        assertEquals(emptyList<String>(), previousGameKeys("n64|file:///sdcard/XGames/$release/rom.z64", release))
    }
}
