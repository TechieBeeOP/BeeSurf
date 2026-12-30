package com.example.ui.features

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.PendingPopupPrompt
import com.example.engine.UrlResolver
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.theme.LocalGlassStyle

/**
 * Confirmation card for a page-initiated popup or new window. Uses the same frosted glass
 * surface as the rest of the app, so it follows the current glass theme (dark or light).
 */
@Composable
fun PopupConfirmDialog(
    prompt: PendingPopupPrompt?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = prompt != null,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        prompt?.let { p ->
            val style = LocalGlassStyle.current
            val tone = if (style.isDark) GlassTone.FROSTED_DARK else GlassTone.FROSTED_LIGHT
            val primaryText = if (style.isDark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
            val secondaryText = if (style.isDark) Color(0xFFCBD5E1) else Color(0xFF475569)
            val accent = style.accentColor

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.BottomCenter
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp)
                        // Taps on the card itself must not reach the dimmed background
                        .clickable(onClick = {}),
                    shape = RoundedCornerShape(28.dp),
                    tone = tone
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "POPUP REQUEST",
                            color = secondaryText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = UrlResolver.extractDisplayHost(p.url).ifBlank { p.url },
                            color = primaryText,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = p.url,
                            color = secondaryText,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "This page wants to open a new window. Do you want to open it?",
                            color = primaryText,
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PopupButton(
                                label = "NO",
                                background = if (style.isDark) Color(0x33FFFFFF) else Color(0x1A0F172A),
                                textColor = primaryText,
                                modifier = Modifier.weight(1f),
                                onClick = onDismiss
                            )
                            PopupButton(
                                label = "YES",
                                background = accent,
                                textColor = Color.White,
                                modifier = Modifier.weight(1f),
                                onClick = onConfirm
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupButton(
    label: String,
    background: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .background(background, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = textColor, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}
