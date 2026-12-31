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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.db.ClosedTabEntity
import com.example.data.db.TabEntity
import com.example.engine.UrlResolver
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.LocalGlassStyle

/**
 * Floating iOS 26 Liquid Glass Tabs Popup List anchored directly above the bottom navigation bar's
 * Tabs button — replaces the separate full-screen Tabs page so switching, creating, closing,
 * and restoring tabs happens seamlessly right over the current page.
 * Light mode: all text and icons (except favicons and the red destructive action) are white for readability.
 */
@Composable
fun TabsPopupOverlay(
    visible: Boolean,
    tabs: List<TabEntity>,
    closedTabs: List<ClosedTabEntity>,
    activeTabId: String,
    showPrivate: Boolean,
    onTogglePrivate: (Boolean) -> Unit,
    onSelectTab: (TabEntity) -> Unit,
    onCloseTab: (TabEntity) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onRestoreClosedTab: (ClosedTabEntity) -> Unit,
    onCloseAllPrivate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassStyle = LocalGlassStyle.current
    // Dark: unchanged. Light: white text and icons for readability over the glass.
    val primaryText = if (glassStyle.isDark) GlassWhite else Color.Black
    val secondaryText = if (glassStyle.isDark) GlassWhite.copy(alpha = 0.64f) else Color.Black.copy(alpha = 0.68f)
    val dividerColor = if (glassStyle.isDark) GlassWhite.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.25f)

    val regularCount = tabs.count { !it.isPrivate }
    val privateCount = tabs.count { it.isPrivate }
    var showClosedSection by remember { mutableStateOf(false) }
    val filteredTabs = remember(tabs, showPrivate) {
        tabs.filter { it.isPrivate == showPrivate }.sortedBy { it.sortOrder }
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
                .background(Color.Black.copy(alpha = if (glassStyle.isDark) 0.24f else 0.14f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = scaleIn(
                    initialScale = 0.88f,
                    transformOrigin = TransformOrigin(0.76f, 1f),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + slideInVertically(initialOffsetY = { it / 10 }),
                exit = scaleOut(
                    targetScale = 0.90f,
                    transformOrigin = TransformOrigin(0.76f, 1f),
                    animationSpec = tween(140)
                ) + slideOutVertically(targetOffsetY = { it / 12 }),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(bottom = 80.dp, end = 16.dp, start = 16.dp)
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .widthIn(min = 256.dp, max = 304.dp)
                        .heightIn(max = 460.dp)
                        .testTag("tabs_popup_surface")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {} // absorb clicks inside popup
                        ),
                    shape = RoundedCornerShape(28.dp),
                    tone = GlassTone.OBSIDIAN_PANEL,
                    solidSurfaceAlpha = 0.94f,
                    elevation = 22.dp,
                    borderWidth = 1.25.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Compact iOS 26 Popup Header (Tabs / Private Toggle + New Tab button)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PopupModeChip(
                                    label = "Tabs ($regularCount)",
                                    selected = !showPrivate && !showClosedSection,
                                    accent = glassStyle.accentColor,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onClick = {
                                        showClosedSection = false
                                        onTogglePrivate(false)
                                    },
                                    testTag = "tabs_popup_regular_chip"
                                )
                                PopupModeChip(
                                    label = "Private ($privateCount)",
                                    selected = showPrivate && !showClosedSection,
                                    accent = Color(0xFFA78BFA),
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onClick = {
                                        showClosedSection = false
                                        onTogglePrivate(true)
                                    },
                                    testTag = "tabs_popup_private_chip"
                                )
                                PopupModeChip(
                                    label = "Closed (${closedTabs.size})",
                                    selected = showClosedSection,
                                    accent = Color(0xFF34D399),
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onClick = { showClosedSection = true },
                                    testTag = "tabs_popup_closed_chip"
                                )
                            }

                            IconButton(
                                onClick = { onNewTab(showPrivate) },
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("tabs_popup_new_tab")
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.NEW_TAB,
                                    tint = primaryText,
                                    contentDescription = "New Tab",
                                    size = 21.dp,
                                    strokeWidth = 1.5.dp
                                )
                            }
                        }

                        HorizontalDivider(color = dividerColor, thickness = 0.7.dp)

                        // Scrollable List of Open Tabs + Recently Closed Tabs (matching iOS 26 Safari popover list)
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            if (showClosedSection) {
                                if (closedTabs.isEmpty()) {
                                    item(key = "popup_empty_closed") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 20.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "No recently closed tabs",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = secondaryText
                                            )
                                        }
                                    }
                                } else {
                                    items(closedTabs.take(20), key = { "closed_tab_${it.id}" }) { closed ->
                                        ClosedTabPopupRow(
                                            title = closed.title.ifBlank { UrlResolver.extractDisplayHost(closed.url) },
                                            url = closed.url,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText,
                                            onClick = { onRestoreClosedTab(closed) }
                                        )
                                    }
                                }
                            } else if (filteredTabs.isEmpty()) {
                                item(key = "popup_empty_tabs") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(role = Role.Button) { onNewTab(showPrivate) }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SolarLineDuotoneIcon(
                                            kind = if (showPrivate) SolarIconKind.PRIVATE_TAB else SolarIconKind.NEW_TAB,
                                            tint = secondaryText,
                                            contentDescription = null,
                                            size = 20.dp,
                                            strokeWidth = 1.5.dp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = if (showPrivate) "Open a Private Tab" else "Open New Tab",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = secondaryText
                                        )
                                    }
                                }
                            } else {
                                items(filteredTabs, key = { it.id }) { tab ->
                                    val isActive = tab.id == activeTabId
                                    TabPopupRow(
                                        title = tab.title.ifBlank { "Home" },
                                        url = tab.url,
                                        isPrivate = tab.isPrivate,
                                        isActive = isActive,
                                        primaryText = primaryText,
                                        secondaryText = secondaryText,
                                        accent = if (tab.isPrivate) Color(0xFFA78BFA) else glassStyle.accentColor,
                                        onClick = { onSelectTab(tab) },
                                        onClose = { onCloseTab(tab) },
                                        testTag = "tab_popup_row_${tab.id}"
                                    )
                                }
                            }

                            if (showPrivate && privateCount > 0) {
                                item(key = "popup_clear_private") {
                                    HorizontalDivider(
                                        color = dividerColor,
                                        thickness = 0.7.dp,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(role = Role.Button, onClick = onCloseAllPrivate)
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SolarLineDuotoneIcon(
                                            kind = SolarIconKind.CLOSE,
                                            tint = Color(0xFFF87171),
                                            contentDescription = null,
                                            size = 18.dp,
                                            strokeWidth = 1.5.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Close All Private Tabs",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color(0xFFF87171)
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
}

@Composable
private fun PopupModeChip(
    label: String,
    selected: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val isDark = LocalGlassStyle.current.isDark
    val bgColor = if (selected) {
        accent.copy(alpha = if (isDark) 0.28f else 0.18f)
    } else {
        Color.Transparent
    }
    val borderColor = if (selected) {
        accent.copy(alpha = if (isDark) 0.65f else 0.45f)
    } else {
        Color.Transparent
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(0.8.dp, borderColor, RoundedCornerShape(14.dp))
            .testTag(testTag)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 12.sp
            ),
            color = if (selected) primaryText else secondaryText,
            maxLines = 1
        )
    }
}

@Composable
private fun TabPopupRow(
    title: String,
    url: String,
    isPrivate: Boolean,
    isActive: Boolean,
    primaryText: Color,
    secondaryText: Color,
    accent: Color,
    onClick: () -> Unit,
    onClose: () -> Unit,
    testTag: String
) {
    val isDark = LocalGlassStyle.current.isDark
    val host = remember(url) { UrlResolver.extractDisplayHost(url) }
    val rowBg = if (isActive) {
        accent.copy(alpha = if (isDark) 0.18f else 0.12f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(rowBg)
            .testTag(testTag)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TabFaviconBadge(
            host = host,
            isPrivate = isPrivate,
            isHome = host.isBlank(),
            tint = if (isActive) accent else secondaryText
        )

        Spacer(modifier = Modifier.width(11.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 14.5.sp
                    ),
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isActive) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
            }
            if (host.isNotBlank()) {
                Text(
                    text = host,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier.size(34.dp)
        ) {
            SolarLineDuotoneIcon(
                kind = SolarIconKind.CLOSE,
                tint = secondaryText,
                contentDescription = "Close $title",
                size = 16.dp,
                strokeWidth = 1.5.dp
            )
        }
    }
}

@Composable
private fun ClosedTabPopupRow(
    title: String,
    url: String,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit
) {
    val host = remember(url) { UrlResolver.extractDisplayHost(url) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TabFaviconBadge(
            host = host,
            isPrivate = false,
            isHome = false,
            tint = secondaryText
        )
        Spacer(modifier = Modifier.width(11.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = primaryText.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TabFaviconBadge(
    host: String,
    isPrivate: Boolean,
    isHome: Boolean,
    tint: Color
) {
    val isDark = LocalGlassStyle.current.isDark
    val badgeBg = if (isDark) GlassWhite.copy(alpha = 0.12f) else Color(0xFF0F172A).copy(alpha = 0.06f)
    val badgeBorder = if (isDark) GlassWhite.copy(alpha = 0.22f) else Color(0xFF0F172A).copy(alpha = 0.10f)

    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(badgeBg)
            .border(0.7.dp, badgeBorder, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (!isPrivate && !isHome && host.isNotBlank()) {
            AsyncImage(
                model = "https://www.google.com/s2/favicons?domain=$host&sz=64",
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(5.dp))
            )
        } else {
            SolarLineDuotoneIcon(
                kind = when {
                    isPrivate -> SolarIconKind.PRIVATE_TAB
                    isHome -> SolarIconKind.HOME
                    else -> SolarIconKind.BROWSE
                },
                tint = tint,
                contentDescription = null,
                size = 16.dp,
                strokeWidth = 1.5.dp
            )
        }
    }
}
