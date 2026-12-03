package com.example.ui.glass

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalHazeState
import com.example.ui.theme.OrbCyan
import com.example.ui.theme.OrbGold
import com.example.ui.theme.OrbLavender
import com.example.ui.theme.OrbPink
import com.example.ui.theme.OrbSky
import com.example.ui.theme.OrbViolet
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

enum class GlassTone {
    /** Matte airy frosted glass for Search bar, Speed Dial cards, Widgets, and Profile avatar */
    FROSTED_LIGHT,
    /** Matte smoky dark glass for Bottom Nav capsule, Browser URL bar, and Popup Menus */
    FROSTED_DARK,
    /** Matte frosted panel for Settings, Tabs, Wallet, Context Menus, and Sheets */
    OBSIDIAN_PANEL
}

/**
 * True Matte Frosted Glass Surface powered by Chris Banes' Haze library:
 * - Real-time backdrop blur (`Modifier.hazeEffect`) sampling the wallpaper or webpage underneath
 * - Reflection slider now drives a real edge highlight (brighter on top, fading down) and a soft top sheen
 * - Uniform smooth matte frosted tint controlled live by Translucency, Blur, and Reflection sliders
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tone: GlassTone = GlassTone.FROSTED_DARK,
    elevation: Dp = 0.dp,
    borderWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalGlassStyle.current
    val hazeState = LocalHazeState.current
    val baseTranslucency = style.translucency.coerceIn(0.05f, 0.85f)
    val blurDp = style.blurRadiusDp.coerceIn(0f, 35f).dp
    val reflectionAlpha = style.reflection.coerceIn(0.05f, 0.80f)

    // Smooth uniform matte frosted tint per mode & surface role
    val surfaceTintColor = remember(style.isDark, tone, baseTranslucency) {
        if (style.isDark) {
            val adjustedAlpha = when (tone) {
                GlassTone.FROSTED_LIGHT -> (baseTranslucency * 0.84f).coerceIn(0.05f, 0.78f)
                GlassTone.FROSTED_DARK -> baseTranslucency.coerceIn(0.05f, 0.85f)
                GlassTone.OBSIDIAN_PANEL -> (baseTranslucency + 0.14f).coerceIn(0.14f, 0.88f)
            }
            if (tone == GlassTone.FROSTED_LIGHT) {
                Color(0xFF282E3A).copy(alpha = adjustedAlpha)
            } else {
                Color(0xFF141820).copy(alpha = adjustedAlpha)
            }
        } else {
            val adjustedAlpha = when (tone) {
                GlassTone.FROSTED_LIGHT -> (baseTranslucency + 0.10f).coerceIn(0.12f, 0.88f)
                GlassTone.FROSTED_DARK -> (baseTranslucency + 0.06f).coerceIn(0.10f, 0.85f)
                GlassTone.OBSIDIAN_PANEL -> (baseTranslucency + 0.18f).coerceIn(0.18f, 0.92f)
            }
            Color(0xFFF8FAFC).copy(alpha = adjustedAlpha)
        }
    }

    val fallbackBgColor = remember(style.isDark, tone, baseTranslucency) {
        if (style.isDark) {
            Color(0xFF141820).copy(alpha = (baseTranslucency + 0.24f).coerceIn(0.28f, 0.90f))
        } else {
            Color(0xFFF8FAFC).copy(alpha = (baseTranslucency + 0.22f).coerceIn(0.32f, 0.92f))
        }
    }

    // Plain border colour is kept for the fallback path; the real reflection is drawn below
    val borderColor = remember(style.isDark, reflectionAlpha) {
        if (style.isDark) {
            Color.White.copy(alpha = reflectionAlpha * 0.35f)
        } else {
            Color.Black.copy(alpha = (reflectionAlpha * 0.34f).coerceIn(0.06f, 0.28f))
        }
    }

    val hazeStyle = remember(surfaceTintColor, fallbackBgColor, blurDp, style.isDark) {
        HazeStyle(
            backgroundColor = if (style.isDark) Color(0xFF141820) else Color(0xFFF8FAFC),
            tints = listOf(HazeTint(surfaceTintColor)),
            blurRadius = blurDp,
            noiseFactor = 0.03f,
            fallbackTint = HazeTint(fallbackBgColor)
        )
    }

    // Edge highlight: bright at top, fades out toward the bottom. Strength follows the Reflection slider.
    val edgeHighlight = remember(style.isDark, reflectionAlpha) {
        if (style.isDark) {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = reflectionAlpha * 1.00f),
                0.35f to Color.White.copy(alpha = reflectionAlpha * 0.35f),
                1f to Color.White.copy(alpha = reflectionAlpha * 0.08f)
            )
        } else {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.90f),
                0.35f to Color.White.copy(alpha = 0.40f),
                1f to Color.Black.copy(alpha = reflectionAlpha * 0.20f)
            )
        }
    }

    // Top sheen: soft light band across the upper half of the surface
    val topSheen = remember(style.isDark, reflectionAlpha) {
        if (style.isDark) {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = reflectionAlpha * 0.45f),
                0.5f to Color.White.copy(alpha = 0f)
            )
        } else {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.55f),
                0.5f to Color.White.copy(alpha = 0f)
            )
        }
    }

    val glassModifier = if (hazeState != null && blurDp > 0.dp) {
        modifier
            .clip(shape)
            .hazeEffect(state = hazeState, style = hazeStyle)
    } else {
        modifier
            .clip(shape)
            .background(surfaceTintColor)
    }

    Box(
        modifier = glassModifier
            .drawWithContent {
                drawContent()
                // Top sheen drawn over the content for the light-catching glass look
                drawRect(brush = topSheen, size = Size(size.width, size.height * 0.5f))
            }
            .border(
                width = borderWidth,
                brush = edgeHighlight,
                shape = shape
            ),
        content = content
    )
}

internal fun Outline.toComposePath(): Path = Path().apply {
    when (this@toComposePath) {
        is Outline.Rectangle -> addRect(rect)
        is Outline.Rounded -> addRoundRect(roundRect)
        is Outline.Generic -> addPath(path)
    }
}

/**
 * Applies native RenderEffect blur cleanly on Android 12+ while remaining zero-cost & safe on API 24-30.
 */
