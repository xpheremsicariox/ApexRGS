package com.pheremsicario.apexrgs.app.mobile.shared.compose.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColorScheme =
    lightColorScheme(
        primary = md_theme_light_primary,
        onPrimary = md_theme_light_onPrimary,
        primaryContainer = md_theme_light_primaryContainer,
        onPrimaryContainer = md_theme_light_onPrimaryContainer,
        secondary = md_theme_light_secondary,
        onSecondary = md_theme_light_onSecondary,
        secondaryContainer = md_theme_light_secondaryContainer,
        onSecondaryContainer = md_theme_light_onSecondaryContainer,
        tertiary = md_theme_light_tertiary,
        onTertiary = md_theme_light_onTertiary,
        tertiaryContainer = md_theme_light_tertiaryContainer,
        onTertiaryContainer = md_theme_light_onTertiaryContainer,
        error = md_theme_light_error,
        errorContainer = md_theme_light_errorContainer,
        onError = md_theme_light_onError,
        onErrorContainer = md_theme_light_onErrorContainer,
        background = md_theme_light_background,
        onBackground = md_theme_light_onBackground,
        surface = md_theme_light_surface,
        onSurface = md_theme_light_onSurface,
        surfaceVariant = md_theme_light_surfaceVariant,
        onSurfaceVariant = md_theme_light_onSurfaceVariant,
        outline = md_theme_light_outline,
        inverseOnSurface = md_theme_light_inverseOnSurface,
        inverseSurface = md_theme_light_inverseSurface,
        inversePrimary = md_theme_light_inversePrimary,
        surfaceTint = md_theme_light_surfaceTint,
        outlineVariant = md_theme_light_outlineVariant,
        scrim = md_theme_light_scrim,
    )

private val DarkColorScheme =
    darkColorScheme(
        primary = md_theme_dark_primary,
        onPrimary = md_theme_dark_onPrimary,
        primaryContainer = md_theme_dark_primaryContainer,
        onPrimaryContainer = md_theme_dark_onPrimaryContainer,
        secondary = md_theme_dark_secondary,
        onSecondary = md_theme_dark_onSecondary,
        secondaryContainer = md_theme_dark_secondaryContainer,
        onSecondaryContainer = md_theme_dark_onSecondaryContainer,
        tertiary = md_theme_dark_tertiary,
        onTertiary = md_theme_dark_onTertiary,
        tertiaryContainer = md_theme_dark_tertiaryContainer,
        onTertiaryContainer = md_theme_dark_onTertiaryContainer,
        error = md_theme_dark_error,
        errorContainer = md_theme_dark_errorContainer,
        onError = md_theme_dark_onError,
        onErrorContainer = md_theme_dark_onErrorContainer,
        background = md_theme_dark_background,
        onBackground = md_theme_dark_onBackground,
        surface = md_theme_dark_surface,
        onSurface = md_theme_dark_onSurface,
        surfaceVariant = md_theme_dark_surfaceVariant,
        onSurfaceVariant = md_theme_dark_onSurfaceVariant,
        outline = md_theme_dark_outline,
        inverseOnSurface = md_theme_dark_inverseOnSurface,
        inverseSurface = md_theme_dark_inverseSurface,
        inversePrimary = md_theme_dark_inversePrimary,
        surfaceTint = md_theme_dark_surfaceTint,
        outlineVariant = md_theme_dark_outlineVariant,
        scrim = md_theme_dark_scrim,
    )

@Composable
fun AppTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    // One look: black/crimson. No accent picker, no dynamic color.
    val colors = if (darkTheme) apexColors(Color(0xFFE1062C)) else LightColorScheme

    // Sans everywhere, bold italic display/title/label type like the
    // sample. No serif, no monospace: a device serif default was
    // leaking into styles this theme did not name before.
    val base = Typography()

    fun display(style: androidx.compose.ui.text.TextStyle) =
        style.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.ExtraBold,
            fontStyle = FontStyle.Italic,
            letterSpacing = 0.sp,
        )

    fun title(style: androidx.compose.ui.text.TextStyle) =
        style.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic,
            letterSpacing = 0.sp,
        )

    fun body(style: androidx.compose.ui.text.TextStyle) =
        style.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium)

    fun label(style: androidx.compose.ui.text.TextStyle) =
        style.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
    val typography =
        base.copy(
            displayLarge = display(base.displayLarge),
            displayMedium = display(base.displayMedium),
            displaySmall = display(base.displaySmall),
            headlineLarge = display(base.headlineLarge),
            headlineMedium = display(base.headlineMedium),
            headlineSmall = display(base.headlineSmall),
            titleLarge = title(base.titleLarge),
            titleMedium = title(base.titleMedium),
            titleSmall = title(base.titleSmall),
            bodyLarge = body(base.bodyLarge),
            bodyMedium = body(base.bodyMedium),
            bodySmall = body(base.bodySmall),
            labelLarge = label(base.labelLarge),
            labelMedium = label(base.labelMedium),
            labelSmall = label(base.labelSmall),
        )
    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        shapes =
            Shapes(
                extraSmall = CutCornerShape(4.dp),
                small = CutCornerShape(6.dp),
                medium = CutCornerShape(8.dp),
                large = CutCornerShape(10.dp),
                extraLarge = CutCornerShape(8.dp),
            ),
    ) {
        content()
    }
}

private fun apexColors(accent: Color): androidx.compose.material3.ColorScheme {
    // Keep button labels legible on both bright and dark accent colors.
    val ink = Color(0xFF050505)
    val panel = Color(0xFF171014)
    val text = Color(0xFFFFFFFF)
    val tint = lerp(ink, accent, 0.10f)
    return DarkColorScheme.copy(
        primary = accent,
        onPrimary = if (accent.luminance() > 0.18f) ink else text,
        primaryContainer = tint,
        onPrimaryContainer = text,
        secondary = Color(0xFFC9B8BC),
        onSecondary = text,
        secondaryContainer = panel,
        onSecondaryContainer = text,
        background = ink,
        onBackground = text,
        surface = ink,
        onSurface = text,
        surfaceVariant = panel,
        onSurfaceVariant = Color(0xFFC9B8BC),
        surfaceTint = ink,
        outline = Color(0xFFB03A4B),
        outlineVariant = Color(0xFF7A1E2E),
        surfaceContainerLowest = Color(0xFF000000),
        surfaceContainerLow = Color(0xFF0A0507),
        surfaceContainer = panel,
        surfaceContainerHigh = Color(0xFF241318),
        surfaceContainerHighest = Color(0xFF2E1A20),
        tertiary = Color(0xFFFF5C73),
        onTertiary = Color(0xFF2A050C),
        tertiaryContainer = Color(0xFF5A1622),
        onTertiaryContainer = Color(0xFFFFD9DE),
        inverseSurface = text,
        inverseOnSurface = Color(0xFF050203),
        inversePrimary = accent,
        surfaceDim = Color(0xFF050203),
        surfaceBright = Color(0xFF2E1A20),
    )
}
