package com.undercover.vpn.shared.ui.theme.studio

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

@Serializable
enum class FontChoice {
    SERIF,
    MONO,
    SANS,
    SYSTEM,
    CUSTOM,
}

@Serializable
enum class SwitchStyle {
    SQUARE_DOSSIER,
    PILL_IOS,
    MINIMAL,
}

@Serializable
enum class ButtonStyle {
    SOLID,
    OUTLINED,
    SOFT_TONAL,
}

@Serializable
enum class BottomNavStyle {
    LINE_TABS,
    PILL_INDICATOR,
    FLOATING_BAR,
}

@Serializable
enum class DividerStyle {
    HAIRLINE,
    STRONG,
    NONE,
}

@Serializable
enum class BackgroundMode {
    SOLID,
    GRADIENT,
    DOT_GRID,
    SCANLINES,
}

@Serializable
enum class DensityMode {
    COMPACT,
    DEFAULT,
    COMFORTABLE,
}

@Serializable
data class ThemePaletteSpec(
    val primary: String = "#EDE7D9",
    val secondary: String = "#8FE3B0",
    val background: String = "#0C0C0C",
    val surface: String = "#0C0C0C",
    val surfaceContainer: String = "#141416",
    val onPrimary: String = "#08080A",
    val onBackground: String = "#EDE7D9",
    val onSurface: String = "#EDE7D9",
    val error: String = "#E55D5D",
    val dividerAlpha: Float = 0.15f,
)

@Serializable
data class ThemeShapeSpec(
    val buttonRadiusDp: Float = 0f,
    val cardRadiusDp: Float = 0f,
    val inputRadiusDp: Float = 0f,
    val chipRadiusDp: Float = 0f,
    val borderWidthDp: Float = 1f,
    val showBorders: Boolean = true,
)

@Serializable
data class ThemeTypographySpec(
    val headingFont: FontChoice = FontChoice.SERIF,
    val bodyFont: FontChoice = FontChoice.MONO,
    val fontScale: Float = 1.0f,
    val letterSpacingScale: Float = 1.0f,
    val uppercaseHeaders: Boolean = true,
    val customFontPath: String = "",
)

@Serializable
data class ThemeLayoutSpec(
    val screenPaddingDp: Float = 20f,
    val sectionSpacingDp: Float = 28f,
    val rowVerticalPaddingDp: Float = 14f,
    val density: DensityMode = DensityMode.DEFAULT,
)

@Serializable
data class ThemeComponentSpec(
    val switchStyle: SwitchStyle = SwitchStyle.SQUARE_DOSSIER,
    val buttonStyle: ButtonStyle = ButtonStyle.SOLID,
    val bottomNavStyle: BottomNavStyle = BottomNavStyle.LINE_TABS,
    val bottomNavLabels: Boolean = true,
    val dividerStyle: DividerStyle = DividerStyle.HAIRLINE,
)

@Serializable
data class ThemeBackgroundSpec(
    val mode: BackgroundMode = BackgroundMode.SOLID,
    val gradientEndHex: String = "#18181D",
    val patternAlpha: Float = 0.08f,
    val cardOpacity: Float = 1.0f,
    val imagePath: String = "",
    val imageDimAlpha: Float = 0.45f,
    val imageBlurDp: Float = 0f,
)

