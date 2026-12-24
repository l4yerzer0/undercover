package com.undercover.vpn.theme

import androidx.compose.ui.graphics.Color
import com.undercover.vpn.shared.ui.theme.studio.BackgroundMode
import com.undercover.vpn.shared.ui.theme.studio.BottomNavStyle
import com.undercover.vpn.shared.ui.theme.studio.SwitchStyle
import com.undercover.vpn.shared.ui.theme.studio.ThemeColorUtils
import com.undercover.vpn.shared.ui.theme.studio.ThemePresets
import com.undercover.vpn.shared.ui.theme.studio.ThemeShareLink
import com.undercover.vpn.shared.ui.theme.studio.ThemeSpecCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeStudioTest {

    @Test
    fun roundTripsCustomThemeSpecJson() {
        val original = ThemePresets.MidnightGlass.copy(
            id = "custom-test",
            name = "My Custom Glass",
            components = ThemePresets.MidnightGlass.components.copy(
                switchStyle = SwitchStyle.PILL_IOS,
                bottomNavStyle = BottomNavStyle.FLOATING_BAR,
            ),
            background = ThemePresets.MidnightGlass.background.copy(
                mode = BackgroundMode.GRADIENT,
            ),
        )

        val json = ThemeSpecCodec.toJson(original)
        val decoded = ThemeSpecCodec.fromJson(json)
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun clampsOutOfRangeValuesAndInvalidHex() {
        val broken = ThemePresets.DossierDark.copy(
            palette = ThemePresets.DossierDark.palette.copy(
                primary = "not-a-color",
                dividerAlpha = 99f,
            ),
            shape = ThemePresets.DossierDark.shape.copy(
                buttonRadiusDp = 999f,
                cardRadiusDp = -10f,
                borderWidthDp = 50f,
            ),
            typography = ThemePresets.DossierDark.typography.copy(
                fontScale = 3.5f,
            ),
            layout = ThemePresets.DossierDark.layout.copy(
                screenPaddingDp = 2f,
                sectionSpacingDp = 120f,
                rowVerticalPaddingDp = 1f,
            ),
        )

        val clamped = broken.clamped()
        assertEquals("#EDE7D9", clamped.palette.primary)
        assertEquals(0.6f, clamped.palette.dividerAlpha, 0.001f)
        assertEquals(28f, clamped.shape.buttonRadiusDp, 0.001f)
        assertEquals(0f, clamped.shape.cardRadiusDp, 0.001f)
        assertEquals(3f, clamped.shape.borderWidthDp, 0.001f)
        assertEquals(1.25f, clamped.typography.fontScale, 0.001f)
        assertEquals(14f, clamped.layout.screenPaddingDp, 0.001f)
        assertEquals(40f, clamped.layout.sectionSpacingDp, 0.001f)
        assertEquals(10f, clamped.layout.rowVerticalPaddingDp, 0.001f)
    }

    @Test
    fun fixesLowContrastPaletteAndReturnsNullOnGarbageJson() {
        val badPalette = ThemePresets.DossierDark.palette.copy(
            background = "#FFFFFF",
            surface = "#FFFFFF",
            onBackground = "#FEFEFE",
            onSurface = "#FEFEFE",
            primary = "#000000",
            onPrimary = "#010101",
        )
        val fixed = ThemeColorUtils.fixPaletteContrast(badPalette)
        val bgContrast = ThemeColorUtils.contrastRatio(
            ThemeColorUtils.parseColor(fixed.onBackground),
            ThemeColorUtils.parseColor(fixed.background),
        )
        val btnContrast = ThemeColorUtils.contrastRatio(
            ThemeColorUtils.parseColor(fixed.onPrimary),
            ThemeColorUtils.parseColor(fixed.primary),
        )
        assertTrue(bgContrast > 10.0)
        assertTrue(btnContrast > 10.0)
        assertNull(ThemeSpecCodec.fromJson("{broken json"))
        assertEquals(Color(0xFF8FE3B0), ThemeColorUtils.parseColor("#8fe3b0"))
    }

    @Test
    fun shareLinkEncodesDecodesAndStripsLocalPaths() {
        val localSpec = ThemePresets.MidnightGlass.copy(
            name = "Shared Glass",
            typography = ThemePresets.MidnightGlass.typography.copy(customFontPath = "/data/user/0/font.ttf"),
            background = ThemePresets.MidnightGlass.background.copy(
                imagePath = "/data/user/0/wallpaper.jpg",
                imageDimAlpha = 0.6f,
                imageBlurDp = 12f,
            ),
        )
        val link = ThemeShareLink.encode(localSpec)
        assertTrue(link.startsWith("undercover://theme?data="))
        val decoded = ThemeShareLink.decode(link)
        assertNotNull(decoded)
        assertEquals("Shared Glass", decoded!!.name)
        assertEquals("", decoded.typography.customFontPath)
        assertEquals("", decoded.background.imagePath)
        assertEquals(0.6f, decoded.background.imageDimAlpha, 0.001f)
        assertEquals(12f, decoded.background.imageBlurDp, 0.001f)
        assertNull(ThemeShareLink.decode("undercover://theme?data=!!!invalid!!!"))
    }
}
