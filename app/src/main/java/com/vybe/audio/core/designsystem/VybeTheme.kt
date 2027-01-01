package com.vybe.audio.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.vybe.audio.core.model.CustomThemeConfig
import com.vybe.audio.core.model.VybeThemeMode

object VybePalette {
    val PureBlack = Color(0xFF050505)
    val Obsidian = Color(0xFF090909)
    val Graphite = Color(0xFF121212)
    val DarkSurface = Color(0xFF191919)
    val ElevatedSurface = Color(0xFF222222)
    val BorderHairline = Color(0xFF2C2C2C)
    val MetallicGray = Color(0xFF858585)
    val Silver = Color(0xFFC7C7C7)
    val PureWhite = Color(0xFFF5F5F5)

    // Subtle metallic titanium tones
    val TitaniumBg = Color(0xFF0A0B0C)
    val TitaniumSurface = Color(0xFF151719)
    val TitaniumElevated = Color(0xFF202327)
    val TitaniumAccent = Color(0xFFD6DAE0)
}

@Immutable
data class VybeColors(
    val background: Color,
    val obsidian: Color,
    val surface: Color,
    val elevatedSurface: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val onAccent: Color,
    val ambientGlow: Color
)

val LocalVybeColors = staticCompositionLocalOf {
    VybeColors(
        background = VybePalette.PureBlack,
        obsidian = VybePalette.Obsidian,
        surface = VybePalette.DarkSurface,
        elevatedSurface = VybePalette.ElevatedSurface,
        border = VybePalette.BorderHairline,
        textPrimary = VybePalette.PureWhite,
        textSecondary = VybePalette.Silver,
        textTertiary = VybePalette.MetallicGray,
        accent = VybePalette.PureWhite,
        onAccent = VybePalette.PureBlack,
        ambientGlow = Color(0xFF1A1A1A)
    )
}

fun resolveVybeColors(
    mode: VybeThemeMode,
    custom: CustomThemeConfig,
    dynamicDominant: Color?
): VybeColors = when (mode) {
    VybeThemeMode.OBSIDIAN -> VybeColors(
        background = VybePalette.PureBlack,
        obsidian = VybePalette.Obsidian,
        surface = VybePalette.DarkSurface,
        elevatedSurface = VybePalette.ElevatedSurface,
        border = Color(0xFF262626),
        textPrimary = VybePalette.PureWhite,
        textSecondary = VybePalette.Silver,
        textTertiary = VybePalette.MetallicGray,
        accent = VybePalette.PureWhite,
        onAccent = VybePalette.PureBlack,
        ambientGlow = Color(0xFF181818)
    )
    VybeThemeMode.GRAPHITE -> VybeColors(
        background = VybePalette.Graphite,
        obsidian = Color(0xFF161616),
        surface = Color(0xFF1E1E1E),
        elevatedSurface = Color(0xFF282828),
        border = Color(0xFF343434),
        textPrimary = Color(0xFFF0F0F0),
        textSecondary = Color(0xFFBDBDBD),
        textTertiary = Color(0xFF8C8C8C),
        accent = Color(0xFFE0E0E0),
        onAccent = Color(0xFF111111),
        ambientGlow = Color(0xFF262626)
    )
    VybeThemeMode.TITANIUM -> VybeColors(
        background = VybePalette.TitaniumBg,
        obsidian = Color(0xFF0E1012),
        surface = VybePalette.TitaniumSurface,
        elevatedSurface = VybePalette.TitaniumElevated,
        border = Color(0xFF31353B),
        textPrimary = Color(0xFFF4F6F8),
        textSecondary = Color(0xFFB8BEC7),
        textTertiary = Color(0xFF7D8590),
        accent = VybePalette.TitaniumAccent,
        onAccent = Color(0xFF0A0B0C),
        ambientGlow = Color(0xFF1C2026)
    )
    VybeThemeMode.MIDNIGHT -> VybeColors(
        background = Color(0xFF020202),
        obsidian = Color(0xFF050505),
        surface = Color(0xFF0D0D0D),
        elevatedSurface = Color(0xFF161616),
        border = Color(0xFF1F1F1F),
        textPrimary = Color(0xFFEAEAEA),
        textSecondary = Color(0xFFA8A8A8),
        textTertiary = Color(0xFF6B6B6B),
        accent = Color(0xFFD9D9D9),
        onAccent = Color(0xFF020202),
        ambientGlow = Color(0xFF0E0E0E)
    )
    VybeThemeMode.DYNAMIC_ARTWORK -> {
        val tint = dynamicDominant ?: Color(0xFF2A2A2A)
        val mutedTint = Color(
            red = (tint.red * 0.16f + 0.03f).coerceIn(0f, 1f),
            green = (tint.green * 0.16f + 0.03f).coerceIn(0f, 1f),
            blue = (tint.blue * 0.16f + 0.03f).coerceIn(0f, 1f),
            alpha = 1f
        )
        val elevated = Color(
            red = (tint.red * 0.22f + 0.09f).coerceIn(0f, 1f),
            green = (tint.green * 0.22f + 0.09f).coerceIn(0f, 1f),
            blue = (tint.blue * 0.22f + 0.09f).coerceIn(0f, 1f),
            alpha = 1f
        )
        VybeColors(
            background = mutedTint,
            obsidian = mutedTint.copy(alpha = 0.92f),
            surface = Color(0xFF141414).copy(alpha = 0.88f),
            elevatedSurface = elevated,
            border = Color(0x33FFFFFF),
            textPrimary = VybePalette.PureWhite,
            textSecondary = Color(0xFFD4D4D4),
            textTertiary = Color(0xFF969696),
            accent = VybePalette.PureWhite,
            onAccent = VybePalette.PureBlack,
            ambientGlow = tint.copy(alpha = 0.35f)
        )
    }
    VybeThemeMode.CUSTOM -> {
        val bg = Color(custom.backgroundHex)
        val surf = Color(custom.surfaceHex)
        val txt = Color(custom.textHex)
        val acc = Color(custom.accentHex)
        VybeColors(
            background = bg,
            obsidian = bg,
            surface = surf,
            elevatedSurface = Color(
                red = (surf.red + 0.06f).coerceIn(0f, 1f),
                green = (surf.green + 0.06f).coerceIn(0f, 1f),
                blue = (surf.blue + 0.06f).coerceIn(0f, 1f),
                alpha = 1f
            ),
            border = txt.copy(alpha = 0.14f),
            textPrimary = txt,
            textSecondary = txt.copy(alpha = 0.72f),
            textTertiary = txt.copy(alpha = 0.48f),
            accent = acc,
            onAccent = bg,
            ambientGlow = acc.copy(alpha = 0.20f * custom.visualIntensity)
        )
    }
}

val VybeTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-1.0).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.8.sp
    )
)

@Composable
fun VybeTheme(
    themeMode: VybeThemeMode = VybeThemeMode.OBSIDIAN,
    customTheme: CustomThemeConfig = CustomThemeConfig(),
    dynamicDominantColor: Color? = null,
    animationDurationMs: Int = 350,
    content: @Composable () -> Unit
) {
    val target = resolveVybeColors(themeMode, customTheme, dynamicDominantColor)
    val spec = tween<Color>(durationMillis = animationDurationMs)

    val animated = VybeColors(
        background = animateColorAsState(target.background, spec, label = "bg").value,
        obsidian = animateColorAsState(target.obsidian, spec, label = "obs").value,
        surface = animateColorAsState(target.surface, spec, label = "surf").value,
        elevatedSurface = animateColorAsState(target.elevatedSurface, spec, label = "elev").value,
        border = animateColorAsState(target.border, spec, label = "brd").value,
        textPrimary = animateColorAsState(target.textPrimary, spec, label = "tp").value,
        textSecondary = animateColorAsState(target.textSecondary, spec, label = "ts").value,
        textTertiary = animateColorAsState(target.textTertiary, spec, label = "tt").value,
        accent = animateColorAsState(target.accent, spec, label = "acc").value,
        onAccent = animateColorAsState(target.onAccent, spec, label = "oacc").value,
        ambientGlow = animateColorAsState(target.ambientGlow, spec, label = "glow").value
    )

    val materialScheme: ColorScheme = darkColorScheme(
        primary = animated.accent,
        onPrimary = animated.onAccent,
        secondary = animated.textSecondary,
        onSecondary = animated.background,
        background = animated.background,
        onBackground = animated.textPrimary,
        surface = animated.surface,
        onSurface = animated.textPrimary,
        surfaceVariant = animated.elevatedSurface,
        onSurfaceVariant = animated.textSecondary,
        outline = animated.border
    )

    CompositionLocalProvider(LocalVybeColors provides animated) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = VybeTypography,
            content = content
        )
    }
}

object VybeThemeAccess {
    val colors: VybeColors
        @Composable get() = LocalVybeColors.current
}
