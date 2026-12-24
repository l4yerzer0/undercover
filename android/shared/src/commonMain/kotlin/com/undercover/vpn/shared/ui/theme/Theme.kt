package com.undercover.vpn.shared.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.undercover.vpn.shared.ui.theme.studio.CustomThemeSpec
import com.undercover.vpn.shared.ui.theme.studio.FontChoice
import com.undercover.vpn.shared.ui.theme.studio.LocalCustomFontFamily
import com.undercover.vpn.shared.ui.theme.studio.LocalThemeBackgroundImage
import com.undercover.vpn.shared.ui.theme.studio.LocalThemeSpec
import com.undercover.vpn.shared.ui.theme.studio.ThemeColorUtils
import com.undercover.vpn.shared.ui.theme.studio.ThemePresets

val DossierShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp),
)

@Composable
private fun resolveFontFamily(choice: FontChoice): FontFamily = when (choice) {
    FontChoice.SERIF -> DossierSerif
    FontChoice.MONO -> DossierMono
    FontChoice.SANS -> DossierSans
    FontChoice.SYSTEM -> FontFamily.Default
    FontChoice.CUSTOM -> LocalCustomFontFamily.current ?: DossierSans
}

fun buildShapesFromSpec(spec: CustomThemeSpec): Shapes {
    val s = spec.shape
    return Shapes(
        extraSmall = RoundedCornerShape(s.chipRadiusDp.dp),
        small = RoundedCornerShape(s.inputRadiusDp.dp),
        medium = RoundedCornerShape(s.cardRadiusDp.dp),
        large = RoundedCornerShape(s.cardRadiusDp.dp),
        extraLarge = RoundedCornerShape((s.cardRadiusDp + 4f).coerceAtMost(32f).dp),
    )
}

fun buildColorSchemeFromSpec(spec: CustomThemeSpec): ColorScheme {
    val p = spec.palette
    val primary = ThemeColorUtils.parseColor(p.primary)
    val secondary = ThemeColorUtils.parseColor(p.secondary)
    val background = ThemeColorUtils.parseColor(p.background)
    val surface = ThemeColorUtils.parseColor(p.surface)
    val container = ThemeColorUtils.parseColor(p.surfaceContainer)
    val onPrimary = ThemeColorUtils.parseColor(p.onPrimary)
    val onBackground = ThemeColorUtils.parseColor(p.onBackground)
    val onSurface = ThemeColorUtils.parseColor(p.onSurface)
    val error = ThemeColorUtils.parseColor(p.error)
    val onError = ThemeColorUtils.bestOnColor(error)
    val step = if (spec.isDark) 0.04f else -0.04f

    val containerLowest = ThemeColorUtils.adjustLightness(background, if (spec.isDark) -0.02f else 0.04f)
    val containerLow = ThemeColorUtils.adjustLightness(container, -step * 0.5f)
    val containerHigh = ThemeColorUtils.adjustLightness(container, step)
    val containerHighest = ThemeColorUtils.adjustLightness(container, step * 1.8f)

    return if (spec.isDark) {
        darkColorScheme(
            primary = primary,
            secondary = secondary,
            tertiary = ThemeColorUtils.adjustLightness(primary, 0.06f),
            background = background,
            surface = surface,
            surfaceVariant = containerHigh,
            surfaceTint = Color.Transparent,
            surfaceDim = containerLowest,
            surfaceBright = containerHighest,
            surfaceContainerLowest = containerLowest,
            surfaceContainerLow = containerLow,
            surfaceContainer = container,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            onPrimary = onPrimary,
            onSecondary = ThemeColorUtils.bestOnColor(secondary),
            onTertiary = onPrimary,
            onBackground = onBackground,
            onSurface = onSurface,
            onSurfaceVariant = onSurface.copy(alpha = 0.7f),
            outline = onSurface.copy(alpha = (p.dividerAlpha * 1.6f).coerceIn(0f, 0.6f)),
            outlineVariant = onSurface.copy(alpha = p.dividerAlpha.coerceIn(0f, 0.45f)),
            error = error,
            onError = onError,
            errorContainer = Color(0xFF3B1515),
            onErrorContainer = error,
        )
    } else {
        lightColorScheme(
            primary = primary,
            secondary = secondary,
            tertiary = ThemeColorUtils.adjustLightness(primary, 0.12f),
            background = background,
            surface = surface,
            surfaceVariant = containerHigh,
            surfaceTint = Color.Transparent,
            surfaceDim = containerHighest,
            surfaceBright = containerLowest,
            surfaceContainerLowest = containerLowest,
            surfaceContainerLow = containerLow,
            surfaceContainer = container,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            onPrimary = onPrimary,
            onSecondary = ThemeColorUtils.bestOnColor(secondary),
            onTertiary = onPrimary,
            onBackground = onBackground,
            onSurface = onSurface,
            onSurfaceVariant = onSurface.copy(alpha = 0.7f),
            outline = onSurface.copy(alpha = (p.dividerAlpha * 1.6f).coerceIn(0f, 0.6f)),
            outlineVariant = onSurface.copy(alpha = p.dividerAlpha.coerceIn(0f, 0.45f)),
            error = error,
            onError = onError,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
        )
    }
}

