package com.undercover.vpn.shared.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.undercover.vpn.shared.ui.theme.studio.BottomNavStyle
import com.undercover.vpn.shared.ui.theme.studio.ButtonStyle
import com.undercover.vpn.shared.ui.theme.studio.DividerStyle
import com.undercover.vpn.shared.ui.theme.studio.LocalThemeSpec
import com.undercover.vpn.shared.ui.theme.studio.SwitchStyle

@Composable
fun DossierButton(
    text: String,
    isOutlined: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val spec = LocalThemeSpec.current
    val radius = spec.shape.buttonRadiusDp.dp
    val shape = RoundedCornerShape(radius)
    val effectiveStyle = if (isOutlined) ButtonStyle.OUTLINED else spec.components.buttonStyle
    val borderWidth = if (spec.shape.showBorders || effectiveStyle == ButtonStyle.OUTLINED) {
        spec.shape.borderWidthDp.coerceAtLeast(1f).dp
    } else {
        0.dp
    }

    val bgColor = when (effectiveStyle) {
        ButtonStyle.SOLID -> MaterialTheme.colorScheme.primary
        ButtonStyle.OUTLINED -> Color.Transparent
        ButtonStyle.SOFT_TONAL -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    }
    val fgColor = when (effectiveStyle) {
        ButtonStyle.SOLID -> MaterialTheme.colorScheme.onPrimary
        ButtonStyle.OUTLINED -> MaterialTheme.colorScheme.primary
        ButtonStyle.SOFT_TONAL -> MaterialTheme.colorScheme.primary
    }
    val borderColor = when (effectiveStyle) {
        ButtonStyle.OUTLINED -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        ButtonStyle.SOFT_TONAL -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
        ButtonStyle.SOLID -> Color.Transparent
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .then(
                if (borderWidth > 0.dp && borderColor != Color.Transparent) {
                    Modifier.border(borderWidth, borderColor, shape)
                } else {
                    Modifier
                },
            )
            .background(bgColor, shape)
            .clickable { onClick() }
            .padding(vertical = 14.dp, horizontal = 20.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = text,
                color = fgColor,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (1.6f * spec.typography.letterSpacingScale).sp,
                ),
            )
        }
    }
}

@Composable
fun RedactedText(
    text: String,
    isRedacted: Boolean = false,
    redactedPlaceholder: String = "redacted",
    modifier: Modifier = Modifier,
    textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
) {
    val infiniteTransition = rememberInfiniteTransition()
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
    )

    Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
        Text(
            text = if (isRedacted) redactedPlaceholder else text,
            style = textStyle,
            color = MaterialTheme.colorScheme.primary,
        )
        if (isRedacted) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = alpha)),
            )
        }
    }
}

@Composable
fun DossierSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val spec = LocalThemeSpec.current
    val switchStyle = spec.components.switchStyle
    val trackColor = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    }
    val thumbOnColor = MaterialTheme.colorScheme.onPrimary
    val interactionSource = remember { MutableInteractionSource() }

    when (switchStyle) {
        SwitchStyle.PILL_IOS -> {
            val activeTrack = if (enabled) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
            }
            val offTrack = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
            Box(
                modifier = modifier
                    .size(width = 50.dp, height = 30.dp)
                    .clip(CircleShape)
                    .background(if (checked) activeTrack else offTrack)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled && onCheckedChange != null,
                    ) { onCheckedChange?.invoke(!checked) }
                    .padding(3.dp),
                contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
        SwitchStyle.MINIMAL -> {
            val activeColor = if (enabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            }
            Box(
                modifier = modifier
                    .size(width = 44.dp, height = 24.dp)
                    .clip(CircleShape)
                    .background(if (checked) activeColor.copy(alpha = 0.28f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled && onCheckedChange != null,
                    ) { onCheckedChange?.invoke(!checked) }
                    .padding(3.dp),
                contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(if (checked) activeColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)),
                )
            }
        }
        SwitchStyle.SQUARE_DOSSIER -> {
            val corner = spec.shape.chipRadiusDp.coerceAtMost(6f).dp
            val shape = RoundedCornerShape(corner)
            val borderW = spec.shape.borderWidthDp.coerceIn(1f, 2.5f).dp
            Box(
                modifier = modifier
                    .size(width = 48.dp, height = 24.dp)
                    .clip(shape)
                    .background(if (checked) trackColor else Color.Transparent)
                    .border(borderW, trackColor, shape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled && onCheckedChange != null,
                    ) { onCheckedChange?.invoke(!checked) }
                    .padding(4.dp),
                contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape((corner - 1.dp).coerceAtLeast(0.dp)))
                        .background(if (checked) thumbOnColor else trackColor),
                )
            }
        }
    }
}

