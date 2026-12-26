package com.pheremsicario.apexrgs.app.shared.gamecrash

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameExitDiagnosticsTest {
    @Test
    fun javaErrorReportNamesExceptionMessageFramesAndSystem() {
        val error = IllegalStateException("Game is not loaded.")
        val report =
            GameExitDiagnostics.formatJavaError(
                error,
                "psp/PPSSPP",
                "Preparing PPSSPP view",
            )
        assertTrue(report.contains("java.lang.IllegalStateException"))
        assertTrue(report.contains("Game is not loaded."))
        assertTrue(report.contains("system=psp/PPSSPP"))
        assertTrue(report.contains("previousStage=Preparing PPSSPP view"))
        assertTrue(report.contains("GameExitDiagnosticsTest"))
    }

    @Test
    fun javaErrorReportStripsPathsFromMessage() {
        val error = IllegalStateException("Failed /storage/emulated/0/ROMs/secret.iso now")
        val report = GameExitDiagnostics.formatJavaError(error, "psp/PPSSPP", "")
        assertFalse(report.contains("/storage"))
        assertFalse(report.contains("secret.iso"))
        assertTrue(report.contains("<path>"))
    }
}
