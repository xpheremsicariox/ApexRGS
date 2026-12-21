package com.swordfish.lemuroid.app.shared.game

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.library.SystemID
import java.io.File

/** Explicit targets keep the temporary read grant scoped to one game and one emulator. */
internal object PlayStationLauncher {
    private const val PLAY = "com.virtualapplications.play"
    private const val APS3E = "aenu.aps3e"

    fun launch(
        activity: Activity,
        system: SystemID,
        fileUri: String,
    ): Boolean {
        val original = Uri.parse(fileUri)
        try {
            val uri =
                when (original.scheme) {
                    "content" -> original
                    "file" -> {
                        val file = File(requireNotNull(original.path))
                        FileProvider.getUriForFile(activity, "${activity.packageName}.roms", file)
                    }
                    else -> throw IllegalArgumentException("Unsupported ROM location")
                }

            val intents =
                when (system) {
                    SystemID.PS2 ->
                        listOf(
                            Intent(Intent.ACTION_VIEW)
                                .setClassName(PLAY, "$PLAY.MainActivity")
                                .setDataAndType(uri, "application/octet-stream"),
                        )

                    SystemID.PS3 ->
                        listOf(APS3E, "$APS3E.premium").map { target ->
                            // aPS3e reads the string extra. ClipData carries the Android URI grant.
                            Intent("aenu.intent.action.APS3E")
                                .setClassName(target, "$APS3E.EmulatorActivity")
                                .putExtra("iso_uri", uri.toString())
                                .apply { clipData = ClipData.newRawUri("ISO", uri) }
                        }

                    else -> return false
                }
            for (intent in intents) {
                try {
                    activity.startActivity(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    return true
                } catch (_: ActivityNotFoundException) {
                    // Try the next supported edition.
                }
            }
            val message = if (system == SystemID.PS2) R.string.install_play_ps2 else R.string.install_aps3e
            activity.displayToast(message, Toast.LENGTH_LONG)
        } catch (_: SecurityException) {
            activity.displayToast(R.string.playstation_folder_access, Toast.LENGTH_LONG)
        } catch (_: IllegalArgumentException) {
            activity.displayToast(R.string.playstation_folder_access, Toast.LENGTH_LONG)
        }
        return false
    }
}