@Composable
fun DossierCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalThemeSpec.current
    val shape = RoundedCornerShape(spec.shape.chipRadiusDp.coerceAtMost(6f).dp)
    val innerShape = RoundedCornerShape((spec.shape.chipRadiusDp.coerceAtMost(6f) - 1f).coerceAtLeast(0f).dp)
    val color = MaterialTheme.colorScheme.primary
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(20.dp)
            .clip(shape)
            .border(1.dp, color, shape)
            .clickable(interactionSource = interactionSource, indication = null) { onCheckedChange(!checked) },
    ) {
        if (checked) {
            Box(modifier = Modifier.size(12.dp).clip(innerShape).background(color))
        }
    }
}

@Composable
fun DossierRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val spec = LocalThemeSpec.current
    val shape = if (spec.components.switchStyle == SwitchStyle.SQUARE_DOSSIER) {
        RoundedCornerShape(spec.shape.chipRadiusDp.coerceAtMost(4f).dp)
    } else {
        CircleShape
    }
    val borderColor = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
    val fillContentColor = borderColor
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(20.dp)
            .clip(shape)
            .border(1.5.dp, borderColor, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(shape)
                    .background(fillContentColor),
            )
        }
    }
}

data class DossierNavItem(
    val title: String,
    val icon: ImageVector? = null,
    val hasBadge: Boolean = false,
)

@Composable
fun DossierBottomNav(
    items: List<DossierNavItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalThemeSpec.current
    val navStyle = spec.components.bottomNavStyle
    val showLabels = spec.components.bottomNavLabels
    val dividerAlpha = when (spec.components.dividerStyle) {
        DividerStyle.NONE -> 0f
        DividerStyle.HAIRLINE -> spec.palette.dividerAlpha.coerceIn(0.08f, 0.25f)
        DividerStyle.STRONG -> (spec.palette.dividerAlpha * 2f).coerceIn(0.22f, 0.5f)
    }

    if (navStyle == BottomNavStyle.FLOATING_BAR) {
        val barShape = RoundedCornerShape(spec.shape.cardRadiusDp.coerceAtLeast(16f).dp)
        Box(
            modifier = modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (spec.shape.showBorders) {
                            Modifier.border(
                                spec.shape.borderWidthDp.coerceAtLeast(1f).dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                barShape,
                            )
                        } else {
                            Modifier
                        },
                    ),
                shape = barShape,
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = spec.background.cardOpacity),
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
            ) {
                BottomNavRow(
                    items = items,
                    selectedIndex = selectedIndex,
                    onItemSelected = onItemSelected,
                    navStyle = navStyle,
                    showLabels = showLabels,
                )
            }
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                if (dividerAlpha > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = dividerAlpha)),
                    )
                }
                BottomNavRow(
                    items = items,
                    selectedIndex = selectedIndex,
                    onItemSelected = onItemSelected,
                    navStyle = navStyle,
                    showLabels = showLabels,
                )
            }
        }
    }
}

@Composable
private fun BottomNavRow(
    items: List<DossierNavItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    navStyle: BottomNavStyle,
    showLabels: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = index == selectedIndex
            val itemColor = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (isSelected && (navStyle == BottomNavStyle.PILL_INDICATOR || navStyle == BottomNavStyle.FLOATING_BAR)) {
                            Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        } else {
                            Modifier
                        },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onItemSelected(index) }
                    .padding(vertical = 4.dp, horizontal = 4.dp),
            ) {
                if (item.icon != null) {
                    if (item.hasBadge) {
                        BadgedBox(
                            badge = {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(6.dp),
                                )
                            },
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.title,
                                tint = itemColor,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    } else {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.title,
                            tint = itemColor,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    if (showLabels) {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }

                if (showLabels) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.5.sp,
                        ),
                        color = itemColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (navStyle == BottomNavStyle.LINE_TABS) {
                    Spacer(modifier = Modifier.height(4.dp))
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .height(2.dp)
                                .width(24.dp)
                                .background(
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(1.dp),
                                ),
                        )
                    } else {
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }
            }
        }
    }
}
