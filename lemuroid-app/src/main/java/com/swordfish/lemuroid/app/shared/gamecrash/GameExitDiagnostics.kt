package com.swordfish.lemuroid.app.shared.gamecrash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.AtomicFile
import java.io.File

// Small, private cross-process breadcrumb. Never store ROM names, paths or game data.
internal object GameExitDiagnostics {
    private fun launchFile(context: Context) = AtomicFile(File(context.filesDir, "game-launch-diagnostic"))

    private fun stageFile(context: Context) = AtomicFile(File(context.filesDir, "game-stage-diagnostic"))

    private fun lastLaunchFile(context: Context) = AtomicFile(File(context.filesDir, "game-last-launch-diagnostic"))

    private fun outcomeFile(context: Context) = AtomicFile(File(context.filesDir, "game-outcome-diagnostic"))

    fun begin(
        context: Context,
        timestamp: Long,
    ) {
        write(launchFile(context), timestamp.toString())
        write(lastLaunchFile(context), timestamp.toString())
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

    fun outcome(
        context: Context,
        message: String,
    ) {
        write(outcomeFile(context), "${System.currentTimeMillis()}\n${message.take(240)}")
    }

    // Full Java-error breadcrumb: exception, message, top frames, thread and
    // system/core when known. Paths are stripped so ROM locations never leak.
    fun recordJavaError(
        context: Context,
        exception: Throwable,
        systemInfo: String,
    ) {
        val previousStage =
            read(stageFile(context))?.split("\n", limit = 2)?.getOrNull(1).orEmpty()
        write(
            stageFile(context),
            "${System.currentTimeMillis()}\n${formatJavaError(exception, systemInfo, previousStage)}",
        )
    }

    fun formatJavaError(
        exception: Throwable,
        systemInfo: String,
        previousStage: String,
    ): String {
        val message =
            exception.message
                .orEmpty()
                .replace(Regex("""(/[^\s:]+)+"""), "<path>")
                .replace("\n", " ")
                .take(200)
        val frames =
            exception.stackTrace
                .take(5)
                .joinToString(" <- ") { frame ->
                    "${frame.className.substringAfterLast('.')}.${frame.methodName}:${frame.lineNumber}"
                }
        val cause =
            exception.cause
                ?.let { root ->
                    " cause=${root.javaClass.simpleName}: ${root.message.orEmpty().take(120)}"
                }.orEmpty()
        val report =
            "Java error: ${exception.javaClass.name}: $message$cause " +
                "thread=${Thread.currentThread().name} system=$systemInfo " +
                "at $frames previousStage=$previousStage"
        return report.take(1200)
    }

    // Independent of Activity.onActivityResult, including an ordinary-looking return to the library.
    // Called on Dispatchers.IO by Settings. Show recent exits separately rather than assuming a cause.
    fun manualReport(context: Context): String =
        buildString {
            val startedAt = read(lastLaunchFile(context))?.toLongOrNull() ?: startedAt(context)
            append("ApexRGS manual game diagnostics\n")
            append("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n")
            append("ABI: ${Build.SUPPORTED_ABIS.joinToString()}\n")
            append("Last launch timestamp: $startedAt\n")
            val stage = read(stageFile(context))?.split("\n", limit = 2)
            val stageTime = stage?.firstOrNull()?.toLongOrNull() ?: 0L
            append("Last native stage: ${stage?.getOrNull(1) ?: "Not recorded"}\n")
            append("Stage timestamp: $stageTime\n")
            val outcome = read(outcomeFile(context))?.split("\n", limit = 2)
            val outcomeTime = outcome?.firstOrNull()?.toLongOrNull() ?: 0L
            if (outcomeTime > 0 && outcomeTime >= startedAt) {
                append("Activity/service outcome: ${outcome?.getOrNull(1).orEmpty()}\n")
            } else {
                append("Activity/service outcome: not recorded for the last launch\n")
            }
            if (Build.VERSION.SDK_INT >= 30) {
                appendRecentExits(context, startedAt)
            } else {
                append("Android process exit history requires Android 11 or later.\n")
            }
        }.trimEnd()

    @androidx.annotation.RequiresApi(30)
    private fun StringBuilder.appendRecentExits(
        context: Context,
        startedAt: Long,
    ) {
        val manager = context.getSystemService(ActivityManager::class.java)
        val exits =
            runCatching {
                manager?.getHistoricalProcessExitReasons(context.packageName, 0, 30)
                    .orEmpty()
                    .filter { it.processName == "${context.packageName}:game" }
                    .sortedByDescending { it.timestamp }
                    .take(3)
            }.getOrDefault(emptyList())
        if (exits.isEmpty()) {
            append("\nAndroid has no recent game-process exit record.\n")
        }
        exits.forEach { exit ->
            val match = startedAt > 0 && exit.timestamp >= startedAt
            append("\nExit timestamp: ${exit.timestamp} (since last launch: $match)\n")
            append("Reason: ${exit.reason}, status: ${exit.status}\n")
            append("PSS: ${exit.pss} KiB; RSS: ${exit.rss} KiB\n")
            val summary = exit.processStateSummary?.toString(Charsets.UTF_8)
            if (!summary.isNullOrBlank()) append("Android stage: $summary\n")
            if (Build.VERSION.SDK_INT >= 31 &&
                (
                    exit.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                        (exit.reason == ApplicationExitInfo.REASON_SIGNALED && exit.status == 11)
                )
            ) {
                val trace = runCatching { exit.traceInputStream?.use(NativeCrashTrace::summarize) }.getOrNull()
                append(trace ?: "Native backtrace unavailable")
                append("\n")
            }
        }
    }

    // True when the most recent game-process exit was a native crash whose
    // recorded stage was Play! (PS2). Used to force PS2 safe mode next launch.
    fun previousPlayNativeCrash(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        val manager = context.getSystemService(ActivityManager::class.java) ?: return false
        val exit =
            runCatching {
                manager.getHistoricalProcessExitReasons(context.packageName, 0, 30)
                    .orEmpty()
                    .filter { it.processName == "${context.packageName}:game" }
                    .maxByOrNull { it.timestamp }
            }.getOrNull() ?: return false
        val nativeCrash =
            exit.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                (exit.reason == ApplicationExitInfo.REASON_SIGNALED && exit.status == 11)
        if (!nativeCrash) return false
        val summary = exit.processStateSummary?.toString(Charsets.UTF_8).orEmpty()
        return summary.contains("Play!")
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
                val bytes = ByteArray(4096)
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
