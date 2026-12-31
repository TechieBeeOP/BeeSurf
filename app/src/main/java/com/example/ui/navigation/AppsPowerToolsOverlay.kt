package com.example.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

enum class PowerToolAction {
    WEB3_WALLET,
    BOOKMARKS,
    DOWNLOADS,
    EXTENSIONS,
    TOGGLE_AD_BLOCKER,
    FIND_IN_PAGE,
    TOGGLE_DESKTOP_VIEW,
    TOGGLE_AUTO_THEME,
    SETTINGS,
    HISTORY,
    SAVE_PAGE,
    SHARE_PAGE
}

private data class PowerToolCardSpec(
    val action: PowerToolAction,
    val title: String,
    val subtitle: String,
    val icon: SolarIconKind,
    val badgeLightBg: Color,
    val badgeLightBorder: Color,
    val badgeLightIcon: Color,
    val badgeDarkTint: Color,
    val isHighlighted: Boolean = false,
    val highlightTitleAccent: Boolean = false,
    val testTag: String
)

/**
 * Floating iOS 26 Liquid Glass "Apps & Power Tools" 3x3 card menu + 3-pill utility row,
 * hovering cleanly directly above the bottom floating navigation bar.
 * Light mode: title, subtitles, card labels and pill labels are white for readability over the glass.
 */
