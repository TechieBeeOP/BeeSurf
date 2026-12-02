package com.example.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.LocalGlassStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class SolarIconKind {
    HOME,
    SEARCH,
    TABS,
    APPS_MENU,
    SETTINGS,
    DOWNLOADS,
    HISTORY,
    BOOKMARKS,
    BOOKMARK_ACTIVE,
    NEW_TAB,
    VIDEO_GRABBER,
    VIDEO,
    BROWSE,
    EXTENSIONS,
    WALLET,
    SHIELD,
    DAY_NIGHT,
    BACK,
    FORWARD,
    LOCK,
    REFRESH,
    CLOSE,
    WIDGETS,
    PROFILE,
    EDIT,
    PRIVATE_TAB,
    DUPLICATE,
    CAST,
    CHEVRON_DOWN,
    IMAGE,
    OPEN_EXTERNAL,
    PAUSE,
    FOLDER,
    CODE,
    PIN,
    UPLOAD,
    SPARKLE,
    INFINITY,
    MENU_LINES,
    DESKTOP,
    SUN_THEME,
    INFO_CIRCLE
}

/**
 * Frosted glass-tinted squircle badge housing a luminous 1.5dp Iconly / Solar Line-Duotone icon.
 * Adapts live to Dark Obsidian / Light Frost theme modes and the user's Glass Translucency slider.
 */
@Composable
fun GlassSquircleIconTile(
    icon: SolarIconKind,
    tintColor: Color,
    lightModeIconColor: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    cornerRadius: Dp = 14.dp,
    strokeWidth: Dp = 1.5.dp
) {
    val glassStyle = LocalGlassStyle.current
    val shape = RoundedCornerShape(cornerRadius)
    val t = glassStyle.translucency

    val topFill: Color
    val bottomFill: Color
    val borderBrush: Brush
    val glyphTint: Color

    if (glassStyle.isDark) {
        val tintAlpha = (0.14f + t * 0.12f).coerceIn(0.14f, 0.28f)
        topFill = tintColor.copy(alpha = tintAlpha)
        bottomFill = tintColor.copy(alpha = tintAlpha * 0.42f)
        borderBrush = Brush.linearGradient(
            0.00f to GlassWhite.copy(alpha = 0.84f),
            0.22f to tintColor.copy(alpha = 0.56f),
            0.50f to GlassWhite.copy(alpha = 0.10f),
            0.84f to tintColor.copy(alpha = 0.46f),
            1.00f to GlassWhite.copy(alpha = 0.64f)
        )
        // Bright luminous crystal-white tinted stroke in Dark Obsidian for ultra-crisp legibility
        glyphTint = Color(
            red = (tintColor.red * 0.46f + 0.54f).coerceIn(0f, 1f),
            green = (tintColor.green * 0.46f + 0.54f).coerceIn(0f, 1f),
            blue = (tintColor.blue * 0.46f + 0.54f).coerceIn(0f, 1f),
            alpha = 1f
        )
    } else {
        val tintAlpha = (0.18f + t * 0.16f).coerceIn(0.16f, 0.36f)
        topFill = GlassWhite.copy(alpha = 0.72f)
        bottomFill = tintColor.copy(alpha = tintAlpha)
        borderBrush = Brush.linearGradient(
            0.00f to GlassWhite.copy(alpha = 0.98f),
            0.46f to tintColor.copy(alpha = 0.24f),
            1.00f to GlassWhite.copy(alpha = 0.84f)
        )
        glyphTint = lightModeIconColor
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    0f to topFill,
                    1f to bottomFill
                )
            )
            .drawBehind {
                // Curved top meniscus sheen + faint bottom caustic bounce
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to GlassWhite.copy(alpha = if (glassStyle.isDark) 0.24f else 0.56f),
                        0.32f to Color.Transparent,
                        0.82f to Color.Transparent,
                        1f to GlassWhite.copy(alpha = if (glassStyle.isDark) 0.14f else 0.34f)
                    )
                )
            }
            .border(width = 1.05.dp, brush = borderBrush, shape = shape),
        contentAlignment = Alignment.Center
    ) {
        SolarLineDuotoneIcon(
            kind = icon,
            tint = glyphTint,
            contentDescription = contentDescription,
            size = iconSize,
            strokeWidth = strokeWidth
        )
    }
}

/**
 * Handcrafted Iconly / Solar Line-Duotone vector renderer.
 * Draws ultra-clean curved-outline paths on a 24x24 grid at exact 1.5dp stroke width with
 * rounded caps, rounded joins, smooth squircle curves, and subtle translucent duotone details.
 */