@Serializable
data class CustomThemeSpec(
    val schemaVersion: Int = 1,
    val id: String = "dossier-dark",
    val name: String = "Dossier Classic",
    val isDark: Boolean = true,
    val palette: ThemePaletteSpec = ThemePaletteSpec(),
    val shape: ThemeShapeSpec = ThemeShapeSpec(),
    val typography: ThemeTypographySpec = ThemeTypographySpec(),
    val layout: ThemeLayoutSpec = ThemeLayoutSpec(),
    val components: ThemeComponentSpec = ThemeComponentSpec(),
    val background: ThemeBackgroundSpec = ThemeBackgroundSpec(),
) {
    /**
     * Clamps numeric parameters to safe Apple-HIG-aligned bounds so user edits
     * cannot break legibility, spacing, or touch targets.
     */
    fun clamped(): CustomThemeSpec = copy(
        palette = palette.copy(
            primary = ThemeColorUtils.normalizeHex(palette.primary, "#EDE7D9"),
            secondary = ThemeColorUtils.normalizeHex(palette.secondary, "#8FE3B0"),
            background = ThemeColorUtils.normalizeHex(palette.background, "#0C0C0C"),
            surface = ThemeColorUtils.normalizeHex(palette.surface, "#0C0C0C"),
            surfaceContainer = ThemeColorUtils.normalizeHex(palette.surfaceContainer, "#141416"),
            onPrimary = ThemeColorUtils.normalizeHex(palette.onPrimary, "#08080A"),
            onBackground = ThemeColorUtils.normalizeHex(palette.onBackground, "#EDE7D9"),
            onSurface = ThemeColorUtils.normalizeHex(palette.onSurface, "#EDE7D9"),
            error = ThemeColorUtils.normalizeHex(palette.error, "#E55D5D"),
            dividerAlpha = palette.dividerAlpha.coerceIn(0.0f, 0.6f),
        ),
        shape = shape.copy(
            buttonRadiusDp = shape.buttonRadiusDp.coerceIn(0f, 28f),
            cardRadiusDp = shape.cardRadiusDp.coerceIn(0f, 28f),
            inputRadiusDp = shape.inputRadiusDp.coerceIn(0f, 24f),
            chipRadiusDp = shape.chipRadiusDp.coerceIn(0f, 20f),
            borderWidthDp = shape.borderWidthDp.coerceIn(0f, 3f),
        ),
        typography = typography.copy(
            fontScale = typography.fontScale.coerceIn(0.85f, 1.25f),
            letterSpacingScale = typography.letterSpacingScale.coerceIn(0f, 1.5f),
        ),
        layout = layout.copy(
            screenPaddingDp = layout.screenPaddingDp.coerceIn(14f, 28f),
            sectionSpacingDp = layout.sectionSpacingDp.coerceIn(16f, 40f),
            rowVerticalPaddingDp = layout.rowVerticalPaddingDp.coerceIn(10f, 20f),
        ),
        background = background.copy(
            gradientEndHex = ThemeColorUtils.normalizeHex(background.gradientEndHex, palette.surfaceContainer),
            patternAlpha = background.patternAlpha.coerceIn(0f, 0.25f),
            cardOpacity = background.cardOpacity.coerceIn(0.65f, 1.0f),
            imageDimAlpha = background.imageDimAlpha.coerceIn(0.0f, 0.9f),
            imageBlurDp = background.imageBlurDp.coerceIn(0f, 24f),
        ),
    )
}

object ThemeColorUtils {
    fun normalizeHex(input: String, fallback: String): String {
        val cleaned = input.trim().removePrefix("#").uppercase()
        return when {
            cleaned.length == 6 && cleaned.all { it in '0'..'9' || it in 'A'..'F' } -> "#$cleaned"
            cleaned.length == 8 && cleaned.all { it in '0'..'9' || it in 'A'..'F' } -> "#$cleaned"
            else -> fallback
        }
    }

    fun parseColor(hex: String, fallback: Color = Color(0xFFEDE7D9)): Color {
        val cleaned = hex.trim().removePrefix("#")
        return try {
            when (cleaned.length) {
                6 -> {
                    val rgb = cleaned.toLong(16)
                    Color(0xFF000000L or rgb)
                }
                8 -> {
                    val argb = cleaned.toLong(16)
                    Color(argb)
                }
                else -> fallback
            }
        } catch (_: Throwable) {
            fallback
        }
    }

    fun toHex(color: Color, includeAlpha: Boolean = false): String {
        val r = (color.red * 255f + 0.5f).toInt().coerceIn(0, 255)
        val g = (color.green * 255f + 0.5f).toInt().coerceIn(0, 255)
        val b = (color.blue * 255f + 0.5f).toInt().coerceIn(0, 255)
        return if (includeAlpha) {
            val a = (color.alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
            "#" + hex2(a) + hex2(r) + hex2(g) + hex2(b)
        } else {
            "#" + hex2(r) + hex2(g) + hex2(b)
        }
    }

    private fun hex2(v: Int): String {
        val chars = "0123456789ABCDEF"
        return "${chars[(v shr 4) and 0xF]}${chars[v and 0xF]}"
    }

    fun relativeLuminance(color: Color): Double {
        fun channel(c: Float): Double {
            val d = c.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun bestOnColor(background: Color): Color {
        val dark = Color(0xFF0A0A0C)
        val light = Color(0xFFF6F4EE)
        return if (contrastRatio(dark, background) >= contrastRatio(light, background)) dark else light
    }

    fun adjustLightness(color: Color, delta: Float): Color {
        return Color(
            red = (color.red + delta).coerceIn(0f, 1f),
            green = (color.green + delta).coerceIn(0f, 1f),
            blue = (color.blue + delta).coerceIn(0f, 1f),
            alpha = color.alpha,
        )
    }

    fun fixPaletteContrast(palette: ThemePaletteSpec): ThemePaletteSpec {
        val primary = parseColor(palette.primary)
        val background = parseColor(palette.background)
        val surface = parseColor(palette.surface)
        return palette.copy(
            onPrimary = toHex(bestOnColor(primary)),
            onBackground = toHex(bestOnColor(background)),
            onSurface = toHex(bestOnColor(surface)),
        )
    }
}

val LocalThemeSpec = staticCompositionLocalOf { ThemePresets.DossierDark }
val LocalCustomFontFamily = staticCompositionLocalOf<FontFamily?> { null }
val LocalThemeBackgroundImage = staticCompositionLocalOf<ImageBitmap?> { null }