@Composable
fun AppsPowerToolsOverlay(
    visible: Boolean,
    bookmarkCount: Int,
    activeDownloadsCount: Int,
    adBlockerEnabled: Boolean,
    desktopModeEnabled: Boolean,
    isLightThemeMode: Boolean,
    isCurrentPageBookmarked: Boolean,
    onDismiss: () -> Unit,
    onAction: (PowerToolAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val glassStyle = LocalGlassStyle.current
    val isDark = glassStyle.isDark

    // Dark: unchanged. Light: white text for readability over the glass sheet.
    val titleColor = if (isDark) GlassWhite else Color.Black
    val subtitleColor = if (isDark) GlassWhite.copy(alpha = 0.68f) else Color.Black.copy(alpha = 0.68f)

    val downloadsSub = if (activeDownloadsCount > 0) "$activeDownloadsCount active" else "Queue"

    val cards = remember(
        bookmarkCount,
        downloadsSub,
        adBlockerEnabled,
        desktopModeEnabled,
        isLightThemeMode
    ) {
        listOf(
            PowerToolCardSpec(
                action = PowerToolAction.WEB3_WALLET,
                title = "Web3 Wallet",
                subtitle = "Multi-chain",
                icon = SolarIconKind.WALLET,
                badgeLightBg = Color(0xFFFEF3C7),
                badgeLightBorder = Color(0xFFFDE68A),
                badgeLightIcon = Color(0xFFB45309),
                badgeDarkTint = Color(0xFFFBBF24),
                testTag = "power_tool_wallet"
            ),
            PowerToolCardSpec(
                action = PowerToolAction.BOOKMARKS,
                title = "Bookmarks",
                subtitle = "$bookmarkCount saved",
                icon = SolarIconKind.BOOKMARKS,
                badgeLightBg = Color(0xFFFCE7F3),
                badgeLightBorder = Color(0xFFFBCFE8),
                badgeLightIcon = Color(0xFFBE123C),
                badgeDarkTint = Color(0xFFFB7185),
                testTag = "power_tool_bookmarks"
            ),
            PowerToolCardSpec(
                action = PowerToolAction.DOWNLOADS,
                title = "Downloads",
                subtitle = downloadsSub,
                icon = SolarIconKind.DOWNLOADS,
                badgeLightBg = Color(0xFFDFEEFF),
                badgeLightBorder = Color(0xFFBAE6FD),
                badgeLightIcon = Color(0xFF0369A1),
                badgeDarkTint = Color(0xFF38BDF8),
                testTag = "power_tool_downloads"
            ),
            PowerToolCardSpec(
                action = PowerToolAction.EXTENSIONS,
                title = "Extensions",
                subtitle = "Popup Hub",
                icon = SolarIconKind.EXTENSIONS,
                badgeLightBg = Color(0xFFEDE2FF),
                badgeLightBorder = Color(0xFFDDD6FE),
                badgeLightIcon = Color(0xFF7C3AED),
                badgeDarkTint = Color(0xFFA78BFA),
                testTag = "power_tool_extensions"
            ),
            PowerToolCardSpec(
                action = PowerToolAction.TOGGLE_AD_BLOCKER,
                title = "Ad-Blocker",
                subtitle = if (adBlockerEnabled) "Shield On" else "Shield Off",
                icon = SolarIconKind.SHIELD,
                badgeLightBg = Color(0xFFDCFCE7),
                badgeLightBorder = Color(0xFFBBF7D0),
                badgeLightIcon = Color(0xFF047857),
                badgeDarkTint = Color(0xFF34D399),
                isHighlighted = adBlockerEnabled,
                highlightTitleAccent = false,
                testTag = "power_tool_ad_blocker"
            ),
            PowerToolCardSpec(
                action = PowerToolAction.FIND_IN_PAGE,
                title = "Find in Page",
                subtitle = "Search this page",
                icon = SolarIconKind.SEARCH,
                badgeLightBg = Color(0xFFCCFBF1),
                badgeLightBorder = Color(0xFF99F6E4),
                badgeLightIcon = Color(0xFF0F766E),
                badgeDarkTint = Color(0xFF2DD4BF),
                testTag = "power_tool_find_in_page"
            ),
            PowerToolCardSpec(
                action = PowerToolAction.TOGGLE_DESKTOP_VIEW,
                title = "Desktop View",
                subtitle = if (desktopModeEnabled) "1280px Active" else "Mobile Mode",
                icon = SolarIconKind.DESKTOP,
                badgeLightBg = if (desktopModeEnabled) Color(0xFFE7C8A6) else Color(0xFFFEF3C7),
                badgeLightBorder = if (desktopModeEnabled) Color(0xFFD9B084) else Color(0xFFFDE68A),
                badgeLightIcon = Color(0xFFB45309),
                badgeDarkTint = Color(0xFFF59E0B),
                isHighlighted = desktopModeEnabled,
                highlightTitleAccent = desktopModeEnabled,
                testTag = "power_tool_desktop_view"
            ),
            PowerToolCardSpec(
                action = PowerToolAction.TOGGLE_AUTO_THEME,
                title = "Auto Theme",
                subtitle = if (isLightThemeMode) "Light Active" else "Dark Active",
                icon = SolarIconKind.SUN_THEME,
                badgeLightBg = Color(0xFFE5EAF2),
                badgeLightBorder = Color(0xFFD5DCE6),
                badgeLightIcon = Color(0xFF0F172A),
                badgeDarkTint = Color(0xFFE2E8F0),
                testTag = "power_tool_auto_theme"
            ),
            PowerToolCardSpec(
                action = PowerToolAction.SETTINGS,
                title = "Settings",
                subtitle = "Customize",
                icon = SolarIconKind.SETTINGS,
                badgeLightBg = Color(0xFFE5EAF2),
                badgeLightBorder = Color(0xFFD5DCE6),
                badgeLightIcon = Color(0xFF1E293B),
                badgeDarkTint = Color(0xFFCBD5E1),
                testTag = "power_tool_settings"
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
                    transformOrigin = TransformOrigin(0.84f, 1f),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + slideInVertically(initialOffsetY = { it / 7 }),
                exit = scaleOut(
                    targetScale = 0.93f,
                    transformOrigin = TransformOrigin(0.84f, 1f)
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
                            onClick = {} // absorb inside clicks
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
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Header: Apps & Power Tools + Close
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Apps & Power Tools",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = (-0.3).sp
                                ),
                                color = titleColor
                            )

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .testTag("power_tools_close_button")
                                    .clickable(role = Role.Button, onClick = onDismiss),
                                contentAlignment = Alignment.Center
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.CLOSE,
                                    tint = if (isDark) GlassWhite.copy(alpha = 0.86f) else Color.White,
                                    contentDescription = "Close Apps and Power Tools",
                                    size = 20.dp
                                )
                            }
                        }

                        // 3x3 Bento Power Tool Cards
                        cards.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { card ->
                                    PowerToolTileCard(
                                        spec = card,
                                        isDark = isDark,
                                        titleColor = titleColor,
                                        subtitleColor = subtitleColor,
                                        onClick = { onAction(card.action) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        // Bottom 3-Pill Utility Strip: History | Save | Share
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            UtilityActionPill(
                                label = "History",
                                icon = SolarIconKind.HISTORY,
                                isDark = isDark,
                                textColor = titleColor,
                                testTag = "power_tool_pill_history",
                                onClick = { onAction(PowerToolAction.HISTORY) },
                                modifier = Modifier.weight(1f)
                            )
                            UtilityActionPill(
                                label = if (isCurrentPageBookmarked) "Saved" else "Save",
                                icon = if (isCurrentPageBookmarked) SolarIconKind.BOOKMARK_ACTIVE else SolarIconKind.BOOKMARKS,
                                isDark = isDark,
                                textColor = if (isCurrentPageBookmarked) Color(0xFFD97706) else titleColor,
                                testTag = "power_tool_pill_save",
                                onClick = { onAction(PowerToolAction.SAVE_PAGE) },
                                modifier = Modifier.weight(1f)
                            )
                            UtilityActionPill(
                                label = "Share",
                                icon = SolarIconKind.UPLOAD,
                                isDark = isDark,
                                textColor = titleColor,
                                testTag = "power_tool_pill_share",
                                onClick = { onAction(PowerToolAction.SHARE_PAGE) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerToolTileCard(
    spec: PowerToolCardSpec,
    isDark: Boolean,
    titleColor: Color,
    subtitleColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tileShape = RoundedCornerShape(20.dp)
    val activeAccent = if (isDark) spec.badgeDarkTint else spec.badgeLightIcon

    // Borderless tiles directly on the unified glass sheet; subtle soft glow only when an active toggle is ON
    val tileBg by animateColorAsState(
        targetValue = when {
            spec.isHighlighted && isDark -> activeAccent.copy(alpha = 0.16f)
            spec.isHighlighted && !isDark -> activeAccent.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
        animationSpec = tween(220),
        label = "tool_bg"
    )

    val iconTint = if (isDark) spec.badgeDarkTint else spec.badgeLightIcon
    // Highlighted (active) tiles keep their accent colour; other tiles use the white text in light mode
    val resolvedTitleColor = if (spec.highlightTitleAccent) activeAccent else titleColor
    val resolvedSubtitleColor = if (spec.isHighlighted && !spec.highlightTitleAccent) activeAccent else subtitleColor

    Column(
        modifier = modifier
            .clip(tileShape)
            .background(tileBg)
            .testTag(spec.testTag)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Icon colour is unchanged; only the text labels change in light mode
        SolarBoldDuotoneIcon(
            kind = spec.icon,
            tint = iconTint,
            contentDescription = spec.title,
            size = 26.dp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = spec.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.15).sp
            ),
            color = resolvedTitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = spec.subtitle,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.sp,
                fontWeight = if (spec.isHighlighted) FontWeight.Medium else FontWeight.Normal
            ),
            color = resolvedSubtitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun UtilityActionPill(
    label: String,
    icon: SolarIconKind,
    isDark: Boolean,
    textColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(50)
    val pillBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF0F172A).copy(alpha = 0.22f)

    Row(
        modifier = modifier
            .height(44.dp)
            .clip(pillShape)
            .background(pillBg)
            .testTag(testTag)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SolarBoldDuotoneIcon(
            kind = icon,
            tint = textColor,
            contentDescription = label,
            size = 19.dp
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
