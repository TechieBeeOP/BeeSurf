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
import androidx.compose.ui.geometry.Offset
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
 * - Zero artificial diagonal white streaks, zero glossy shimmer sweeps, zero muddy inner black shadows
 * - Uniform smooth matte frosted tint controlled live by Translucency, Blur, and Reflection sliders:
 *   - Dark Mode (Dark Obsidian): Color(0xFF141820).copy(alpha = translucency) + crisp 1.dp white border
 *   - Light Mode (Light Frost):  Color(0xFFF8FAFC).copy(alpha = translucency) + subtle crisp border
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tone: GlassTone = GlassTone.FROSTED_DARK,
    elevation: Dp = 0.dp,
    borderWidth: Dp = 1.dp,
    solidSurfaceAlpha: Float? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalGlassStyle.current
    val hazeState = LocalHazeState.current
    val baseTranslucency = style.translucency.coerceIn(0.05f, 0.85f)
    val blurDp = style.blurRadiusDp.coerceIn(0f, 35f).dp
    val reflectionAlpha = style.reflection.coerceIn(0.05f, 0.80f)

    // Universal adaptive frosted glass curve driven by Settings sliders (0.05..0.85).
    // Even at minimum slider settings, surfaces keep a clean frosted readability floor so nothing ever turns clear/plastic.
    val sliderFraction = ((baseTranslucency - 0.05f) / 0.80f).coerceIn(0f, 1f)
    val hasLiveBlur = style.isGlassyUi && hazeState != null && blurDp > 0.dp
    val isGlassy = style.isGlassyUi
    val surfaceTintColor = remember(style.isDark, isGlassy, tone, sliderFraction, baseTranslucency, solidSurfaceAlpha, hasLiveBlur) {
        if (isGlassy && hasLiveBlur) {
            val isHeavyMenu = (solidSurfaceAlpha ?: 0f) >= 0.90f
            val a = when {
                isHeavyMenu -> if (style.isDark) (0.40f + 0.28f * sliderFraction) else (0.48f + 0.26f * sliderFraction)
                solidSurfaceAlpha != null -> if (style.isDark) (0.24f + 0.28f * sliderFraction) else (0.34f + 0.28f * sliderFraction)
                else -> if (style.isDark) (0.16f + 0.28f * sliderFraction) else (0.24f + 0.28f * sliderFraction)
            }.coerceIn(0.14f, 0.70f)
            if (style.isDark) Color(0xFF181C26).copy(alpha = a) else Color(0xFFFFFFFF).copy(alpha = a)
        } else if (solidSurfaceAlpha != null) {
            val isHeavyMenu = solidSurfaceAlpha >= 0.90f
            val minFloor = if (hasLiveBlur) {
                if (isHeavyMenu) 0.54f else 0.40f
            } else {
                if (isHeavyMenu) 0.76f else 0.68f
            }
            val maxCeil = if (hasLiveBlur) {
                if (isHeavyMenu) 0.86f else 0.76f
            } else {
                if (isHeavyMenu) 0.96f else 0.90f
            }
            val a = (minFloor + (maxCeil - minFloor) * sliderFraction).coerceIn(minFloor, maxCeil)
            if (style.isDark) Color(0xFF121620).copy(alpha = a) else Color(0xFFF8FAFC).copy(alpha = a)
        } else if (style.isDark) {
            // Non-glassy Dark Obsidian has no live blur behind cards, so keep a crisp solid-frosted
            // readability floor even when the user lowers the Translucency slider (e.g. 25%).
            val adjustedAlpha = when (tone) {
                GlassTone.FROSTED_LIGHT -> (0.52f + 0.42f * sliderFraction).coerceIn(0.52f, 0.94f)
                GlassTone.FROSTED_DARK -> (0.58f + 0.36f * sliderFraction).coerceIn(0.58f, 0.94f)
                GlassTone.OBSIDIAN_PANEL -> (0.62f + 0.34f * sliderFraction).coerceIn(0.62f, 0.96f)
            }
            if (tone == GlassTone.FROSTED_LIGHT) {
                Color(0xFF1F2533).copy(alpha = adjustedAlpha)
            } else {
                Color(0xFF121620).copy(alpha = adjustedAlpha)
            }
        } else {
            // Non-glassy Light Frost: crisp opaque-frosted base so dark text is always sharp.
            val adjustedAlpha = when (tone) {
                GlassTone.FROSTED_LIGHT -> (0.56f + 0.38f * sliderFraction).coerceIn(0.56f, 0.94f)
                GlassTone.FROSTED_DARK -> (0.54f + 0.40f * sliderFraction).coerceIn(0.54f, 0.94f)
                GlassTone.OBSIDIAN_PANEL -> (0.64f + 0.32f * sliderFraction).coerceIn(0.64f, 0.96f)
            }
            Color(0xFFF8FAFC).copy(alpha = adjustedAlpha)
        }
    }

    val fallbackBgColor = remember(style.isDark, tone, sliderFraction, solidSurfaceAlpha) {
        if (solidSurfaceAlpha != null) {
            val isHeavyMenu = solidSurfaceAlpha >= 0.90f
            val minFloor = if (isHeavyMenu) 0.76f else 0.70f
            val maxCeil = if (isHeavyMenu) 0.98f else 0.94f
            val a = (minFloor + (maxCeil - minFloor) * sliderFraction).coerceIn(minFloor, maxCeil)
            if (style.isDark) Color(0xFF141820).copy(alpha = a) else Color(0xFFF8FAFC).copy(alpha = a)
        } else if (style.isDark) {
            Color(0xFF121620).copy(alpha = (0.88f + 0.08f * sliderFraction).coerceIn(0.88f, 0.96f))
        } else {
            Color(0xFFF8FAFC).copy(alpha = (0.90f + 0.07f * sliderFraction).coerceIn(0.90f, 0.97f))
        }
    }

    val effectiveBlurDp = remember(blurDp, solidSurfaceAlpha, isGlassy) {
        when {
            isGlassy -> blurDp.coerceIn(16.dp, 22.dp)
            solidSurfaceAlpha != null -> blurDp.coerceIn(12.dp, 18.dp)
            else -> blurDp.coerceIn(8.dp, 16.dp)
        }
    }
    val specularBorderBrush = remember(style.isDark, reflectionAlpha, solidSurfaceAlpha, isGlassy) {
        val base = if (isGlassy) reflectionAlpha.coerceAtLeast(0.48f)
                   else if (solidSurfaceAlpha != null) reflectionAlpha.coerceAtLeast(0.28f)
                   else reflectionAlpha.coerceAtLeast(0.22f)
        if (style.isDark) {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = (base * (if (isGlassy) 1.45f else 1.15f)).coerceAtMost(0.82f)),
                    Color(0xFFE0F2FE).copy(alpha = (base * 0.50f).coerceAtMost(0.38f)),
                    Color.White.copy(alpha = (base * 0.16f).coerceAtMost(0.20f)),
                    Color.White.copy(alpha = (base * (if (isGlassy) 1.10f else 0.72f)).coerceAtMost(0.64f))
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isGlassy) 0.96f else 0.92f),
                    Color(0xFF94A3B8).copy(alpha = (base * 0.42f).coerceIn(0.12f, 0.30f)),
                    Color(0xFF0F172A).copy(alpha = (base * 0.22f).coerceIn(0.08f, 0.18f)),
                    Color.White.copy(alpha = if (isGlassy) 0.88f else 0.78f)
                )
            )
        }
    }

    val hazeStyle = remember(surfaceTintColor, fallbackBgColor, effectiveBlurDp, style.isDark) {
        HazeStyle(
            backgroundColor = if (style.isDark) Color(0xFF121620) else Color(0xFFF8FAFC),
            tints = listOf(HazeTint(surfaceTintColor)),
            blurRadius = effectiveBlurDp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(fallbackBgColor)
        )
    }

    val glassModifier = if (hasLiveBlur) {
        modifier
            .clip(shape)
            .hazeEffect(state = hazeState!!, style = hazeStyle)
            .background(
                Brush.verticalGradient(
                    colors = if (style.isDark) {
                        listOf(
                            Color.White.copy(alpha = (reflectionAlpha * 0.22f).coerceIn(0.04f, 0.14f)),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.10f)
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.26f),
                            Color.Transparent,
                            Color(0xFF0F172A).copy(alpha = 0.03f)
                        )
                    }
                )
            )
            .border(width = borderWidth, brush = specularBorderBrush, shape = shape)
    } else {
        modifier
            .clip(shape)
            .background(surfaceTintColor)
            .border(width = borderWidth, brush = specularBorderBrush, shape = shape)
    }

    Box(
        modifier = glassModifier,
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
