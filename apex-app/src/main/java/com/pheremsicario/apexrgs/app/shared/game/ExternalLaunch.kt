package com.pheremsicario.apexrgs.app.shared.game

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import java.io.File

/**
 * Optional external-emulator fallback, PS2 only. Internal Play!
 * remains the default; this is a per-game user tap, never an
 * automatic redirect. Generic ACTION_VIEW chooser: no hardcoded
 * package or branding, and the receiving app may refuse external
 * intents entirely — the chooser result on the phone is the proof.
 * Only the one disc URI is granted, read-only, temporary. No file
 * copy, no upload. Apex overlay/menu/pads and saves do not carry
 * into the external app (stated in the confirm dialog).
 */
object ExternalLaunch {
    fun isSupported(game: Game): Boolean = game.systemId == SystemID.PS2.dbname

    /** Disc-image MIME types; octet-stream fallback keeps chooser generic. */
    fun mimeTypeFor(fileName: String): String =
        when (fileName.substringAfterLast('.', "").lowercase()) {
            "iso" -> "application/x-iso9660-image"
            "cue" -> "application/x-cue"
            "chd" -> "application/octet-stream"
            "cso", "isz", "bin", "elf" -> "application/octet-stream"
            else -> "application/octet-stream"
        }

    /**
     * Shareable content URI for the disc, or null when the stored
     * URI cannot be granted (unknown scheme / missing file).
     * SAF content:// URIs pass through; file:// paths go through
     * FileProvider so no raw path is exposed to other apps.
     */
    fun shareableUri(
        context: Context,
        game: Game,
    ): Uri? {
        val uri = Uri.parse(game.fileUri)
        return when (uri.scheme) {
            "content" -> uri
            "file" -> {
                val path = uri.path ?: return null
                val file = File(path)
                if (!file.isFile) return null
                runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                }.getOrNull()
            }
            else -> null
        }
    }

    /** Pure intent description, unit-tested without Android stubs. */
    data class ViewSpec(
        val mimeType: String,
        val grantRead: Boolean,
        val grantWrite: Boolean,
        val title: String,
    )

    fun viewSpec(fileName: String): ViewSpec =
        ViewSpec(
            mimeType = mimeTypeFor(fileName),
            grantRead = true,
            grantWrite = false,
            title = fileName,
        )

    fun buildViewIntent(
        uri: Uri,
        fileName: String,
    ): Intent {
        val spec = viewSpec(fileName)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, spec.mimeType)
            if (spec.grantRead) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Some emulators key disc detection off the display name.
            // No package/component set: generic chooser, any app that
            // claims the disc type may appear.
            putExtra(Intent.EXTRA_TITLE, spec.title)
        }
    }

    /** Returns true when a chooser was shown. */
    fun launch(
        context: Context,
        game: Game,
    ): Boolean {
        val uri = shareableUri(context, game)
        if (uri == null) {
            Toast
                .makeText(
                    context,
                    R.string.external_launch_unavailable,
                    Toast.LENGTH_LONG,
                ).show()
            return false
        }
        val chooser =
            Intent
                .createChooser(
                    buildViewIntent(uri, game.fileName),
                    context.getString(R.string.external_launch_chooser_title),
                ).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            Toast
                .makeText(
                    context,
                    R.string.external_launch_no_app,
                    Toast.LENGTH_LONG,
                ).show()
            false
        }
    }
}
