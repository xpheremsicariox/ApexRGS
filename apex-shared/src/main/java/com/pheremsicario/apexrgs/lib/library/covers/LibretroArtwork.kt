package com.pheremsicario.apexrgs.lib.library.covers

import java.net.URLEncoder

object LibretroArtwork {
    private const val ROOT = "https://raw.githubusercontent.com/libretro-thumbnails/"
    private const val OLD_HOST = "thumbnails.libretro.com/"
    private const val BOX_ART = "/Named_Boxarts/"
    private val unsupported = Regex("[&*/:`<>?\\\\|]")

    fun boxArt(
        system: String,
        title: String,
    ): String {
        val repo = system.replace(' ', '_')
        val name = URLEncoder.encode(title.replace(unsupported, "_"), "UTF-8").replace("+", "%20")
        return "$ROOT$repo/master$BOX_ART$name.png"
    }

    /** Older library rows stored raw titles, including spaces and literal # and % characters. */
    fun resolve(url: String?): String? {
        if (url == null) return null
        if (!url.startsWith("http://$OLD_HOST") && !url.startsWith("https://$OLD_HOST")) return url
        val path = url.substringAfter(OLD_HOST)
        if (!path.contains(BOX_ART) || !path.endsWith(".png")) return url
        return boxArt(path.substringBefore(BOX_ART), path.substringAfter(BOX_ART).removeSuffix(".png"))
    }

    fun titleScreen(url: String): String? {
        if (!url.startsWith(ROOT) || !url.contains(BOX_ART)) return null
        return url.replace(BOX_ART, "/Named_Titles/")
    }
}
