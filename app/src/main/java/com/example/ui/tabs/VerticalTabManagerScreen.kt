package com.example.ui.tabs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.ClosedTabEntity
import com.example.data.db.TabEntity
import com.example.engine.UrlResolver
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassStyle
import java.io.File

/**
 * BeeSurf Vertical Stack Tab Manager supporting Regular & Private browsing stacks,
 * live tab previews, duplicate, reorder, close, and restore recently closed tabs.
 */
@Composable
fun VerticalTabManagerScreen(
    tabs: List<TabEntity>,
    closedTabs: List<ClosedTabEntity>,
    activeTabId: String,
    showPrivate: Boolean,
    onTogglePrivate: (Boolean) -> Unit,
    onSelectTab: (TabEntity) -> Unit,
    onCloseTab: (TabEntity) -> Unit,
    onDuplicateTab: (TabEntity) -> Unit,
    onMoveTab: (TabEntity, Int) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onRestoreClosedTab: (ClosedTabEntity) -> Unit,
    onCloseAllPrivate: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val glassStyle = LocalGlassStyle.current
    val regularCount = tabs.count { !it.isPrivate }
    val privateCount = tabs.count { it.isPrivate }
    var showClosed by remember { mutableStateOf(false) }
    val filteredTabs = tabs.filter { it.isPrivate == showPrivate }.sortedBy { it.sortOrder }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                if (showPrivate) Color(0xFF120F24)
                else MaterialTheme.colorScheme.background
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Controls
            Row(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("tabs_back_button")
                ) {
                    SolarLineDuotoneIcon(
                        kind = SolarIconKind.BACK,
                        tint = MaterialTheme.colorScheme.onBackground,
                        contentDescription = stringResource(R.string.cd_navigate_back),
                        size = 24.dp
                    )
                }

                // Regular vs Private Segmented Liquid Glass Pill
                LiquidGlassSurface(
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(22.dp),
                    tone = GlassTone.OBSIDIAN_PANEL,
                    elevation = 6.dp
                ) {
                    Row(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                        TabModeSegment(
                            label = "Tabs ($regularCount)",
                            selected = !showPrivate && !showClosed,
                            accent = glassStyle.accentColor,
                            onClick = {
                                showClosed = false
                                onTogglePrivate(false)
                            },
                            modifier = Modifier.weight(1f).testTag("tabs_regular_segment")
                        )
                        TabModeSegment(
                            label = "Private ($privateCount)",
                            selected = showPrivate && !showClosed,
                            accent = Color(0xFFA78BFA),
                            onClick = {
                                showClosed = false
                                onTogglePrivate(true)
                            },
                            modifier = Modifier.weight(1f).testTag("tabs_private_segment")
                        )
                        TabModeSegment(
                            label = "Closed (${closedTabs.size})",
                            selected = showClosed,
                            accent = Color(0xFF34D399),
                            onClick = { showClosed = true },
                            modifier = Modifier.weight(1f).testTag("tabs_closed_segment")
                        )
                    }
                }

                if (showPrivate && privateCount > 0) {
                    IconButton(
                        onClick = onCloseAllPrivate,
                        modifier = Modifier.size(48.dp).testTag("tabs_close_all_private")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Close all private tabs",
                            tint = Color(0xFFFCA5A5)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(12.dp))
                }
            }

            // Recently Closed Restore Tray (when viewing regular tabs)
            if (false) {
                LazyRow(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(closedTabs.take(6), key = { it.id }) { closed ->
                        AssistChip(
                            onClick = { onRestoreClosedTab(closed) },
                            label = {
                                Text(
                                    text = "Restore: ${closed.title}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 170.dp)
                                )
                            },
                            leadingIcon = {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.HISTORY,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    contentDescription = null,
                                    size = 16.dp
                                )
                            }
                        )
                    }
                }
            }

            // Vertical Stack Tab Cards / Closed Tabs Section
            if (showClosed) {
                if (closedTabs.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.HISTORY,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                contentDescription = null,
                                size = 50.dp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No recently closed tabs",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(closedTabs, key = { "vtm_closed_${it.id}" }) { closed ->
                            LiquidGlassSurface(
                                modifier = Modifier
                                    .widthIn(max = 560.dp)
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { onRestoreClosedTab(closed) },
                                shape = RoundedCornerShape(20.dp),
                                tone = GlassTone.OBSIDIAN_PANEL,
                                elevation = 8.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.HISTORY,
                                        tint = Color(0xFF34D399),
                                        contentDescription = null,
                                        size = 20.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = closed.title.ifBlank { UrlResolver.extractDisplayHost(closed.url) },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = UrlResolver.extractDisplayHost(closed.url),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "Restore",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFF34D399)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (filteredTabs.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SolarLineDuotoneIcon(
                            kind = if (showPrivate) SolarIconKind.PRIVATE_TAB else SolarIconKind.BROWSE,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            contentDescription = null,
                            size = 50.dp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (showPrivate) "No private tabs open" else "No tabs open",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(onClick = { onNewTab(showPrivate) }) {
                            Text(if (showPrivate) "Open Private Tab" else "Open New Tab")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(filteredTabs, key = { _, item -> item.id }) { index, tab ->
                        val isActive = tab.id == activeTabId
                        LiquidGlassSurface(
                            modifier = Modifier
                                .widthIn(max = 560.dp)
                                .fillMaxWidth()
                                .height(186.dp)
                                .then(
                                    if (isActive) Modifier.border(
                                        2.dp,
                                        if (tab.isPrivate) Color(0xFFA78BFA) else glassStyle.accentColor,
                                        RoundedCornerShape(24.dp)
                                    ) else Modifier
                                )
                                .testTag("tab_card_${tab.id}")
                                .clickable(role = Role.Button) { onSelectTab(tab) },
                            shape = RoundedCornerShape(24.dp),
                            tone = GlassTone.OBSIDIAN_PANEL,
                            elevation = if (isActive) 16.dp else 8.dp
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Tab Card Header Bar
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (glassStyle.isDark) Color.Black.copy(alpha = 0.24f)
                                            else Color(0xFF0F172A).copy(alpha = 0.05f)
                                        )
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SolarLineDuotoneIcon(
                                        kind = if (tab.isPrivate) SolarIconKind.PRIVATE_TAB else SolarIconKind.BROWSE,
                                        tint = if (tab.isPrivate) Color(0xFFDDD6FE) else glassStyle.accentColor,
                                        contentDescription = null,
                                        size = 18.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tab.title.ifBlank { "New Tab" },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = UrlResolver.extractDisplayHost(tab.url).ifBlank { "BeeSurf Home" },
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveTab(tab, -1) },
                                        enabled = index > 0,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move tab up", modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(
                                        onClick = { onMoveTab(tab, 1) },
                                        enabled = index < filteredTabs.lastIndex,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move tab down", modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(
                                        onClick = { onDuplicateTab(tab) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        SolarLineDuotoneIcon(
                                            kind = SolarIconKind.DUPLICATE,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            contentDescription = "Duplicate tab",
                                            size = 17.dp
                                        )
                                    }
                                    IconButton(
                                        onClick = { onCloseTab(tab) },
                                        modifier = Modifier.size(34.dp).testTag("tab_close_${tab.id}")
                                    ) {
                                        SolarLineDuotoneIcon(
                                            kind = SolarIconKind.CLOSE,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            contentDescription = "Close tab",
                                            size = 18.dp
                                        )
                                    }
                                }

                                // Live Tab Preview Area
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    val thumbFile = tab.thumbnailPath?.let { File(it) }
                                    if (thumbFile != null && thumbFile.exists()) {
                                        AsyncImage(
                                            model = thumbFile,
                                            contentDescription = "Preview of ${tab.title}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(
                                                            when {
                                                                tab.isPrivate -> Color(0xFF241B42)
                                                                glassStyle.isDark -> Color(0xFF1A2238)
                                                                else -> Color(0xFFEAF0FA)
                                                            },
                                                            when {
                                                                tab.isPrivate -> Color(0xFF121726)
                                                                glassStyle.isDark -> Color(0xFF121726)
                                                                else -> Color(0xFFDFE8F6)
                                                            }
                                                        )
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = UrlResolver.extractDisplayHost(tab.url).ifBlank { "BeeSurf Start Page" },
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (glassStyle.isDark || tab.isPrivate) GlassWhite.copy(alpha = 0.55f) else Color(0xFF475569)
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

        // New Tab Floating Action Button
        FloatingActionButton(
            onClick = { onNewTab(showPrivate) },
            containerColor = if (showPrivate) Color(0xFF7C3AED) else glassStyle.accentColor,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(22.dp)
                .testTag("tabs_new_tab_fab")
        ) {
            SolarLineDuotoneIcon(
                kind = SolarIconKind.NEW_TAB,
                tint = Color.White,
                contentDescription = "Open new tab",
                size = 24.dp
            )
        }
    }
}

@Composable
private fun TabModeSegment(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalGlassStyle.current.isDark
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(19.dp))
            .background(if (selected) accent.copy(alpha = if (isDark) 0.28f else 0.20f) else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) {
                if (isDark) GlassWhite else MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}
