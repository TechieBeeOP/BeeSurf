package com.example.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Thick, chunky Solar Bold Duotone icon renderer:
 * - Solid primary vector geometry (100% opacity) paired with a 40% opacity secondary duotone layer
 * - Designed to sit directly on frosted glass surfaces with zero surrounding pill/squircle wrappers
 * - Crisp at 24dp–28dp across both Dark Mode and Light Mode
 */
@Composable
fun SolarBoldDuotoneIcon(
    kind: SolarIconKind,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    secondaryAlpha: Float = 0.40f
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
        val primary = tint
        val secondary = tint.copy(alpha = (tint.alpha * secondaryAlpha).coerceIn(0.24f, 0.50f))

        when (kind) {
            SolarIconKind.HOME -> drawBoldHome(u, primary, secondary)
            SolarIconKind.SEARCH -> drawBoldSearch(u, primary, secondary)
            SolarIconKind.TABS -> drawBoldTabs(u, primary, secondary)
            SolarIconKind.APPS_MENU -> drawBoldBento4(u, primary, secondary)
            SolarIconKind.WIDGETS -> drawBoldBento4(u, primary, secondary)
            SolarIconKind.WALLET -> drawBoldWallet(u, primary, secondary)
            SolarIconKind.EXTENSIONS -> drawBoldPuzzle(u, primary, secondary)
            SolarIconKind.SHIELD -> drawBoldShieldCheck(u, primary, secondary)
            SolarIconKind.DOWNLOADS -> drawBoldDownloadTray(u, primary, secondary)
            SolarIconKind.INFO_CIRCLE -> drawBoldInfoCircle(u, primary, secondary)
            SolarIconKind.NEW_TAB -> drawBoldNewTab(u, primary, secondary)
            SolarIconKind.VIDEO, SolarIconKind.VIDEO_GRABBER -> drawBoldVideo(u, primary, secondary)
            SolarIconKind.SPARKLE -> drawBoldSparkle(u, primary, secondary)
            SolarIconKind.INFINITY -> drawBoldInfinity(u, primary, secondary)
            SolarIconKind.MENU_LINES -> drawBoldMenuLines(u, primary, secondary)
            SolarIconKind.BOOKMARKS -> drawBoldBookmark(u, primary, secondary, active = false)
            SolarIconKind.BOOKMARK_ACTIVE -> drawBoldBookmark(u, primary, secondary, active = true)
            SolarIconKind.CAST -> drawBoldCast(u, primary, secondary)
            SolarIconKind.DESKTOP -> drawBoldDesktop(u, primary, secondary)
            SolarIconKind.SUN_THEME -> drawBoldSun(u, primary, secondary)
            SolarIconKind.SETTINGS -> drawBoldSettings(u, primary, secondary)
            SolarIconKind.HISTORY -> drawBoldHistory(u, primary, secondary)
            SolarIconKind.UPLOAD -> drawBoldUpload(u, primary, secondary)
            SolarIconKind.BACK -> drawBoldArrow(u, primary, secondary, forward = false)
            SolarIconKind.FORWARD -> drawBoldArrow(u, primary, secondary, forward = true)
            else -> drawBoldFallbackDot(u, primary, secondary)
        }
    }
}

