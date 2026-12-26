package com.pheremsicario.apexrgs.lib.saves

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipException
import kotlin.random.Random

class StateCodecTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val file by lazy { folder.newFile("game.state") }
    private val bytes = Random(17).nextBytes(256 * 1024 + 11)

    private fun read(limit: Long = 1024 * 1024) = file.inputStream().use { StateCodec.read(it, limit) }

    private fun legacyGzip() {
        GZIPOutputStream(file.outputStream()).use { it.write(bytes) }
    }

    @Test
    fun readsLegacyRawAndSingleByteStates() {
        for (data in listOf(bytes, byteArrayOf(0x1f), byteArrayOf(0x1f, 0))) {
            file.writeBytes(data)
            assertArrayEquals(data, read())
        }
    }

    @Test
    fun readsExistingGzipStatesAtTheExactSizeLimit() {
        legacyGzip()
        assertArrayEquals(bytes, read(bytes.size.toLong()))
    }

    @Test
    fun bothWriteModesProduceStandardGzipAndLeaveDescriptorOpenForAtomicCommit() {
        for (fast in listOf(true, false)) {
            file.outputStream().use { stream ->
                StateCodec.write(stream, bytes, fast)
                stream.fd.sync()
                assertTrue(stream.fd.valid())
            }
            assertArrayEquals(bytes, read())
            assertArrayEquals(bytes, GZIPInputStream(file.inputStream()).use { it.readBytes() })
        }
    }

    @Test
    fun highlyCompressibleDataStillFitsTheExpansionCheck() {
        val data = ByteArray(4 * 1024 * 1024)
        file.outputStream().use { StateCodec.write(it, data, false) }
        assertArrayEquals(data, read(data.size.toLong()))
    }

    @Test
    fun rejectsEmptyAndTruncatedInputs() {
        assertThrows(IOException::class.java) { read() }
        file.writeBytes(byteArrayOf(0x1f, 0x8b.toByte()))
        assertThrows(IOException::class.java) { read() }
        legacyGzip()
        file.writeBytes(file.readBytes().copyOf(100))
        assertThrows(IOException::class.java) { read() }
    }

    @Test
    fun checksCrcEvenWhenTheOutputExactlyFillsTheBuffer() {
        legacyGzip()
        val data = file.readBytes()
        data[data.size - 8] = (data[data.size - 8].toInt() xor 1).toByte()
        file.writeBytes(data)
        assertThrows(ZipException::class.java) { read() }
    }

    @Test
    fun rejectsForgedOrInconsistentLengths() {
        legacyGzip()
        val data = file.readBytes()
        for (size in listOf(0, -1, bytes.size - 1, bytes.size + 1, Int.MAX_VALUE)) {
            ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putInt(data.size - 4, size)
            file.writeBytes(data)
            assertThrows(IOException::class.java) { read() }
        }
    }

    @Test
    fun appliesSizeLimitToBothRawAndGzip() {
        file.writeBytes(bytes)
        assertThrows(ZipException::class.java) { read(1024L) }
        legacyGzip()
        assertThrows(ZipException::class.java) { read(1024L) }
    }
}
