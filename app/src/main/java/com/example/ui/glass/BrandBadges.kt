package com.example.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BtcTileBg
import com.example.ui.theme.BtcTileFg
import com.example.ui.theme.EthTileBg
import com.example.ui.theme.EthTileFg
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.PlusJakartaSans
import com.example.ui.theme.SolTileBg
import com.example.ui.theme.UniswapTileBg
import com.example.ui.theme.UniswapTileFg

/**
 * Multicolor Google-style 'G' search engine glyph matching Reference Image 1.
 */
@Composable
fun SearchEngineGlyph(
    engineId: String,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp
) {
    when (engineId) {
        "GOOGLE" -> {
            Canvas(modifier = modifier.size(size)) {
                val strokeWidth = this.size.minDimension * 0.21f
                val inset = strokeWidth / 2f
                val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
                val topLeft = Offset(inset, inset)
                // Red top
                drawArc(
                    color = Color(0xFFEA4335),
                    startAngle = -140f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
                // Yellow left
                drawArc(
                    color = Color(0xFFFBBC05),
                    startAngle = 155f,
                    sweepAngle = 68f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
                // Green bottom
                drawArc(
                    color = Color(0xFF34A853),
                    startAngle = 45f,
                    sweepAngle = 112f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
                // Blue right
                drawArc(
                    color = Color(0xFF4285F4),
                    startAngle = -6f,
                    sweepAngle = 56f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
                // Horizontal bar of G
                drawLine(
                    color = Color(0xFF4285F4),
                    start = Offset(center.x, center.y),
                    end = Offset(this.size.width - inset * 0.6f, center.y),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Butt
                )
            }
        }
        else -> {
            val (letter, bg) = when (engineId) {
                "DUCKDUCKGO" -> "D" to Color(0xFFDE5833)
                "BRAVE" -> "B" to Color(0xFFFB542B)
                "BING" -> "b" to Color(0xFF008373)
                else -> "S" to Color(0xFF6573FF)
            }
            Box(
                modifier = modifier
                    .size(size)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = letter,
                    color = Color.White,
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

/**
 * Multicolor Visual Search (Lens-style) glyph matching Reference Image 1.
 */
@Composable
fun VisualSearchGlyph(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.12f
        val r = w * 0.28f

        // Top-left blue corner
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = 180f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(sw, sw * 1.4f),
            size = Size(r * 2f, r * 2f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        // Top-right yellow corner
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 270f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w - sw - r * 2f, sw * 1.4f),
            size = Size(r * 2f, r * 2f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        // Bottom-left red corner
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 90f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(sw, h - sw - r * 2f),
            size = Size(r * 2f, r * 2f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        // Center blue lens dot
        drawCircle(
            color = Color(0xFF4285F4),
            radius = w * 0.16f,
            center = Offset(w * 0.50f, h * 0.54f)
        )
        // Bottom-right green dot
        drawCircle(
            color = Color(0xFF34A853),
            radius = w * 0.10f,
            center = Offset(w * 0.78f, h * 0.78f)
        )
    }
}

/**
 * Multicolor Voice Search Microphone glyph matching Reference Image 1.
 */
@Composable
fun VoiceSearchGlyph(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.12f

        // Capsule mic head (blue)
        drawRoundRect(
            color = Color(0xFF4285F4),
            topLeft = Offset(w * 0.36f, h * 0.10f),
            size = Size(w * 0.28f, h * 0.46f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        // Yellow/red cradle arc
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 90f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w * 0.22f, h * 0.24f),
            size = Size(w * 0.56f, h * 0.48f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 0f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w * 0.22f, h * 0.24f),
            size = Size(w * 0.56f, h * 0.48f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        // Green stem
        drawLine(
            color = Color(0xFF34A853),
            start = Offset(w * 0.50f, h * 0.73f),
            end = Offset(w * 0.50f, h * 0.90f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Pastel rounded-square Speed Dial emblem for ETH, Uniswap, BTC, SOL, and custom shortcuts.
 */
@Composable
fun SpeedDialIconTile(
    iconKey: String,
    fallbackTitle: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val shape = RoundedCornerShape(13.dp)
    when (iconKey.uppercase()) {
        "ETH" -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(EthTileBg)
                    .border(0.8.dp, GlassWhite.copy(alpha = 0.6f), shape),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(size * 0.58f)) {
                    val cx = this.size.width / 2f
                    val top = Path().apply {
                        moveTo(cx, 0f)
                        lineTo(this@Canvas.size.width * 0.86f, this@Canvas.size.height * 0.52f)
                        lineTo(cx, this@Canvas.size.height * 0.68f)
                        lineTo(this@Canvas.size.width * 0.14f, this@Canvas.size.height * 0.52f)
                        close()
                    }
                    val bottom = Path().apply {
                        moveTo(cx, this@Canvas.size.height * 0.76f)
                        lineTo(this@Canvas.size.width * 0.84f, this@Canvas.size.height * 0.59f)
                        lineTo(cx, this@Canvas.size.height)
                        lineTo(this@Canvas.size.width * 0.16f, this@Canvas.size.height * 0.59f)
                        close()
                    }
                    drawPath(top, color = EthTileFg)
                    drawPath(bottom, color = EthTileFg.copy(alpha = 0.72f))
                }
            }
        }
        "UNISWAP" -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(UniswapTileBg)
                    .border(0.8.dp, GlassWhite.copy(alpha = 0.6f), shape),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(size * 0.56f)) {
                    val cx = this.size.width / 2f
                    // Stylized rose-pink faceted prism matching Image 1's second left pastel badge
                    val diamond = Path().apply {
                        moveTo(cx, 0f)
                        lineTo(this@Canvas.size.width * 0.86f, this@Canvas.size.height * 0.50f)
                        lineTo(cx, this@Canvas.size.height)
                        lineTo(this@Canvas.size.width * 0.14f, this@Canvas.size.height * 0.50f)
                        close()
                    }
                    drawPath(diamond, color = UniswapTileFg)
                    val innerCut = Path().apply {
                        moveTo(cx, this@Canvas.size.height * 0.22f)
                        lineTo(this@Canvas.size.width * 0.72f, this@Canvas.size.height * 0.50f)
                        lineTo(cx, this@Canvas.size.height * 0.72f)
                        close()
                    }
                    drawPath(innerCut, color = Color.White.copy(alpha = 0.35f))
                }
            }
        }
        "BTC" -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(BtcTileBg)
                    .border(0.8.dp, GlassWhite.copy(alpha = 0.6f), shape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "₿",
                    color = BtcTileFg,
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 23.sp
                )
            }
        }
        "SOL" -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(SolTileBg)
                    .border(0.8.dp, GlassWhite.copy(alpha = 0.6f), shape),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(size * 0.56f)) {
                    val w = this.size.width
                    val h = this.size.height
                    val barH = h * 0.20f
                    val skew = w * 0.14f
                    val solBrush = Brush.horizontalGradient(
                        listOf(Color(0xFF9945FF), Color(0xFF14F195))
                    )
                    // Top bar (slanted right)
                    drawPath(
                        Path().apply {
                            moveTo(skew, h * 0.12f)
                            lineTo(w, h * 0.12f)
                            lineTo(w - skew, h * 0.12f + barH)
                            lineTo(0f, h * 0.12f + barH)
                            close()
                        },
                        brush = solBrush
                    )
                    // Middle bar (slanted left)
                    drawPath(
                        Path().apply {
                            moveTo(0f, h * 0.41f)
                            lineTo(w - skew, h * 0.41f)
                            lineTo(w, h * 0.41f + barH)
                            lineTo(skew, h * 0.41f + barH)
                            close()
                        },
                        brush = solBrush
                    )
                    // Bottom bar (slanted right)
                    drawPath(
                        Path().apply {
                            moveTo(skew, h * 0.70f)
                            lineTo(w, h * 0.70f)
                            lineTo(w - skew, h * 0.70f + barH)
                            lineTo(0f, h * 0.70f + barH)
                            close()
                        },
                        brush = solBrush
                    )
                }
            }
        }
        else -> {
            val palette = listOf(
                Color(0xFFC4E3FF) to Color(0xFF2B6CB0),
                Color(0xFFDDD2FB) to Color(0xFF6B46C1),
                Color(0xFFFCE2A6) to Color(0xFFB7791F),
                Color(0xFFDCF6EB) to Color(0xFF0F766E),
                Color(0xFFFBA894) to Color(0xFFC05621)
            )
            val pair = palette[(fallbackTitle.hashCode().and(0x7FFFFFFF)) % palette.size]
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(pair.first)
                    .border(0.8.dp, GlassWhite.copy(alpha = 0.55f), shape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = fallbackTitle.trim().take(1).uppercase().ifEmpty { "W" },
                    color = pair.second,
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp
                )
            }
        }
    }
}
