package com.pheremsicario.apexrgs.app.shared.gamecrash

import java.io.ByteArrayOutputStream
import java.io.InputStream

// Reads only the crashed thread and its frames from Android's tombstone protobuf.
// https://android.googlesource.com/platform/system/core/+/refs/heads/main/debuggerd/proto/tombstone.proto
// No registers, raw memory, open file paths, or unrelated process logs are included.
internal object NativeCrashTrace {
    private const val MAX_BYTES = 8 * 1024 * 1024
    private const val MAX_FRAMES = 24

    fun summarize(input: InputStream): String? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0 || output.size() + count > MAX_BYTES) return null
            output.write(buffer, 0, count)
        }
        val root = Reader(output.toByteArray())
        var tid = 0L
        var signal = ""
        val threads = mutableListOf<Reader>()
        while (root.hasNext()) {
            val field = root.next()
            when (field.number) {
                6 -> tid = field.value
                10 -> signal = field.message?.let(::signalName).orEmpty()
                16 -> field.message?.let { threads.add(it) }
            }
        }
        if (tid == 0L) return null
        for (entry in threads) {
            var id = 0L
            var thread: Reader? = null
            while (entry.hasNext()) {
                val field = entry.next()
                when (field.number) {
                    1 -> id = field.value
                    2 -> thread = field.message
                }
            }
            if (id == tid && thread != null) return summarizeThread(thread, signal)
        }
        return null
    }

    private fun signalName(reader: Reader): String {
        var name = ""
        var code = ""
        while (reader.hasNext()) {
            val field = reader.next()
            when (field.number) {
                2 -> name = field.message?.asText().orEmpty()
                4 -> code = field.message?.asText().orEmpty()
            }
        }
        return listOf(name, code).filter { it.isNotBlank() }.joinToString(" / ")
    }

    private fun summarizeThread(
        reader: Reader,
        signal: String,
    ): String? {
        var name = ""
        val frames = mutableListOf<String>()
        while (reader.hasNext()) {
            val field = reader.next()
            when (field.number) {
                2 -> name = field.message?.asText().orEmpty()
                4 -> if (frames.size < MAX_FRAMES) field.message?.let { frames.add(frame(it)) }
            }
        }
        if (frames.isEmpty()) return null
        return buildString {
            if (signal.isNotBlank()) append("Signal: $signal\n")
            append("Thread: $name\nNative backtrace:\n")
            frames.forEachIndexed { index, frame -> append("#$index $frame\n") }
        }.trimEnd()
    }

    private fun frame(reader: Reader): String {
        var pc = 0L
        var function = ""
        var offset = 0L
        var library = ""
        var buildId = ""
        while (reader.hasNext()) {
            val field = reader.next()
            when (field.number) {
                1 -> pc = field.value
                4 -> function = field.message?.asText().orEmpty()
                5 -> offset = field.value
                6 -> library = field.message?.asText()?.substringAfterLast('/').orEmpty()
                8 -> buildId = field.message?.asText().orEmpty()
            }
        }
        return buildString {
            append("pc 0x${pc.toULong().toString(16)} ${library.ifBlank { "<unknown>" }}")
            if (function.isNotBlank()) append(" ($function+$offset)")
            if (buildId.isNotBlank()) append(" [BuildId: $buildId]")
        }
    }

    private data class Field(
        val number: Int,
        val value: Long = 0,
        val message: Reader? = null,
    )

    private class Reader(
        private val bytes: ByteArray,
        private var pos: Int = 0,
        private val end: Int = bytes.size,
    ) {
        fun hasNext() = pos < end

        fun asText(): String = bytes.decodeToString(pos, minOf(end, pos + 512))

        fun next(): Field {
            val tag = varint()
            val number = (tag ushr 3).toInt()
            require(number > 0)
            return when ((tag and 7).toInt()) {
                0 -> Field(number, value = varint())
                1 -> {
                    advance(8)
                    Field(number)
                }
                2 -> {
                    val length = varint()
                    require(length in 0..(end - pos).toLong())
                    val start = pos
                    advance(length.toInt())
                    Field(number, message = Reader(bytes, start, pos))
                }
                5 -> {
                    advance(4)
                    Field(number)
                }
                else -> error("Unsupported protobuf wire type")
            }
        }

        private fun advance(count: Int) {
            require(count in 0..(end - pos))
            pos += count
        }

        private fun varint(): Long {
            var result = 0L
            for (shift in 0..63 step 7) {
                require(pos < end)
                val byte = bytes[pos++].toInt() and 255
                if (shift == 63) require(byte <= 1)
                result = result or ((byte and 127).toLong() shl shift)
                if (byte and 128 == 0) return result
            }
            error("Invalid protobuf varint")
        }
    }
}