private fun DrawScope.drawBoldHome(u: Float, primary: Color, secondary: Color) {
    // Soft 40% filled house silhouette
    val house = Path().apply {
        moveTo(2.6f * u, 11.0f * u)
        cubicTo(2.6f * u, 9.5f * u, 3.3f * u, 8.3f * u, 4.5f * u, 7.4f * u)
        lineTo(9.9f * u, 3.4f * u)
        cubicTo(11.1f * u, 2.5f * u, 12.9f * u, 2.5f * u, 14.1f * u, 3.4f * u)
        lineTo(19.5f * u, 7.4f * u)
        cubicTo(20.7f * u, 8.3f * u, 21.4f * u, 9.5f * u, 21.4f * u, 11.0f * u)
        lineTo(21.4f * u, 16.8f * u)
        cubicTo(21.4f * u, 19.8f * u, 19.6f * u, 21.4f * u, 16.6f * u, 21.4f * u)
        lineTo(7.4f * u, 21.4f * u)
        cubicTo(4.4f * u, 21.4f * u, 2.6f * u, 19.8f * u, 2.6f * u, 16.8f * u)
        close()
    }
    drawPath(house, color = secondary, style = Fill)
    // Solid primary doorway pill + chunky roof cap
    drawRoundRect(
        color = primary,
        topLeft = Offset(9.2f * u, 13.0f * u),
        size = Size(5.6f * u, 8.4f * u),
        cornerRadius = CornerRadius(2.8f * u, 2.8f * u)
    )
    val roof = Path().apply {
        moveTo(3.2f * u, 10.2f * u)
        lineTo(10.2f * u, 4.6f * u)
        cubicTo(11.2f * u, 3.8f * u, 12.8f * u, 3.8f * u, 13.8f * u, 4.6f * u)
        lineTo(20.8f * u, 10.2f * u)
    }
    drawPath(
        roof,
        color = primary,
        style = Stroke(width = 2.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawBoldSearch(u: Float, primary: Color, secondary: Color) {
    // Secondary filled glass lens
    drawCircle(color = secondary, radius = 7.8f * u, center = Offset(10.8f * u, 10.8f * u))
    // Solid chunky ring
    drawCircle(
        color = primary,
        radius = 6.9f * u,
        center = Offset(10.8f * u, 10.8f * u),
        style = Stroke(width = 2.4f * u)
    )
    // Chunky solid handle
    drawLine(
        color = primary,
        start = Offset(16.4f * u, 16.4f * u),
        end = Offset(20.8f * u, 20.8f * u),
        strokeWidth = 3.1f * u,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawBoldTabs(u: Float, primary: Color, secondary: Color) {
    // Back stacked card (secondary 40%)
    drawRoundRect(
        color = secondary,
        topLeft = Offset(7.4f * u, 2.8f * u),
        size = Size(13.8f * u, 13.8f * u),
        cornerRadius = CornerRadius(4.2f * u, 4.2f * u)
    )
    // Front solid card (primary 100%)
    drawRoundRect(
        color = primary,
        topLeft = Offset(2.8f * u, 7.4f * u),
        size = Size(13.8f * u, 13.8f * u),
        cornerRadius = CornerRadius(4.2f * u, 4.2f * u)
    )
}

private fun DrawScope.drawBoldBento4(u: Float, primary: Color, secondary: Color) {
    // 4-square bold duotone bento grid
    val r = CornerRadius(2.8f * u, 2.8f * u)
    val tile = Size(7.8f * u, 7.8f * u)
    drawRoundRect(color = primary, topLeft = Offset(3.0f * u, 3.0f * u), size = tile, cornerRadius = r)
    drawRoundRect(color = secondary, topLeft = Offset(13.2f * u, 3.0f * u), size = tile, cornerRadius = r)
    drawRoundRect(color = secondary, topLeft = Offset(3.0f * u, 13.2f * u), size = tile, cornerRadius = r)
    drawRoundRect(color = primary, topLeft = Offset(13.2f * u, 13.2f * u), size = tile, cornerRadius = r)
}

private fun DrawScope.drawBoldWallet(u: Float, primary: Color, secondary: Color) {
    // Secondary top card peek
    drawRoundRect(
        color = secondary,
        topLeft = Offset(4.4f * u, 3.2f * u),
        size = Size(14.8f * u, 6.2f * u),
        cornerRadius = CornerRadius(3.0f * u, 3.0f * u)
    )
    // Solid chunky wallet body
    drawRoundRect(
        color = primary,
        topLeft = Offset(2.4f * u, 6.2f * u),
        size = Size(18.6f * u, 14.4f * u),
        cornerRadius = CornerRadius(4.6f * u, 4.6f * u)
    )
    // Clasp pocket accent (semi-translucent dark/light contrast pill)
    drawRoundRect(
        color = Color(0xFF0F172A).copy(alpha = 0.28f),
        topLeft = Offset(14.2f * u, 10.6f * u),
        size = Size(7.2f * u, 5.4f * u),
        cornerRadius = CornerRadius(2.7f * u, 2.7f * u)
    )
    drawCircle(color = Color.White.copy(alpha = 0.92f), radius = 1.45f * u, center = Offset(16.9f * u, 13.3f * u))
}

private fun DrawScope.drawBoldPuzzle(u: Float, primary: Color, secondary: Color) {
    // Secondary right & top connector nubs
    drawCircle(color = secondary, radius = 3.1f * u, center = Offset(11.4f * u, 5.2f * u))
    drawCircle(color = secondary, radius = 3.1f * u, center = Offset(19.0f * u, 13.6f * u))
    // Solid primary chunky puzzle body
    drawRoundRect(
        color = primary,
        topLeft = Offset(3.4f * u, 6.4f * u),
        size = Size(14.4f * u, 14.4f * u),
        cornerRadius = CornerRadius(4.2f * u, 4.2f * u)
    )
    // Center modular dot
    drawCircle(color = Color.White.copy(alpha = 0.45f), radius = 2.0f * u, center = Offset(10.6f * u, 13.6f * u))
}

private fun DrawScope.drawBoldShieldCheck(u: Float, primary: Color, secondary: Color) {
    val shield = Path().apply {
        moveTo(12.0f * u, 2.2f * u)
        cubicTo(15.2f * u, 4.1f * u, 18.0f * u, 4.5f * u, 20.2f * u, 5.0f * u)
        lineTo(20.2f * u, 11.4f * u)
        cubicTo(20.2f * u, 16.6f * u, 16.5f * u, 20.1f * u, 12.0f * u, 21.8f * u)
        cubicTo(7.5f * u, 20.1f * u, 3.8f * u, 16.6f * u, 3.8f * u, 11.4f * u)
        lineTo(3.8f * u, 5.0f * u)
        cubicTo(6.0f * u, 4.5f * u, 8.8f * u, 4.1f * u, 12.0f * u, 2.2f * u)
        close()
    }
    // Secondary filled shield body
    drawPath(shield, color = secondary, style = Fill)
    // Thick primary shield border + crisp checkmark
    drawPath(shield, color = primary, style = Stroke(width = 2.0f * u, join = StrokeJoin.Round))
    val check = Path().apply {
        moveTo(8.2f * u, 12.2f * u)
        lineTo(10.9f * u, 14.9f * u)
        lineTo(16.0f * u, 9.4f * u)
    }
    drawPath(
        check,
        color = primary,
        style = Stroke(width = 2.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawBoldDownloadTray(u: Float, primary: Color, secondary: Color) {
    // Secondary filled tray pill
    drawRoundRect(
        color = secondary,
        topLeft = Offset(2.8f * u, 14.2f * u),
        size = Size(18.4f * u, 6.8f * u),
        cornerRadius = CornerRadius(3.4f * u, 3.4f * u)
    )
    // Primary chunky downward arrow
    drawLine(
        color = primary,
        start = Offset(12.0f * u, 3.2f * u),
        end = Offset(12.0f * u, 15.0f * u),
        strokeWidth = 2.8f * u,
        cap = StrokeCap.Round
    )
    val head = Path().apply {
        moveTo(7.4f * u, 10.6f * u)
        lineTo(12.0f * u, 15.6f * u)
        lineTo(16.6f * u, 10.6f * u)
    }
    drawPath(
        head,
        color = primary,
        style = Stroke(width = 2.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    // Primary tray bottom accent bar
    drawLine(
        color = primary,
        start = Offset(6.8f * u, 19.0f * u),
        end = Offset(17.2f * u, 19.0f * u),
        strokeWidth = 2.2f * u,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawBoldInfoCircle(u: Float, primary: Color, secondary: Color) {
    // Secondary soft filled circle
    drawCircle(color = secondary, radius = 9.4f * u, center = Offset(12f * u, 12f * u))
    // Primary thick circle rim
    drawCircle(
        color = primary,
        radius = 8.4f * u,
        center = Offset(12f * u, 12f * u),
        style = Stroke(width = 2.0f * u)
    )
    // Solid primary "i" dot & vertical stem
    drawCircle(color = primary, radius = 1.65f * u, center = Offset(12f * u, 7.8f * u))
    drawLine(
        color = primary,
        start = Offset(12f * u, 11.4f * u),
        end = Offset(12f * u, 16.8f * u),
        strokeWidth = 2.7f * u,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawBoldNewTab(u: Float, primary: Color, secondary: Color) {
    drawRoundRect(
        color = secondary,
        topLeft = Offset(3.0f * u, 3.0f * u),
        size = Size(18.0f * u, 18.0f * u),
        cornerRadius = CornerRadius(6.0f * u, 6.0f * u)
    )
    drawLine(
        color = primary,
        start = Offset(12f * u, 7.2f * u),
        end = Offset(12f * u, 16.8f * u),
        strokeWidth = 2.8f * u,
        cap = StrokeCap.Round
    )
    drawLine(
        color = primary,
        start = Offset(7.2f * u, 12f * u),
        end = Offset(16.8f * u, 12f * u),
        strokeWidth = 2.8f * u,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawBoldVideo(u: Float, primary: Color, secondary: Color) {
    drawRoundRect(
        color = secondary,
        topLeft = Offset(2.6f * u, 3.6f * u),
        size = Size(18.8f * u, 16.8f * u),
        cornerRadius = CornerRadius(5.2f * u, 5.2f * u)
    )
    val play = Path().apply {
        moveTo(9.4f * u, 8.2f * u)
        lineTo(16.6f * u, 12.0f * u)
        lineTo(9.4f * u, 15.8f * u)
        close()
    }
    drawPath(play, color = primary, style = Fill)
}

private fun DrawScope.drawBoldSparkle(u: Float, primary: Color, secondary: Color) {
    val bigStar = Path().apply {
        moveTo(10.8f * u, 2.4f * u)
        quadraticTo(11.8f * u, 10.6f * u, 19.6f * u, 11.6f * u)
        quadraticTo(11.8f * u, 12.6f * u, 10.8f * u, 20.8f * u)
        quadraticTo(9.8f * u, 12.6f * u, 2.0f * u, 11.6f * u)
        quadraticTo(9.8f * u, 10.6f * u, 10.8f * u, 2.4f * u)
        close()
    }
    drawPath(bigStar, color = primary, style = Fill)
    val smallStar = Path().apply {
        moveTo(18.4f * u, 3.0f * u)
        quadraticTo(18.8f * u, 5.8f * u, 21.6f * u, 6.2f * u)
        quadraticTo(18.8f * u, 6.6f * u, 18.4f * u, 9.4f * u)
        quadraticTo(18.0f * u, 6.6f * u, 15.2f * u, 6.2f * u)
        quadraticTo(18.0f * u, 5.8f * u, 18.4f * u, 3.0f * u)
        close()
    }
    drawPath(smallStar, color = secondary, style = Fill)
}

private fun DrawScope.drawBoldInfinity(u: Float, primary: Color, secondary: Color) {
    drawCircle(color = secondary, radius = 4.5f * u, center = Offset(7.2f * u, 12.0f * u))
    drawCircle(color = secondary, radius = 4.5f * u, center = Offset(16.8f * u, 12.0f * u))
    val loop = Path().apply {
        moveTo(12.0f * u, 12.0f * u)
        cubicTo(9.6f * u, 7.6f * u, 3.4f * u, 7.6f * u, 3.4f * u, 12.0f * u)
        cubicTo(3.4f * u, 16.4f * u, 9.6f * u, 16.4f * u, 12.0f * u, 12.0f * u)
        cubicTo(14.4f * u, 7.6f * u, 20.6f * u, 7.6f * u, 20.6f * u, 12.0f * u)
        cubicTo(20.6f * u, 16.4f * u, 14.4f * u, 16.4f * u, 12.0f * u, 12.0f * u)
    }
    drawPath(loop, color = primary, style = Stroke(width = 2.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawBoldMenuLines(u: Float, primary: Color, secondary: Color) {
    drawRoundRect(
        color = primary,
        topLeft = Offset(3.4f * u, 5.2f * u),
        size = Size(17.2f * u, 3.0f * u),
        cornerRadius = CornerRadius(1.5f * u, 1.5f * u)
    )
    drawRoundRect(
        color = secondary,
        topLeft = Offset(3.4f * u, 10.5f * u),
        size = Size(17.2f * u, 3.0f * u),
        cornerRadius = CornerRadius(1.5f * u, 1.5f * u)
    )
    drawRoundRect(
        color = primary,
        topLeft = Offset(3.4f * u, 15.8f * u),
        size = Size(12.2f * u, 3.0f * u),
        cornerRadius = CornerRadius(1.5f * u, 1.5f * u)
    )
}

private fun DrawScope.drawBoldBookmark(u: Float, primary: Color, secondary: Color, active: Boolean) {
    val ribbon = Path().apply {
        moveTo(4.8f * u, 6.2f * u)
        cubicTo(4.8f * u, 3.8f * u, 6.2f * u, 2.6f * u, 9.0f * u, 2.6f * u)
        lineTo(15.0f * u, 2.6f * u)
        cubicTo(17.8f * u, 2.6f * u, 19.2f * u, 3.8f * u, 19.2f * u, 6.2f * u)
        lineTo(19.2f * u, 19.6f * u)
        cubicTo(19.2f * u, 21.1f * u, 17.9f * u, 21.7f * u, 16.6f * u, 20.9f * u)
        lineTo(12.0f * u, 17.9f * u)
        lineTo(7.4f * u, 20.9f * u)
        cubicTo(6.1f * u, 21.7f * u, 4.8f * u, 21.1f * u, 4.8f * u, 19.6f * u)
        close()
    }
    drawPath(ribbon, color = if (active) primary else secondary, style = Fill)
    drawPath(ribbon, color = primary, style = Stroke(width = 1.9f * u, join = StrokeJoin.Round))
    drawLine(
        color = if (active) Color.White.copy(alpha = 0.85f) else primary,
        start = Offset(8.4f * u, 8.2f * u),
        end = Offset(15.6f * u, 8.2f * u),
        strokeWidth = 2.3f * u,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawBoldCast(u: Float, primary: Color, secondary: Color) {
    drawRoundRect(
        color = secondary,
        topLeft = Offset(3.0f * u, 3.8f * u),
        size = Size(18.0f * u, 15.8f * u),
        cornerRadius = CornerRadius(4.2f * u, 4.2f * u)
    )
    val rect1 = Rect(left = -1.2f * u, top = 14.4f * u, right = 8.8f * u, bottom = 24.4f * u)
    val rect2 = Rect(left = -5.0f * u, top = 10.6f * u, right = 12.6f * u, bottom = 28.2f * u)
    drawArc(color = primary, startAngle = -90f, sweepAngle = 90f, useCenter = false, topLeft = rect1.topLeft, size = rect1.size, style = Stroke(width = 2.4f * u, cap = StrokeCap.Round))
    drawArc(color = primary, startAngle = -90f, sweepAngle = 90f, useCenter = false, topLeft = rect2.topLeft, size = rect2.size, style = Stroke(width = 2.4f * u, cap = StrokeCap.Round))
    drawCircle(color = primary, radius = 1.8f * u, center = Offset(4.4f * u, 19.0f * u))
}

private fun DrawScope.drawBoldDesktop(u: Float, primary: Color, secondary: Color) {
    drawRoundRect(
        color = secondary,
        topLeft = Offset(2.6f * u, 3.8f * u),
        size = Size(18.8f * u, 12.6f * u),
        cornerRadius = CornerRadius(3.8f * u, 3.8f * u)
    )
    drawRoundRect(
        color = primary,
        topLeft = Offset(2.6f * u, 3.8f * u),
        size = Size(18.8f * u, 12.6f * u),
        cornerRadius = CornerRadius(3.8f * u, 3.8f * u),
        style = Stroke(width = 2.1f * u)
    )
    drawLine(color = primary, start = Offset(12.0f * u, 16.6f * u), end = Offset(12.0f * u, 20.0f * u), strokeWidth = 2.6f * u, cap = StrokeCap.Round)
    drawLine(color = primary, start = Offset(7.6f * u, 20.2f * u), end = Offset(16.4f * u, 20.2f * u), strokeWidth = 2.6f * u, cap = StrokeCap.Round)
}

private fun DrawScope.drawBoldSun(u: Float, primary: Color, secondary: Color) {
    drawCircle(color = primary, radius = 5.0f * u, center = Offset(12f * u, 12f * u))
    for (i in 0 until 8) {
        val angle = i * (PI / 4.0)
        val inner = 7.4f * u
        val outer = 9.8f * u
        val sx = 12f * u + inner * cos(angle).toFloat()
        val sy = 12f * u + inner * sin(angle).toFloat()
        val ex = 12f * u + outer * cos(angle).toFloat()
        val ey = 12f * u + outer * sin(angle).toFloat()
        drawLine(
            color = if (i % 2 == 0) primary else secondary,
            start = Offset(sx, sy),
            end = Offset(ex, ey),
            strokeWidth = 2.4f * u,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawBoldSettings(u: Float, primary: Color, secondary: Color) {
    val cx = 12f * u
    val cy = 12f * u
    val path = Path()
    val steps = 72
    for (i in 0..steps) {
        val angle = (i.toDouble() / steps) * 2.0 * PI
        val radius = (8.2f + 1.55f * cos(6.0 * angle).toFloat()) * u
        val x = cx + radius * cos(angle).toFloat()
        val y = cy + radius * sin(angle).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = secondary, style = Fill)
    drawPath(path, color = primary, style = Stroke(width = 1.9f * u, join = StrokeJoin.Round))
    drawCircle(color = primary, radius = 3.3f * u, center = Offset(cx, cy))
}

private fun DrawScope.drawBoldHistory(u: Float, primary: Color, secondary: Color) {
    drawCircle(color = secondary, radius = 8.8f * u, center = Offset(12f * u, 12f * u))
    drawArc(
        color = primary,
        startAngle = -140f,
        sweepAngle = 295f,
        useCenter = false,
        topLeft = Offset(3.4f * u, 3.4f * u),
        size = Size(17.2f * u, 17.2f * u),
        style = Stroke(width = 2.3f * u, cap = StrokeCap.Round)
    )
    val hands = Path().apply {
        moveTo(12.0f * u, 7.6f * u)
        lineTo(12.0f * u, 12.2f * u)
        lineTo(15.6f * u, 14.0f * u)
    }
    drawPath(hands, color = primary, style = Stroke(width = 2.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawBoldUpload(u: Float, primary: Color, secondary: Color) {
    drawRoundRect(
        color = secondary,
        topLeft = Offset(2.8f * u, 14.2f * u),
        size = Size(18.4f * u, 6.8f * u),
        cornerRadius = CornerRadius(3.4f * u, 3.4f * u)
    )
    drawLine(
        color = primary,
        start = Offset(12.0f * u, 15.4f * u),
        end = Offset(12.0f * u, 3.8f * u),
        strokeWidth = 2.8f * u,
        cap = StrokeCap.Round
    )
    val head = Path().apply {
        moveTo(7.4f * u, 8.2f * u)
        lineTo(12.0f * u, 3.4f * u)
        lineTo(16.6f * u, 8.2f * u)
    }
    drawPath(
        head,
        color = primary,
        style = Stroke(width = 2.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawBoldArrow(u: Float, primary: Color, secondary: Color, forward: Boolean) {
    drawLine(
        color = secondary,
        start = Offset(4.8f * u, 12.0f * u),
        end = Offset(19.2f * u, 12.0f * u),
        strokeWidth = 2.8f * u,
        cap = StrokeCap.Round
    )
    val chev = Path().apply {
        if (forward) {
            moveTo(12.6f * u, 6.2f * u)
            lineTo(18.8f * u, 12.0f * u)
            lineTo(12.6f * u, 17.8f * u)
        } else {
            moveTo(11.4f * u, 6.2f * u)
            lineTo(5.2f * u, 12.0f * u)
            lineTo(11.4f * u, 17.8f * u)
        }
    }
    drawPath(chev, color = primary, style = Stroke(width = 2.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawBoldFallbackDot(u: Float, primary: Color, secondary: Color) {
    drawCircle(color = secondary, radius = 8.8f * u, center = Offset(12f * u, 12f * u))
    drawCircle(color = primary, radius = 4.2f * u, center = Offset(12f * u, 12f * u))
}