fun Modifier.adaptiveBackdropBlur(radiusDp: Dp): Modifier {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radiusDp > 0.dp) {
        this.blur(radiusDp)
    } else {
        this
    }
}

/**
 * Clean pastel icon badge with uniform matte fill & subtle hairline border.
 */
@Composable
fun PastelIconBadge(
    icon: ImageVector,
    backgroundColor: Color,
    iconTint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    cornerRadius: Dp = 11.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(backgroundColor.copy(alpha = 0.90f))
            .border(
                width = 0.85.dp,
                color = GlassWhite.copy(alpha = 0.35f),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Signature luminous Center Action Orb (clean soft violet-periwinkle sphere on Home, iridescent orb on Browser).
 */
@Composable
fun IridescentCenterOrb(
    isHomeVariant: Boolean,
    isMenuOpen: Boolean,
    onClick: () -> Unit,
    contentDesc: String,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_glow")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    val glowColor = if (isHomeVariant) OrbViolet else OrbCyan
    val outerGlowAlpha = if (isMenuOpen) 0.52f else 0.36f * pulse

    Box(
        modifier = modifier
            .size(size + 8.dp)
            .testTag("center_action_orb")
            .semantics { contentDescription = contentDesc }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    0f to glowColor.copy(alpha = outerGlowAlpha),
                    0.58f to (if (isHomeVariant) OrbLavender else OrbPink).copy(alpha = outerGlowAlpha * 0.50f),
                    1f to Color.Transparent,
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
        }

        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(
                    width = 1.dp,
                    color = GlassWhite.copy(alpha = 0.42f),
                    shape = CircleShape
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = this.size.minDimension / 2f
                if (isHomeVariant) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to Color(0xFFD8C2FF),
                            0.50f to Color(0xFF9C79FF),
                            0.88f to Color(0xFF6B53DC),
                            1f to Color(0xFF4F3DA8),
                            center = Offset(center.x - r * 0.12f, center.y - r * 0.12f),
                            radius = r * 1.15f
                        ),
                        radius = r,
                        center = center
                    )
                    drawFourPointStar(
                        center = Offset(center.x + r * 0.08f, center.y - r * 0.06f),
                        outerR = r * 0.34f,
                        innerR = r * 0.10f,
                        color = GlassWhite
                    )
                    drawFourPointStar(
                        center = Offset(center.x - r * 0.26f, center.y + r * 0.22f),
                        outerR = r * 0.18f,
                        innerR = r * 0.055f,
                        color = GlassWhite.copy(alpha = 0.92f)
                    )
                } else {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                OrbCyan,
                                OrbSky,
                                OrbViolet,
                                OrbPink,
                                OrbGold,
                                OrbCyan
                            ),
                            center = center
                        ),
                        radius = r,
                        center = center
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to GlassWhite.copy(alpha = 0.92f),
                            0.38f to Color(0xFFE0F7FF).copy(alpha = 0.68f),
                            0.74f to OrbViolet.copy(alpha = 0.26f),
                            1f to Color(0xFF1F2740).copy(alpha = 0.34f),
                            center = center,
                            radius = r
                        ),
                        radius = r,
                        center = center
                    )
                    drawCircle(
                        color = GlassWhite.copy(alpha = 0.36f),
                        radius = r * 0.78f,
                        center = center,
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawFourPointStar(
    center: Offset,
    outerR: Float,
    innerR: Float,
    color: Color
) {
    val path = Path().apply {
        moveTo(center.x, center.y - outerR)
        quadraticTo(center.x + innerR * 0.4f, center.y - innerR * 0.4f, center.x + outerR, center.y)
        quadraticTo(center.x + innerR * 0.4f, center.y + innerR * 0.4f, center.x, center.y + outerR)
        quadraticTo(center.x - innerR * 0.4f, center.y + innerR * 0.4f, center.x - outerR, center.y)
        quadraticTo(center.x - innerR * 0.4f, center.y - innerR * 0.4f, center.x, center.y - outerR)
        close()
    }
    drawPath(path = path, color = color)
}
