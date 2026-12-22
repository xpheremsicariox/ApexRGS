package com.swordfish.lemuroid.app.shared.gamecrash

import android.content.Context
import android.os.Build
import android.util.AtomicFile
import java.io.File

// Small, private cross-process breadcrumb. Never store ROM names, paths or game data.
internal object GameExitDiagnostics {
    private fun launchFile(context: Context) = AtomicFile(File(context.filesDir, "game-launch-diagnostic"))

    private fun stageFile(context: Context) = AtomicFile(File(context.filesDir, "game-stage-diagnostic"))

    fun begin(
        context: Context,
        timestamp: Long,
    ) {
        write(launchFile(context), timestamp.toString())
    }

    fun startedAt(context: Context): Long = read(launchFile(context))?.toLongOrNull() ?: 0L

    fun clearLaunch(context: Context) {
        runCatching { launchFile(context).delete() }
    }

    fun record(
        context: Context,
        stage: String,
    ) {
        write(stageFile(context), "${System.currentTimeMillis()}\n${stage.take(240)}")
    }

    fun detail(
        context: Context,
        startedAt: Long,
    ): String =
        buildString {
            append("ApexRGS game exited unexpectedly.\n")
            append("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n")
            append("ABI: ${Build.SUPPORTED_ABIS.joinToString()}\n")
            val stage = read(stageFile(context))?.split("\n", limit = 2)
            val timestamp = stage?.firstOrNull()?.toLongOrNull()
            if (startedAt > 0 && timestamp != null && timestamp >= startedAt) {
                append("Last recorded stage: ${stage.getOrNull(1).orEmpty()}\n")
            } else {
                append("No matching game stage was recorded.\n")
            }
            if (startedAt > 0) {
                append("Elapsed: ${(System.currentTimeMillis() - startedAt).coerceAtLeast(0) / 1000} seconds\n")
            }
            append("If Android exit details are absent, the reason has not been identified.")
        }

    private fun read(file: AtomicFile): String? =
        runCatching {
            file.openRead().use { input ->
                val bytes = ByteArray(1024)
                val count = input.read(bytes)
                if (count > 0) bytes.decodeToString(0, count) else null
            }
        }.getOrNull()

    @Synchronized
    private fun write(
        file: AtomicFile,
        text: String,
    ) {
        runCatching {
            val stream = file.startWrite()
            try {
                stream.write(text.toByteArray(Charsets.UTF_8))
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                throw e
            }
        }
    }
}
