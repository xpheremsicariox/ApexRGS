package com.pheremsicario.apexrgs.app.mobile.feature.shortcuts

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.os.Build
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Scale
import com.pheremsicario.apexrgs.app.shared.covers.CoverUtils
import com.pheremsicario.apexrgs.app.shared.deeplink.DeepLink
import com.pheremsicario.apexrgs.common.bitmap.cropToSquare
import com.pheremsicario.apexrgs.common.bitmap.toBitmap
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ShortcutsGenerator(private val appContext: Context) {
    suspend fun pinShortcutForGame(game: Game) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }

        val shortcutManager = appContext.getSystemService(ShortcutManager::class.java)!!
        val bitmap = retrieveBitmap(game)

        val shortcutInfo =
            ShortcutInfo.Builder(appContext, "game_${game.id}")
                .setShortLabel(game.displayName())
                .setLongLabel(game.displayName())
                .setIntent(DeepLink.launchIntentForGame(appContext, game))
                .setIcon(Icon.createWithBitmap(bitmap))
                .build()

        shortcutManager.requestPinShortcut(shortcutInfo, null)
    }

    private suspend fun retrieveBitmap(game: Game): Bitmap =
        withContext(Dispatchers.Default) {
            val size = getDesiredIconSize()
            val request =
                ImageRequest.Builder(appContext)
                    .data(game.displayCoverUrl())
                    .size(size, size)
                    .scale(Scale.FIT)
                    .allowHardware(false)
                    .build()
            val drawable = appContext.imageLoader.execute(request).drawable
            val bitmap = (drawable as? BitmapDrawable)?.bitmap
            if (bitmap == null) {
                CoverUtils.getFallbackDrawable(game).toBitmap(size, size)
            } else {
                Bitmap.createScaledBitmap(bitmap.cropToSquare(), size, size, true)
            }
        }

    private fun getDesiredIconSize(): Int {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager?
        return am?.launcherLargeIconSize ?: 256
    }

    fun supportShortcuts(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return false
        }

        val shortcutManager = appContext.getSystemService(ShortcutManager::class.java)!!
        return shortcutManager.isRequestPinShortcutSupported
    }
}