@Composable
fun buildTypographyFromSpec(spec: CustomThemeSpec): Typography {
    val t = spec.typography
    val headingFont = resolveFontFamily(t.headingFont)
    val bodyFont = resolveFontFamily(t.bodyFont)
    val scale = t.fontScale.coerceIn(0.85f, 1.25f)
    val track = t.letterSpacingScale.coerceIn(0f, 1.5f)
    return Typography(
        displayLarge = TextStyle(
            fontFamily = headingFont,
            fontWeight = FontWeight.Normal,
            fontSize = (52f * scale).sp,
            lineHeight = (58f * scale).sp,
            letterSpacing = (-0.25f * track).sp,
        ),
        headlineLarge = TextStyle(
            fontFamily = headingFont,
            fontWeight = FontWeight.Normal,
            fontSize = (32f * scale).sp,
            lineHeight = (40f * scale).sp,
            letterSpacing = 0.sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = headingFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = (26f * scale).sp,
            lineHeight = (34f * scale).sp,
            letterSpacing = (0.2f * track).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = headingFont,
            fontWeight = FontWeight.Normal,
            fontSize = (22f * scale).sp,
            lineHeight = (28f * scale).sp,
            letterSpacing = 0.sp,
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Medium,
            fontSize = (16f * scale).sp,
            lineHeight = (22f * scale).sp,
            letterSpacing = (0.15f * track).sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = (16f * scale).sp,
            lineHeight = (24f * scale).sp,
            letterSpacing = (0.4f * track).sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = (14f * scale).sp,
            lineHeight = (20f * scale).sp,
            letterSpacing = (0.2f * track).sp,
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = (12f * scale).sp,
            lineHeight = (16f * scale).sp,
            letterSpacing = (0.3f * track).sp,
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Medium,
            fontSize = (14f * scale).sp,
            lineHeight = (20f * scale).sp,
            letterSpacing = (0.1f * track).sp,
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Medium,
            fontSize = (12f * scale).sp,
            lineHeight = (16f * scale).sp,
            letterSpacing = (0.4f * track).sp,
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Medium,
            fontSize = (11f * scale).sp,
            lineHeight = (16f * scale).sp,
            letterSpacing = (0.5f * track).sp,
        ),
    )
}

@Composable
fun DossierTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val preset = if (darkTheme) ThemePresets.DossierDark else ThemePresets.DossierLight
    DossierTheme(spec = preset, content = content)
}

@Composable
fun DossierTheme(
    spec: CustomThemeSpec,
    customFontFamily: FontFamily? = LocalCustomFontFamily.current,
    backgroundImage: ImageBitmap? = LocalThemeBackgroundImage.current,
    content: @Composable () -> Unit,
) {
    val safeSpec = spec.clamped()
    CompositionLocalProvider(
        LocalThemeSpec provides safeSpec,
        LocalCustomFontFamily provides customFontFamily,
        LocalThemeBackgroundImage provides backgroundImage,
    ) {
        MaterialTheme(
            colorScheme = buildColorSchemeFromSpec(safeSpec),
            typography = buildTypographyFromSpec(safeSpec),
            shapes = buildShapesFromSpec(safeSpec),
            content = content,
        )
    }
}
