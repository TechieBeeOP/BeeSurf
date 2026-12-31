package com.example.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarBoldDuotoneIcon
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.LocalGlassStyle

enum class ActionMenuItemType {
    NEW_TAB,
    VIDEO_GRABBER,
    EXTENSIONS,
    GEMINI_AI,
    MUSE_AI,
    BROWSER_MENU
}

private data class QuickActionCardSpec(
    val type: ActionMenuItemType,
    val title: String,
    val subtitle: String,
    val icon: SolarIconKind,
    val badgeLightBg: Color,
    val badgeLightBorder: Color,
    val badgeLightIcon: Color,
    val badgeDarkTint: Color,
    val testTag: String
)

/**
 * Floating iOS 26 Liquid Glass "Quick Actions / Bee Surf Command Center" 3x2 card popup
 * anchored directly above the bottom floating navigation bar.
 */
@Composable
fun CenterActionMenuOverlay(
    visible: Boolean,
    activeExtensionCount: Int,
    onDismiss: () -> Unit,
    onSelect: (ActionMenuItemType) -> Unit,
    modifier: Modifier = Modifier
) {
    val glassStyle = LocalGlassStyle.current
    val isDark = glassStyle.isDark

    val titleColor = if (isDark) GlassWhite else Color(0xFF0F172A)
    val subtitleColor = if (isDark) GlassWhite.copy(alpha = 0.68f) else Color(0xFF475569)

    val extSubtitle = if (activeExtensionCount > 0) "$activeExtensionCount active" else "Manage"

    val cards = remember(extSubtitle) {
        listOf(
            QuickActionCardSpec(
                type = ActionMenuItemType.NEW_TAB,
                title = "New Tab",
                subtitle = "Instant",
                icon = SolarIconKind.NEW_TAB,
                badgeLightBg = Color(0xFFDFF1FF),
                badgeLightBorder = Color(0xFFBAE6FD),
                badgeLightIcon = Color(0xFF0284C7),
                badgeDarkTint = Color(0xFF38BDF8),
                testTag = "quick_action_new_tab"
            ),
            QuickActionCardSpec(
                type = ActionMenuItemType.VIDEO_GRABBER,
                title = "Video Grabber",
                subtitle = "Sniffer",
                icon = SolarIconKind.VIDEO,
                badgeLightBg = Color(0xFFFBE4E7),
                badgeLightBorder = Color(0xFFFECDD3),
                badgeLightIcon = Color(0xFFBE123C),
                badgeDarkTint = Color(0xFFFB7185),
                testTag = "quick_action_video_grabber"
            ),
            QuickActionCardSpec(
                type = ActionMenuItemType.EXTENSIONS,
                title = "Extensions",
                subtitle = extSubtitle,
                icon = SolarIconKind.EXTENSIONS,
                badgeLightBg = Color(0xFFEDE2FF),
                badgeLightBorder = Color(0xFFDDD6FE),
                badgeLightIcon = Color(0xFF7C3AED),
                badgeDarkTint = Color(0xFFA78BFA),
                testTag = "quick_action_extensions"
            ),
            QuickActionCardSpec(
                type = ActionMenuItemType.GEMINI_AI,
                title = "Gemini AI",
                subtitle = "Google AI",
                icon = SolarIconKind.SPARKLE,
                badgeLightBg = Color(0xFFDEF1FF),
                badgeLightBorder = Color(0xFFBAE6FD),
                badgeLightIcon = Color(0xFF0284C7),
                badgeDarkTint = Color(0xFF60A5FA),
                testTag = "quick_action_gemini_ai"
            ),
            QuickActionCardSpec(
                type = ActionMenuItemType.MUSE_AI,
                title = "Muse AI",
                subtitle = "Meta Agent",
                icon = SolarIconKind.INFINITY,
                badgeLightBg = Color(0xFFDCFCE7),
                badgeLightBorder = Color(0xFFBBF7D0),
                badgeLightIcon = Color(0xFF059669),
                badgeDarkTint = Color(0xFF34D399),
                testTag = "quick_action_muse_ai"
            ),
            QuickActionCardSpec(
                type = ActionMenuItemType.BROWSER_MENU,
                title = "Browser Menu",
                subtitle = "All Tools",
                icon = SolarIconKind.MENU_LINES,
                badgeLightBg = Color(0xFFFEF3C7),
                badgeLightBorder = Color(0xFFFDE68A),
                badgeLightIcon = Color(0xFFD97706),
                badgeDarkTint = Color(0xFFFBBF24),
                testTag = "quick_action_browser_menu"
            )
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(170)),
        exit = fadeOut(tween(140)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.34f else 0.16f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = scaleIn(
                    initialScale = 0.90f,
                    transformOrigin = TransformOrigin(0.5f, 1f),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + slideInVertically(initialOffsetY = { it / 7 }),
                exit = scaleOut(
                    targetScale = 0.93f,
                    transformOrigin = TransformOrigin(0.5f, 1f)
                ) + slideOutVertically(targetOffsetY = { it / 7 }),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 82.dp, start = 16.dp, end = 16.dp)
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {} // absorb inside taps
                        ),
                    shape = RoundedCornerShape(30.dp),
                    tone = GlassTone.OBSIDIAN_PANEL,
                    solidSurfaceAlpha = 0.94f,
                    elevation = 24.dp,
                    borderWidth = 1.15.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Header: Quick Actions / Bee Surf Command Center + Close button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Quick Actions",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = (-0.3).sp
                                    ),
                                    color = titleColor
                                )
                                Text(
                                    text = "Bee Surf Command Center",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Normal
                                    ),
                                    color = subtitleColor
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .testTag("quick_actions_close_button")
                                    .clickable(role = Role.Button, onClick = onDismiss),
                                contentAlignment = Alignment.Center
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.CLOSE,
                                    tint = if (isDark) GlassWhite.copy(alpha = 0.86f) else Color(0xFF334155),
                                    contentDescription = "Close Quick Actions",
                                    size = 20.dp
                                )
                            }
                        }

                        // 3x2 Grid of iOS 26 Liquid Glass Bento Action Cards
                        cards.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { card ->
                                    QuickActionTileCard(
                                        spec = card,
                                        isDark = isDark,
                                        titleColor = titleColor,
                                        subtitleColor = subtitleColor,
                                        onClick = { onSelect(card.type) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTileCard(
    spec: QuickActionCardSpec,
    isDark: Boolean,
    titleColor: Color,
    subtitleColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tileShape = RoundedCornerShape(20.dp)
    val iconTint = if (isDark) spec.badgeDarkTint else spec.badgeLightIcon

    Column(
        modifier = modifier
            .clip(tileShape)
            .testTag(spec.testTag)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Thick 28dp Solar Bold Duotone icon rendered directly on unified frosted glass surface (no squircle wrapper or border)
        SolarBoldDuotoneIcon(
            kind = spec.icon,
            tint = iconTint,
            contentDescription = spec.title,
            size = 28.dp
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = spec.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.15).sp
            ),
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = spec.subtitle,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Normal
            ),
            color = subtitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
