package com.pheremsicario.apexrgs.app.shared.gamecrash

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeCrashTraceTest {
    @Test
    fun selectsCrashingThreadAndRedactsDirectory() {
        val frame = scalar(1, 42) + field(4, "Boot".toByteArray()) + field(6, "/private/libexample.so".toByteArray())
        val thread = field(2, "GLThread".toByteArray()) + field(4, frame)
        val other = field(2, "OtherThread".toByteArray())
        val entries = field(16, scalar(1, 9) + field(2, other)) + field(16, scalar(1, 7) + field(2, thread))
        val trace = entries + scalar(6, 7)
        val report = NativeCrashTrace.summarize(trace.inputStream()).orEmpty()

        assertTrue(report.contains("GLThread"))
        assertTrue(report.contains("0x2a libexample.so (Boot+0)"))
        assertFalse(report.contains("/private"))
        assertFalse(report.contains("OtherThread"))
    }

    @Test
    fun returnsNullWithoutCrashThread() {
        assertNull(NativeCrashTrace.summarize(byteArrayOf().inputStream()))
    }

    private fun scalar(
        number: Int,
        value: Int,
    ) = varint(number shl 3) + varint(value)

    private fun field(
        number: Int,
        value: ByteArray,
    ) = varint((number shl 3) or 2) + varint(value.size) + value

    private fun varint(value: Int): ByteArray =
        if (value < 128) {
            byteArrayOf(value.toByte())
        } else {
            byteArrayOf(((value and 127) or 128).toByte()) + varint(value ushr 7)
        }
}
