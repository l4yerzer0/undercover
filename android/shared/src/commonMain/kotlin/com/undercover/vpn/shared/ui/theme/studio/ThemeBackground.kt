package com.undercover.vpn.shared.ui.theme.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

@Composable
fun ThemeBackground(
    modifier: Modifier = Modifier,
    spec: CustomThemeSpec = LocalThemeSpec.current,
    content: @Composable BoxScope.() -> Unit,
) {
    val baseColor = ThemeColorUtils.parseColor(spec.palette.background)
    val endColor = ThemeColorUtils.parseColor(spec.background.gradientEndHex, baseColor)
    val patternColor = ThemeColorUtils.parseColor(spec.palette.onBackground)
        .copy(alpha = spec.background.patternAlpha.coerceIn(0f, 0.25f))
    val wallpaper = LocalThemeBackgroundImage.current

    val bgModifier = when (spec.background.mode) {
        BackgroundMode.GRADIENT -> modifier.background(
            Brush.verticalGradient(colors = listOf(baseColor, endColor)),
        )
        else -> modifier.background(baseColor)
    }

    Box(modifier = bgModifier) {
        if (wallpaper != null && spec.background.imagePath.isNotBlank()) {
            val blurDp = spec.background.imageBlurDp.coerceIn(0f, 24f).dp
            Image(
                bitmap = wallpaper,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (blurDp > 0.dp) Modifier.blur(blurDp) else Modifier),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(baseColor.copy(alpha = spec.background.imageDimAlpha.coerceIn(0f, 0.9f))),
            )
        }

        when (spec.background.mode) {
            BackgroundMode.DOT_GRID -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 18.dp.toPx()
                    val radius = 1.2.dp.toPx()
                    var y = step / 2f
                    while (y < size.height) {
                        var x = step / 2f
                        while (x < size.width) {
                            drawCircle(color = patternColor, radius = radius, center = Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
            }
            BackgroundMode.SCANLINES -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 4.dp.toPx()
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color = patternColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f,
                        )
                        y += step
                    }
                }
            }
            else -> Unit
        }
        content()
    }
}