@Composable
fun SolarLineDuotoneIcon(
    kind: SolarIconKind,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    strokeWidth: Dp = 1.5.dp,
    duotoneAlpha: Float = 0.40f
) {
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        modifier
    }

    Canvas(modifier = semanticsModifier.size(size)) {
        val u = this.size.minDimension / 24f
        val primaryStroke = Stroke(
            width = strokeWidth.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val duotoneColor = tint.copy(alpha = (tint.alpha * duotoneAlpha).coerceIn(0.18f, 0.55f))

        when (kind) {
            SolarIconKind.HOME -> drawSolarHome(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.SEARCH -> drawSolarSearch(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.TABS -> drawSolarTabs(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.APPS_MENU -> drawSolarAppsMenu(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.SETTINGS -> drawSolarSettings(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.DOWNLOADS -> drawSolarDownloads(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.HISTORY -> drawSolarHistory(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.BOOKMARKS -> drawSolarBookmark(u, tint, duotoneColor, primaryStroke, active = false)
            SolarIconKind.BOOKMARK_ACTIVE -> drawSolarBookmark(u, tint, duotoneColor, primaryStroke, active = true)
            SolarIconKind.NEW_TAB -> drawSolarNewTab(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.VIDEO_GRABBER -> drawSolarVideoGrabber(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.VIDEO -> drawSolarVideo(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.BROWSE -> drawSolarBrowse(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.EXTENSIONS -> drawSolarExtensions(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.WALLET -> drawSolarWallet(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.SHIELD -> drawSolarShield(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.DAY_NIGHT -> drawSolarDayNight(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.BACK -> drawSolarBack(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.FORWARD -> drawSolarForward(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.LOCK -> drawSolarLock(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.REFRESH -> drawSolarRefresh(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.CLOSE -> drawSolarClose(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.WIDGETS -> drawSolarWidgets(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.PROFILE -> drawSolarProfile(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.EDIT -> drawSolarEdit(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.PRIVATE_TAB -> drawSolarPrivateTab(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.DUPLICATE -> drawSolarDuplicate(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.CAST -> drawSolarCast(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.CHEVRON_DOWN -> drawSolarChevronDown(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.IMAGE -> drawSolarImage(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.OPEN_EXTERNAL -> drawSolarOpenExternal(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.PAUSE -> drawSolarPause(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.FOLDER -> drawSolarFolder(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.CODE -> drawSolarCode(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.PIN -> drawSolarPin(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.UPLOAD -> drawSolarUpload(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.SPARKLE -> drawSolarSparkle(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.INFINITY -> drawSolarInfinity(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.MENU_LINES -> drawSolarMenuLines(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.DESKTOP -> drawSolarDesktop(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.SUN_THEME -> drawSolarSunTheme(u, tint, duotoneColor, primaryStroke)
            SolarIconKind.INFO_CIRCLE -> drawSolarInfoCircle(u, tint, duotoneColor, primaryStroke)
        }
    }
}

private fun DrawScope.drawSolarHome(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Smooth organic Iconly/Solar house contour
    val house = Path().apply {
        moveTo(3.2f * u, 10.6f * u)
        cubicTo(3.2f * u, 9.2f * u, 3.8f * u, 8.2f * u, 4.9f * u, 7.4f * u)
        lineTo(10.1f * u, 3.7f * u)
        cubicTo(11.2f * u, 2.9f * u, 12.8f * u, 2.9f * u, 13.9f * u, 3.7f * u)
        lineTo(19.1f * u, 7.4f * u)
        cubicTo(20.2f * u, 8.2f * u, 20.8f * u, 9.2f * u, 20.8f * u, 10.6f * u)
        lineTo(20.8f * u, 16.7f * u)
        cubicTo(20.8f * u, 19.4f * u, 19.0f * u, 20.8f * u, 16.4f * u, 20.8f * u)
        lineTo(7.6f * u, 20.8f * u)
        cubicTo(5.0f * u, 20.8f * u, 3.2f * u, 19.4f * u, 3.2f * u, 16.7f * u)
        close()
    }
    drawPath(house, color = primary, style = stroke)
    // Duotone curved doorway pill
    val door = Path().apply {
        moveTo(9.4f * u, 20.6f * u)
        lineTo(9.4f * u, 15.4f * u)
        cubicTo(9.4f * u, 13.8f * u, 10.4f * u, 13.0f * u, 12.0f * u, 13.0f * u)
        cubicTo(13.6f * u, 13.0f * u, 14.6f * u, 13.8f * u, 14.6f * u, 15.4f * u)
        lineTo(14.6f * u, 20.6f * u)
    }
    drawPath(door, color = duotone, style = stroke)
}

private fun DrawScope.drawSolarSearch(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    drawCircle(
        color = primary,
        radius = 7.4f * u,
        center = Offset(11.1f * u, 11.1f * u),
        style = stroke
    )
    // Duotone specular curve inside lens
    drawArc(
        color = duotone,
        startAngle = 205f,
        sweepAngle = 68f,
        useCenter = false,
        topLeft = Offset(6.5f * u, 6.5f * u),
        size = Size(9.2f * u, 9.2f * u),
        style = stroke
    )
    // Detached curved handle
    drawLine(
        color = primary,
        start = Offset(17.2f * u, 17.2f * u),
        end = Offset(20.6f * u, 20.6f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarTabs(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Back squircle card (duotone)
    val backCard = Path().apply {
        moveTo(8.2f * u, 6.5f * u)
        lineTo(8.2f * u, 6.0f * u)
        cubicTo(8.2f * u, 4.1f * u, 9.4f * u, 3.0f * u, 11.4f * u, 3.0f * u)
        lineTo(17.4f * u, 3.0f * u)
        cubicTo(19.5f * u, 3.0f * u, 20.8f * u, 4.3f * u, 20.8f * u, 6.4f * u)
        lineTo(20.8f * u, 12.6f * u)
        cubicTo(20.8f * u, 14.5f * u, 19.6f * u, 15.7f * u, 17.6f * u, 15.7f * u)
        lineTo(17.1f * u, 15.7f * u)
    }
    drawPath(backCard, color = duotone, style = stroke)
    // Front squircle card (primary)
    drawRoundRect(
        color = primary,
        topLeft = Offset(3.4f * u, 7.2f * u),
        size = Size(13.2f * u, 13.4f * u),
        cornerRadius = CornerRadius(4.2f * u, 4.2f * u),
        style = stroke
    )
}

private fun DrawScope.drawSolarAppsMenu(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val r = CornerRadius(2.9f * u, 2.9f * u)
    val tileSize = Size(6.8f * u, 6.8f * u)
    // Top-left & Bottom-right primary squircles
    drawRoundRect(color = primary, topLeft = Offset(3.5f * u, 3.5f * u), size = tileSize, cornerRadius = r, style = stroke)
    drawRoundRect(color = primary, topLeft = Offset(13.7f * u, 13.7f * u), size = tileSize, cornerRadius = r, style = stroke)
    // Top-right & Bottom-left duotone squircles
    drawRoundRect(color = duotone, topLeft = Offset(13.7f * u, 3.5f * u), size = tileSize, cornerRadius = r, style = stroke)
    drawRoundRect(color = duotone, topLeft = Offset(3.5f * u, 13.7f * u), size = tileSize, cornerRadius = r, style = stroke)
}

private fun DrawScope.drawSolarSettings(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Smooth Iconly 6-lobed rounded gear silhouette
    val cx = 12f * u
    val cy = 12f * u
    val path = Path()
    val steps = 72
    for (i in 0..steps) {
        val angle = (i.toDouble() / steps) * 2.0 * PI
        val radius = (7.95f + 1.35f * cos(6.0 * angle).toFloat()) * u
        val x = cx + radius * cos(angle).toFloat()
        val y = cy + radius * sin(angle).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = primary, style = stroke)
    // Inner duotone bearing circle
    drawCircle(color = duotone, radius = 3.1f * u, center = Offset(cx, cy), style = stroke)
}

private fun DrawScope.drawSolarDownloads(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Curved bottom U-tray
    val tray = Path().apply {
        moveTo(3.6f * u, 14.5f * u)
        lineTo(3.6f * u, 16.5f * u)
        cubicTo(3.6f * u, 19.2f * u, 5.2f * u, 20.6f * u, 8.2f * u, 20.6f * u)
        lineTo(15.8f * u, 20.6f * u)
        cubicTo(18.8f * u, 20.6f * u, 20.4f * u, 19.2f * u, 20.4f * u, 16.5f * u)
        lineTo(20.4f * u, 14.5f * u)
    }
    drawPath(tray, color = primary, style = stroke)
    // Duotone vertical arrow shaft
    drawLine(
        color = duotone,
        start = Offset(12f * u, 3.6f * u),
        end = Offset(12f * u, 14.8f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    // Curved arrowhead
    val head = Path().apply {
        moveTo(8.3f * u, 11.4f * u)
        quadraticTo(10.8f * u, 14.1f * u, 12.0f * u, 15.2f * u)
        quadraticTo(13.2f * u, 14.1f * u, 15.7f * u, 11.4f * u)
    }
    drawPath(head, color = primary, style = stroke)
}

private fun DrawScope.drawSolarHistory(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Smooth circular rewind arc
    drawArc(
        color = primary,
        startAngle = -145f,
        sweepAngle = 310f,
        useCenter = false,
        topLeft = Offset(3.5f * u, 3.5f * u),
        size = Size(17f * u, 17f * u),
        style = stroke
    )
    // Rewind arrow tip
    val tip = Path().apply {
        moveTo(3.4f * u, 4.8f * u)
        lineTo(4.0f * u, 8.6f * u)
        lineTo(7.8f * u, 8.0f * u)
    }
    drawPath(tip, color = primary, style = stroke)
    // Duotone curved clock hands
    val hands = Path().apply {
        moveTo(12.0f * u, 7.6f * u)
        lineTo(12.0f * u, 12.2f * u)
        lineTo(15.2f * u, 14.0f * u)
    }
    drawPath(hands, color = duotone, style = stroke)
}

private fun DrawScope.drawSolarBookmark(
    u: Float,
    primary: Color,
    duotone: Color,
    stroke: Stroke,
    active: Boolean
) {
    val ribbon = Path().apply {
        moveTo(5.2f * u, 6.8f * u)
        cubicTo(5.2f * u, 4.2f * u, 6.6f * u, 3.0f * u, 9.4f * u, 3.0f * u)
        lineTo(14.6f * u, 3.0f * u)
        cubicTo(17.4f * u, 3.0f * u, 18.8f * u, 4.2f * u, 18.8f * u, 6.8f * u)
        lineTo(18.8f * u, 19.2f * u)
        cubicTo(18.8f * u, 20.7f * u, 17.6f * u, 21.3f * u, 16.3f * u, 20.5f * u)
        lineTo(12.9f * u, 18.3f * u)
        cubicTo(12.3f * u, 17.9f * u, 11.7f * u, 17.9f * u, 11.1f * u, 18.3f * u)
        lineTo(7.7f * u, 20.5f * u)
        cubicTo(6.4f * u, 21.3f * u, 5.2f * u, 20.7f * u, 5.2f * u, 19.2f * u)
        close()
    }
    if (active) {
        drawPath(ribbon, color = primary.copy(alpha = 0.22f))
    }
    drawPath(ribbon, color = primary, style = stroke)
    // Duotone horizontal header accent bar
    drawLine(
        color = duotone,
        start = Offset(8.6f * u, 8.2f * u),
        end = Offset(15.4f * u, 8.2f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarNewTab(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Subtle duotone squircle frame
    drawRoundRect(
        color = duotone,
        topLeft = Offset(3.4f * u, 3.4f * u),
        size = Size(17.2f * u, 17.2f * u),
        cornerRadius = CornerRadius(5.4f * u, 5.4f * u),
        style = stroke
    )
    // Crisp primary + cross
    drawLine(
        color = primary,
        start = Offset(12f * u, 8.0f * u),
        end = Offset(12f * u, 16.0f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = primary,
        start = Offset(8.0f * u, 12f * u),
        end = Offset(16.0f * u, 12f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarVideoGrabber(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Main squircle camera body
    drawRoundRect(
        color = primary,
        topLeft = Offset(2.8f * u, 5.8f * u),
        size = Size(13.2f * u, 12.4f * u),
        cornerRadius = CornerRadius(4.0f * u, 4.0f * u),
        style = stroke
    )
    // Curved camera viewfinder wedge
    val lens = Path().apply {
        moveTo(16.2f * u, 10.0f * u)
        lineTo(19.3f * u, 7.9f * u)
        cubicTo(20.4f * u, 7.2f * u, 21.4f * u, 7.9f * u, 21.4f * u, 9.2f * u)
        lineTo(21.4f * u, 14.8f * u)
        cubicTo(21.4f * u, 16.1f * u, 20.4f * u, 16.8f * u, 19.3f * u, 16.1f * u)
        lineTo(16.2f * u, 14.0f * u)
    }
    drawPath(lens, color = primary, style = stroke)
    // Duotone optical sensor ring
    drawCircle(color = duotone, radius = 2.4f * u, center = Offset(9.4f * u, 12.0f * u), style = stroke)
}

private fun DrawScope.drawSolarVideo(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Squircle cinema frame
    drawRoundRect(
        color = primary,
        topLeft = Offset(3.0f * u, 3.6f * u),
        size = Size(18.0f * u, 16.8f * u),
        cornerRadius = CornerRadius(5.0f * u, 5.0f * u),
        style = stroke
    )
    // Duotone top clapper bar
    drawLine(
        color = duotone,
        start = Offset(3.4f * u, 8.2f * u),
        end = Offset(20.6f * u, 8.2f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    // Smooth rounded play triangle
    val play = Path().apply {
        moveTo(10.0f * u, 11.4f * u)
        lineTo(15.1f * u, 14.2f * u)
        lineTo(10.0f * u, 17.0f * u)
        close()
    }
    drawPath(play, color = primary, style = stroke)
}

private fun DrawScope.drawSolarBrowse(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    drawCircle(
        color = primary,
        radius = 8.8f * u,
        center = Offset(12f * u, 12f * u),
        style = stroke
    )
    // Curved compass diamond needle (duotone fill tint + crisp stroke)
    val needle = Path().apply {
        moveTo(15.6f * u, 8.4f * u)
        lineTo(13.6f * u, 13.6f * u)
        lineTo(8.4f * u, 15.6f * u)
        lineTo(10.4f * u, 10.4f * u)
        close()
    }
    drawPath(needle, color = duotone, style = stroke)
    drawCircle(color = primary, radius = 1.1f * u, center = Offset(12f * u, 12f * u))
}

private fun DrawScope.drawSolarExtensions(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Smooth Iconly puzzle silhouette with top & right rounded tabs
    val puzzle = Path().apply {
        moveTo(4.2f * u, 9.6f * u)
        cubicTo(4.2f * u, 7.6f * u, 5.2f * u, 6.6f * u, 7.2f * u, 6.6f * u)
        lineTo(9.0f * u, 6.6f * u)
        cubicTo(9.0f * u, 4.4f * u, 10.2f * u, 3.2f * u, 11.8f * u, 3.2f * u)
        cubicTo(13.4f * u, 3.2f * u, 14.6f * u, 4.4f * u, 14.6f * u, 6.6f * u)
        lineTo(15.8f * u, 6.6f * u)
        cubicTo(17.4f * u, 6.6f * u, 18.2f * u, 7.4f * u, 18.2f * u, 9.0f * u)
        lineTo(18.2f * u, 10.4f * u)
        cubicTo(20.2f * u, 10.4f * u, 21.2f * u, 11.4f * u, 21.2f * u, 13.0f * u)
        cubicTo(21.2f * u, 14.6f * u, 20.2f * u, 15.6f * u, 18.2f * u, 15.6f * u)
        lineTo(18.2f * u, 17.6f * u)
        cubicTo(18.2f * u, 19.6f * u, 17.0f * u, 20.6f * u, 15.0f * u, 20.6f * u)
        lineTo(7.2f * u, 20.6f * u)
        cubicTo(5.2f * u, 20.6f * u, 4.2f * u, 19.6f * u, 4.2f * u, 17.6f * u)
        close()
    }
    drawPath(puzzle, color = primary, style = stroke)
    // Duotone internal modular connector line
    drawLine(
        color = duotone,
        start = Offset(8.4f * u, 13.6f * u),
        end = Offset(13.8f * u, 13.6f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarWallet(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Smooth squircle wallet body
    drawRoundRect(
        color = primary,
        topLeft = Offset(3.0f * u, 5.2f * u),
        size = Size(18.0f * u, 14.0f * u),
        cornerRadius = CornerRadius(4.6f * u, 4.6f * u),
        style = stroke
    )
    // Duotone top card flap accent
    drawLine(
        color = duotone,
        start = Offset(6.8f * u, 8.6f * u),
        end = Offset(13.2f * u, 8.6f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    // Side magnetic clasp pocket
    val clasp = Path().apply {
        moveTo(20.8f * u, 10.0f * u)
        lineTo(16.6f * u, 10.0f * u)
        cubicTo(15.0f * u, 10.0f * u, 14.0f * u, 10.9f * u, 14.0f * u, 12.2f * u)
        cubicTo(14.0f * u, 13.5f * u, 15.0f * u, 14.4f * u, 16.6f * u, 14.4f * u)
        lineTo(20.8f * u, 14.4f * u)
    }
    drawPath(clasp, color = primary, style = stroke)
    drawCircle(color = duotone, radius = 1.05f * u, center = Offset(16.6f * u, 12.2f * u))
}

private fun DrawScope.drawSolarShield(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val shield = Path().apply {
        moveTo(12.0f * u, 2.8f * u)
        cubicTo(14.8f * u, 4.4f * u, 17.5f * u, 4.8f * u, 19.6f * u, 5.2f * u)
        lineTo(19.6f * u, 11.4f * u)
        cubicTo(19.6f * u, 16.2f * u, 16.2f * u, 19.5f * u, 12.0f * u, 21.2f * u)
        cubicTo(7.8f * u, 19.5f * u, 4.4f * u, 16.2f * u, 4.4f * u, 11.4f * u)
        lineTo(4.4f * u, 5.2f * u)
        cubicTo(6.5f * u, 4.8f * u, 9.2f * u, 4.4f * u, 12.0f * u, 2.8f * u)
        close()
    }
    drawPath(shield, color = primary, style = stroke)
    // Duotone curved checkmark inside shield
    val check = Path().apply {
        moveTo(9.0f * u, 11.9f * u)
        lineTo(11.1f * u, 14.0f * u)
        lineTo(15.2f * u, 9.8f * u)
    }
    drawPath(check, color = duotone, style = stroke)
}

private fun DrawScope.drawSolarDayNight(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Outer ring
    drawCircle(color = primary, radius = 8.4f * u, center = Offset(12f * u, 12f * u), style = stroke)
    // Vertical meridian
    drawLine(
        color = duotone,
        start = Offset(12f * u, 4.0f * u),
        end = Offset(12f * u, 20.0f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    // Duotone crescent shading arc on right half
    drawArc(
        color = duotone,
        startAngle = -72f,
        sweepAngle = 144f,
        useCenter = false,
        topLeft = Offset(6.5f * u, 6.5f * u),
        size = Size(11f * u, 11f * u),
        style = stroke
    )
}

private fun DrawScope.drawSolarBack(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val chev = Path().apply {
        moveTo(11.2f * u, 6.4f * u)
        quadraticTo(7.4f * u, 10.1f * u, 5.8f * u, 12.0f * u)
        quadraticTo(7.4f * u, 13.9f * u, 11.2f * u, 17.6f * u)
    }
    drawPath(chev, color = primary, style = stroke)
    drawLine(
        color = duotone,
        start = Offset(6.5f * u, 12f * u),
        end = Offset(18.6f * u, 12f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarForward(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val chev = Path().apply {
        moveTo(12.8f * u, 6.4f * u)
        quadraticTo(16.6f * u, 10.1f * u, 18.2f * u, 12.0f * u)
        quadraticTo(16.6f * u, 13.9f * u, 12.8f * u, 17.6f * u)
    }
    drawPath(chev, color = primary, style = stroke)
    drawLine(
        color = duotone,
        start = Offset(5.4f * u, 12f * u),
        end = Offset(17.5f * u, 12f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarLock(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Shackle arch (duotone)
    val shackle = Path().apply {
        moveTo(8.2f * u, 9.8f * u)
        lineTo(8.2f * u, 7.6f * u)
        cubicTo(8.2f * u, 4.9f * u, 9.8f * u, 3.4f * u, 12.0f * u, 3.4f * u)
        cubicTo(14.2f * u, 3.4f * u, 15.8f * u, 4.9f * u, 15.8f * u, 7.6f * u)
        lineTo(15.8f * u, 9.8f * u)
    }
    drawPath(shackle, color = duotone, style = stroke)
    // Squircle lock body (primary)
    drawRoundRect(
        color = primary,
        topLeft = Offset(4.8f * u, 9.8f * u),
        size = Size(14.4f * u, 10.8f * u),
        cornerRadius = CornerRadius(4.0f * u, 4.0f * u),
        style = stroke
    )
    // Keyhole accent
    drawLine(
        color = duotone,
        start = Offset(12f * u, 14.0f * u),
        end = Offset(12f * u, 16.4f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarRefresh(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    // Upper clockwise arc
    drawArc(
        color = primary,
        startAngle = -155f,
        sweepAngle = 145f,
        useCenter = false,
        topLeft = Offset(4.0f * u, 4.0f * u),
        size = Size(16.0f * u, 16.0f * u),
        style = stroke
    )
    // Lower clockwise arc (duotone)
    drawArc(
        color = duotone,
        startAngle = 25f,
        sweepAngle = 145f,
        useCenter = false,
        topLeft = Offset(4.0f * u, 4.0f * u),
        size = Size(16.0f * u, 16.0f * u),
        style = stroke
    )
    // Top-right arrowhead
    val head = Path().apply {
        moveTo(16.6f * u, 6.2f * u)
        lineTo(19.8f * u, 8.2f * u)
        lineTo(19.6f * u, 4.6f * u)
    }
    drawPath(head, color = primary, style = stroke)
}

private fun DrawScope.drawSolarClose(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    drawLine(
        color = primary,
        start = Offset(6.6f * u, 6.6f * u),
        end = Offset(17.4f * u, 17.4f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = duotone,
        start = Offset(17.4f * u, 6.6f * u),
        end = Offset(6.6f * u, 17.4f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarWidgets(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val r = CornerRadius(3.0f * u, 3.0f * u)
    // Left tall bento squircle (primary)
    drawRoundRect(
        color = primary,
        topLeft = Offset(3.4f * u, 3.6f * u),
        size = Size(7.4f * u, 16.8f * u),
        cornerRadius = r,
        style = stroke
    )
    // Right top squircle (duotone)
    drawRoundRect(
        color = duotone,
        topLeft = Offset(13.2f * u, 3.6f * u),
        size = Size(7.4f * u, 7.4f * u),
        cornerRadius = r,
        style = stroke
    )
    // Right bottom squircle (primary)
    drawRoundRect(
        color = primary,
        topLeft = Offset(13.2f * u, 13.0f * u),
        size = Size(7.4f * u, 7.4f * u),
        cornerRadius = r,
        style = stroke
    )
}

private fun DrawScope.drawSolarProfile(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    drawCircle(color = primary, radius = 3.8f * u, center = Offset(12f * u, 8.0f * u), style = stroke)
    val shoulders = Path().apply {
        moveTo(5.0f * u, 19.6f * u)
        cubicTo(5.4f * u, 15.8f * u, 8.2f * u, 14.4f * u, 12.0f * u, 14.4f * u)
        cubicTo(15.8f * u, 14.4f * u, 18.6f * u, 15.8f * u, 19.0f * u, 19.6f * u)
    }
    drawPath(shoulders, color = duotone, style = stroke)
}

private fun DrawScope.drawSolarEdit(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val pen = Path().apply {
        moveTo(14.8f * u, 4.6f * u)
        cubicTo(16.0f * u, 3.4f * u, 17.6f * u, 3.4f * u, 18.8f * u, 4.6f * u)
        cubicTo(20.0f * u, 5.8f * u, 20.0f * u, 7.4f * u, 18.8f * u, 8.6f * u)
        lineTo(9.4f * u, 18.0f * u)
        lineTo(4.6f * u, 19.2f * u)
        lineTo(5.8f * u, 14.4f * u)
        close()
    }
    drawPath(pen, color = primary, style = stroke)
    drawLine(
        color = duotone,
        start = Offset(12.8f * u, 19.8f * u),
        end = Offset(20.0f * u, 19.8f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarPrivateTab(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val eye = Path().apply {
        moveTo(3.2f * u, 12.0f * u)
        cubicTo(5.6f * u, 7.6f * u, 8.6f * u, 6.2f * u, 12.0f * u, 6.2f * u)
        cubicTo(15.4f * u, 6.2f * u, 18.4f * u, 7.6f * u, 20.8f * u, 12.0f * u)
        cubicTo(18.4f * u, 16.4f * u, 15.4f * u, 17.8f * u, 12.0f * u, 17.8f * u)
        cubicTo(8.6f * u, 17.8f * u, 5.6f * u, 16.4f * u, 3.2f * u, 12.0f * u)
        close()
    }
    drawPath(eye, color = primary, style = stroke)
    drawCircle(color = duotone, radius = 2.4f * u, center = Offset(12f * u, 12f * u), style = stroke)
    drawLine(
        color = primary,
        start = Offset(4.8f * u, 19.2f * u),
        end = Offset(19.2f * u, 4.8f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarDuplicate(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    drawRoundRect(
        color = primary,
        topLeft = Offset(3.8f * u, 7.4f * u),
        size = Size(12.2f * u, 12.6f * u),
        cornerRadius = CornerRadius(3.6f * u, 3.6f * u),
        style = stroke
    )
    val back = Path().apply {
        moveTo(8.4f * u, 7.2f * u)
        lineTo(8.4f * u, 6.2f * u)
        cubicTo(8.4f * u, 4.4f * u, 9.5f * u, 3.4f * u, 11.4f * u, 3.4f * u)
        lineTo(17.2f * u, 3.4f * u)
        cubicTo(19.0f * u, 3.4f * u, 20.2f * u, 4.6f * u, 20.2f * u, 6.4f * u)
        lineTo(20.2f * u, 13.0f * u)
        cubicTo(20.2f * u, 14.8f * u, 19.1f * u, 16.0f * u, 17.2f * u, 16.0f * u)
        lineTo(16.2f * u, 16.0f * u)
    }
    drawPath(back, color = duotone, style = stroke)
}

private fun DrawScope.drawSolarCast(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val frame = Path().apply {
        moveTo(3.4f * u, 8.6f * u)
        lineTo(3.4f * u, 7.0f * u)
        cubicTo(3.4f * u, 4.8f * u, 4.8f * u, 3.8f * u, 7.2f * u, 3.8f * u)
        lineTo(17.0f * u, 3.8f * u)
        cubicTo(19.4f * u, 3.8f * u, 20.6f * u, 5.0f * u, 20.6f * u, 7.2f * u)
        lineTo(20.6f * u, 16.4f * u)
        cubicTo(20.6f * u, 18.6f * u, 19.4f * u, 19.8f * u, 17.0f * u, 19.8f * u)
        lineTo(13.8f * u, 19.8f * u)
    }
    drawPath(frame, color = primary, style = stroke)
    // Duotone broadcast arcs
    val rect1 = Rect(left = -1.6f * u, top = 14.8f * u, right = 8.4f * u, bottom = 24.8f * u)
    val rect2 = Rect(left = -5.2f * u, top = 11.2f * u, right = 12.0f * u, bottom = 28.4f * u)
    drawArc(color = duotone, startAngle = -90f, sweepAngle = 90f, useCenter = false, topLeft = rect1.topLeft, size = rect1.size, style = stroke)
    drawArc(color = duotone, startAngle = -90f, sweepAngle = 90f, useCenter = false, topLeft = rect2.topLeft, size = rect2.size, style = stroke)
    drawCircle(color = primary, radius = 1.1f * u, center = Offset(4.0f * u, 19.4f * u))
}

private fun DrawScope.drawSolarChevronDown(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(6.2f * u, 9.2f * u)
        quadraticTo(10.6f * u, 13.8f * u, 12.0f * u, 15.0f * u)
        quadraticTo(13.4f * u, 13.8f * u, 17.8f * u, 9.2f * u)
    }
    drawPath(path, color = primary, style = stroke)
}

private fun DrawScope.drawSolarImage(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    drawRoundRect(
        color = primary,
        topLeft = Offset(3.4f * u, 4.2f * u),
        size = Size(17.2f * u, 15.6f * u),
        cornerRadius = CornerRadius(4.2f * u, 4.2f * u),
        style = stroke
    )
    drawCircle(color = duotone, radius = 1.8f * u, center = Offset(8.6f * u, 9.2f * u), style = stroke)
    val hills = Path().apply {
        moveTo(4.2f * u, 17.2f * u)
        lineTo(9.4f * u, 12.8f * u)
        lineTo(13.2f * u, 15.8f * u)
        lineTo(16.2f * u, 12.2f * u)
        lineTo(20.0f * u, 16.4f * u)
    }
    drawPath(hills, color = duotone, style = stroke)
}

private fun DrawScope.drawSolarOpenExternal(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val box = Path().apply {
        moveTo(11.4f * u, 4.6f * u)
        lineTo(7.0f * u, 4.6f * u)
        cubicTo(4.8f * u, 4.6f * u, 3.8f * u, 5.8f * u, 3.8f * u, 8.0f * u)
        lineTo(3.8f * u, 16.8f * u)
        cubicTo(3.8f * u, 19.0f * u, 4.8f * u, 20.2f * u, 7.0f * u, 20.2f * u)
        lineTo(15.8f * u, 20.2f * u)
        cubicTo(18.0f * u, 20.2f * u, 19.2f * u, 19.0f * u, 19.2f * u, 16.8f * u)
        lineTo(19.2f * u, 12.6f * u)
    }
    drawPath(box, color = duotone, style = stroke)
    drawLine(color = primary, start = Offset(11.0f * u, 13.0f * u), end = Offset(19.6f * u, 4.4f * u), strokeWidth = stroke.width, cap = StrokeCap.Round)
    val arrow = Path().apply {
        moveTo(14.4f * u, 4.4f * u)
        lineTo(19.6f * u, 4.4f * u)
        lineTo(19.6f * u, 9.6f * u)
    }
    drawPath(arrow, color = primary, style = stroke)
}

private fun DrawScope.drawSolarPause(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    drawRoundRect(
        color = primary,
        topLeft = Offset(6.2f * u, 4.8f * u),
        size = Size(3.8f * u, 14.4f * u),
        cornerRadius = CornerRadius(1.8f * u, 1.8f * u),
        style = stroke
    )
    drawRoundRect(
        color = duotone,
        topLeft = Offset(14.0f * u, 4.8f * u),
        size = Size(3.8f * u, 14.4f * u),
        cornerRadius = CornerRadius(1.8f * u, 1.8f * u),
        style = stroke
    )
}

private fun DrawScope.drawSolarFolder(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val folder = Path().apply {
        moveTo(3.4f * u, 7.4f * u)
        cubicTo(3.4f * u, 5.4f * u, 4.6f * u, 4.4f * u, 6.6f * u, 4.4f * u)
        lineTo(9.4f * u, 4.4f * u)
        lineTo(11.4f * u, 6.8f * u)
        lineTo(17.4f * u, 6.8f * u)
        cubicTo(19.4f * u, 6.8f * u, 20.6f * u, 8.0f * u, 20.6f * u, 10.0f * u)
        lineTo(20.6f * u, 16.6f * u)
        cubicTo(20.6f * u, 18.8f * u, 19.2f * u, 19.8f * u, 17.0f * u, 19.8f * u)
        lineTo(7.0f * u, 19.8f * u)
        cubicTo(4.8f * u, 19.8f * u, 3.4f * u, 18.8f * u, 3.4f * u, 16.6f * u)
        close()
    }
    drawPath(folder, color = primary, style = stroke)
    drawLine(color = duotone, start = Offset(7.4f * u, 13.0f * u), end = Offset(16.6f * u, 13.0f * u), strokeWidth = stroke.width, cap = StrokeCap.Round)
}

private fun DrawScope.drawSolarCode(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val left = Path().apply {
        moveTo(8.4f * u, 7.4f * u)
        lineTo(3.8f * u, 12.0f * u)
        lineTo(8.4f * u, 16.6f * u)
    }
    val right = Path().apply {
        moveTo(15.6f * u, 7.4f * u)
        lineTo(20.2f * u, 12.0f * u)
        lineTo(15.6f * u, 16.6f * u)
    }
    drawPath(left, color = primary, style = stroke)
    drawPath(right, color = primary, style = stroke)
    drawLine(color = duotone, start = Offset(13.6f * u, 5.8f * u), end = Offset(10.4f * u, 18.2f * u), strokeWidth = stroke.width, cap = StrokeCap.Round)
}

private fun DrawScope.drawSolarPin(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val body = Path().apply {
        moveTo(8.2f * u, 4.4f * u)
        lineTo(15.8f * u, 4.4f * u)
        lineTo(14.6f * u, 10.6f * u)
        lineTo(17.4f * u, 13.6f * u)
        lineTo(6.6f * u, 13.6f * u)
        lineTo(9.4f * u, 10.6f * u)
        close()
    }
    drawPath(body, color = primary, style = stroke)
    drawLine(color = duotone, start = Offset(12.0f * u, 13.6f * u), end = Offset(12.0f * u, 20.4f * u), strokeWidth = stroke.width, cap = StrokeCap.Round)
}

private fun DrawScope.drawSolarUpload(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val tray = Path().apply {
        moveTo(3.6f * u, 14.5f * u)
        lineTo(3.6f * u, 16.5f * u)
        cubicTo(3.6f * u, 19.2f * u, 5.2f * u, 20.6f * u, 8.2f * u, 20.6f * u)
        lineTo(15.8f * u, 20.6f * u)
        cubicTo(18.8f * u, 20.6f * u, 20.4f * u, 19.2f * u, 20.4f * u, 16.5f * u)
        lineTo(20.4f * u, 14.5f * u)
    }
    drawPath(tray, color = primary, style = stroke)
    drawLine(color = duotone, start = Offset(12f * u, 15.2f * u), end = Offset(12f * u, 4.2f * u), strokeWidth = stroke.width, cap = StrokeCap.Round)
    val head = Path().apply {
        moveTo(8.3f * u, 7.6f * u)
        quadraticTo(10.8f * u, 4.9f * u, 12.0f * u, 3.8f * u)
        quadraticTo(13.2f * u, 4.9f * u, 15.7f * u, 7.6f * u)
    }
    drawPath(head, color = primary, style = stroke)
}

private fun DrawScope.drawSolarSparkle(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val star = Path().apply {
        moveTo(12.0f * u, 3.2f * u)
        quadraticTo(12.8f * u, 11.2f * u, 20.8f * u, 12.0f * u)
        quadraticTo(12.8f * u, 12.8f * u, 12.0f * u, 20.8f * u)
        quadraticTo(11.2f * u, 12.8f * u, 3.2f * u, 12.0f * u)
        quadraticTo(11.2f * u, 11.2f * u, 12.0f * u, 3.2f * u)
        close()
    }
    drawPath(star, color = duotone.copy(alpha = 0.22f))
    drawPath(star, color = primary, style = stroke)
    drawCircle(color = duotone, radius = 1.2f * u, center = Offset(18.2f * u, 6.0f * u))
}

private fun DrawScope.drawSolarInfinity(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    val loop = Path().apply {
        moveTo(12.0f * u, 12.0f * u)
        cubicTo(9.8f * u, 8.2f * u, 4.0f * u, 8.2f * u, 4.0f * u, 12.0f * u)
        cubicTo(4.0f * u, 15.8f * u, 9.8f * u, 15.8f * u, 12.0f * u, 12.0f * u)
        cubicTo(14.2f * u, 8.2f * u, 20.0f * u, 8.2f * u, 20.0f * u, 12.0f * u)
        cubicTo(20.0f * u, 15.8f * u, 14.2f * u, 15.8f * u, 12.0f * u, 12.0f * u)
    }
    drawPath(loop, color = primary, style = stroke)
    drawCircle(color = duotone, radius = 1.15f * u, center = Offset(7.2f * u, 12.0f * u))
    drawCircle(color = duotone, radius = 1.15f * u, center = Offset(16.8f * u, 12.0f * u))
}

private fun DrawScope.drawSolarMenuLines(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    drawLine(
        color = primary,
        start = Offset(4.8f * u, 7.2f * u),
        end = Offset(19.2f * u, 7.2f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = duotone,
        start = Offset(4.8f * u, 12.0f * u),
        end = Offset(19.2f * u, 12.0f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = primary,
        start = Offset(4.8f * u, 16.8f * u),
        end = Offset(19.2f * u, 16.8f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarDesktop(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    drawRoundRect(
        color = primary,
        topLeft = Offset(3.2f * u, 4.4f * u),
        size = Size(17.6f * u, 12.0f * u),
        cornerRadius = CornerRadius(3.2f * u, 3.2f * u),
        style = stroke
    )
    drawLine(
        color = duotone,
        start = Offset(12.0f * u, 16.6f * u),
        end = Offset(12.0f * u, 19.6f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = primary,
        start = Offset(8.2f * u, 19.8f * u),
        end = Offset(15.8f * u, 19.8f * u),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSolarSunTheme(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    drawCircle(
        color = primary,
        radius = 4.4f * u,
        center = Offset(12f * u, 12f * u),
        style = stroke
    )
    for (i in 0 until 8) {
        val angle = i * (PI / 4.0)
        val inner = 6.9f * u
        val outer = 9.4f * u
        val sx = 12f * u + inner * cos(angle).toFloat()
        val sy = 12f * u + inner * sin(angle).toFloat()
        val ex = 12f * u + outer * cos(angle).toFloat()
        val ey = 12f * u + outer * sin(angle).toFloat()
        drawLine(
            color = if (i % 2 == 0) primary else duotone,
            start = Offset(sx, sy),
            end = Offset(ex, ey),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSolarInfoCircle(u: Float, primary: Color, duotone: Color, stroke: Stroke) {
    drawCircle(color = duotone, radius = 9.0f * u, center = Offset(12f * u, 12f * u), style = stroke)
    drawCircle(color = primary, radius = 1.25f * u, center = Offset(12f * u, 8.2f * u))
    drawLine(
        color = primary,
        start = Offset(12f * u, 11.4f * u),
        end = Offset(12f * u, 16.5f * u),
        strokeWidth = stroke.width * 1.25f,
        cap = StrokeCap.Round
    )
}
