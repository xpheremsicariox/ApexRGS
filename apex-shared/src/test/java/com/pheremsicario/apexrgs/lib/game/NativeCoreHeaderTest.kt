package com.pheremsicario.apexrgs.lib.game

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeCoreHeaderTest {
    @Test
    fun acceptsOnlyMatchingSharedLibraryArchitecture() {
        val header = ByteArray(20)
        byteArrayOf(0x7f, 0x45, 0x4c, 0x46, 2, 1, 1).copyInto(header)
        header[16] = 3
        header[18] = 183.toByte()
        assertTrue(NativeCoreHeader.matches(header, "arm64-v8a"))
        assertFalse(NativeCoreHeader.matches(header, "armeabi-v7a"))
        assertFalse(NativeCoreHeader.matches(header, "x86_64"))
        header[6] = 0
        assertFalse(NativeCoreHeader.matches(header, "arm64-v8a"))
        header[6] = 1
        header[16] = 2
        assertFalse(NativeCoreHeader.matches(header, "arm64-v8a"))
        assertFalse(NativeCoreHeader.matches(ByteArray(0), "arm64-v8a"))
    }
}
