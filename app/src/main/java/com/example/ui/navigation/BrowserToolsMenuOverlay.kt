package com.example.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GlassTone
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.LiquidGlassSurface
import com.example.ui.theme.LocalGlassStyle

enum class BrowserMenuItemId(
    val title: String,
    val icon: ImageVector,
    val isToggle: Boolean = false
) {
    INCOGNITO("Switch to Incognito", Icons.Rounded.Lock),
    CLONE_TAB("Clone Tab", Icons.Rounded.Add),
    BLOCK_ADS("Block Ads", Icons.Rounded.Check, isToggle = true),
    DARK_MODE("Dark mode", Icons.Rounded.Info, isToggle = true),
    DESKTOP_SITE("Request desktop site", Icons.Rounded.Settings, isToggle = true),
    FIND_IN_PAGE("Find in Page", Icons.Rounded.Search),
    TRANSLATE("Translate page", Icons.Rounded.Info),
    VIEW_SOURCE("View page source", Icons.Rounded.Menu),
    COPY_LINK("Copy link", Icons.Rounded.Share),
    COPY_ALL_LINKS("Copy all tab links", Icons.Rounded.Share),
    SHARE_LINK("Share link", Icons.Rounded.Share),
    ADD_BOOKMARK("Add Bookmark", Icons.Rounded.Check),
    BOOKMARK_ALL("Bookmark all tabs", Icons.Rounded.Check),
    HISTORY("History", Icons.Rounded.Refresh),
    BOOKMARKS("Bookmarks", Icons.Rounded.Menu),
    DOWNLOADS("Downloads", Icons.Rounded.ArrowForward),
    CLEAR_DATA("Clear browsing data", Icons.Rounded.Delete),
    ADBLOCK_FILTERS("Manage adblock filters", Icons.Rounded.Lock),
    SITE_SETTINGS("Site settings", Icons.Rounded.Settings),
    SETTINGS("Settings", Icons.Rounded.Settings),
    ABOUT("About", Icons.Rounded.Info),
    EXIT_BROWSER("Exit Browser", Icons.Rounded.Close)
}

private fun parseOrderedItems(orderCsv: String): List<BrowserMenuItemId> {
    val all = BrowserMenuItemId.entries
    val byName = all.associateBy { it.name }
    val fromCsv = orderCsv.split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { byName[it] }
        .distinct()
    val missing = all.filter { it !in fromCsv }
    return fromCsv + missing
}

private fun parseHiddenIds(hiddenCsv: String): Set<String> {
    return hiddenCsv.split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toSet()
}

@Composable
fun BrowserToolsMenuOverlay(
    visible: Boolean,
    orderCsv: String,
    hiddenCsv: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isBookmarked: Boolean,
    adBlockerEnabled: Boolean,
    isDarkMode: Boolean,
    isDesktopMode: Boolean,
    onSaveOrder: (String) -> Unit,
    onSaveHidden: (String) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleBookmark: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onItemClick: (BrowserMenuItemId) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassStyle = LocalGlassStyle.current
    val primaryText = if (glassStyle.isDark) GlassWhite else Color.Black
    val secondaryText = if (glassStyle.isDark) GlassWhite.copy(alpha = 0.64f) else Color.Black.copy(alpha = 0.64f)
    val dividerColor = if (glassStyle.isDark) GlassWhite.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.12f)
    val accent = glassStyle.accentColor

    var isCustomizing by remember(visible) { mutableStateOf(false) }
    val orderedItems = remember(orderCsv) { parseOrderedItems(orderCsv) }
    val hiddenIds = remember(hiddenCsv) { parseHiddenIds(hiddenCsv) }
    val visibleItems = remember(orderedItems, hiddenIds) {
        orderedItems.filter { it.name !in hiddenIds }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(120)),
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
                    initialScale = 0.90f,
                    transformOrigin = TransformOrigin(0.08f, 0.0f),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeIn(tween(150)),
                exit = scaleOut(
                    targetScale = 0.92f,
                    transformOrigin = TransformOrigin(0.08f, 0.0f),
                    animationSpec = tween(120)
                ) + fadeOut(tween(120)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(top = 46.dp, start = 10.dp, end = 16.dp, bottom = 84.dp)
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .widthIn(min = 256.dp, max = 308.dp)
                        .heightIn(max = 520.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    shape = RoundedCornerShape(28.dp),
                    tone = GlassTone.OBSIDIAN_PANEL,
                    solidSurfaceAlpha = 0.94f,
                    elevation = 22.dp,
                    borderWidth = 1.25.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onBack(); onDismiss() },
                                enabled = canGoBack,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = primaryText.copy(alpha = if (canGoBack) 0.92f else 0.35f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onForward(); onDismiss() },
                                enabled = canGoForward,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.ArrowForward,
                                    contentDescription = "Forward",
                                    tint = primaryText.copy(alpha = if (canGoForward) 0.92f else 0.35f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onToggleBookmark(); onDismiss() },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "Bookmark",
                                    tint = if (isBookmarked) accent else primaryText.copy(alpha = 0.86f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onRefresh(); onDismiss() },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "Refresh",
                                    tint = primaryText.copy(alpha = 0.90f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onOpenSettings(); onDismiss() },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Settings,
                                    contentDescription = "Settings",
                                    tint = primaryText.copy(alpha = 0.90f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { isCustomizing = !isCustomizing },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isCustomizing) accent.copy(alpha = 0.22f) else Color.Transparent)
                            ) {
                                Icon(
                                    if (isCustomizing) Icons.Rounded.Check else Icons.Rounded.Edit,
                                    contentDescription = "Customize menu",
                                    tint = if (isCustomizing) accent else primaryText.copy(alpha = 0.92f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = dividerColor, thickness = 0.8.dp)

                        if (isCustomizing) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Customize Menu",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = primaryText
                                )
                                TextButton(onClick = {
                                    onSaveOrder("")
                                    onSaveHidden("")
                                }) {
                                    Text("Reset", color = accent, fontSize = 12.sp)
                                }
                            }
                            HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 4.dp)
                        ) {
                            val listToRender = if (isCustomizing) orderedItems else visibleItems
                            listToRender.forEachIndexed { index, item ->
                                if (isCustomizing) {
                                    val isVisible = item.name !in hiddenIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val nextHidden = if (isVisible) hiddenIds + item.name else hiddenIds - item.name
                                                onSaveHidden(nextHidden.joinToString(","))
                                            }
                                            .padding(start = 4.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isVisible,
                                            onCheckedChange = { checked ->
                                                val nextHidden = if (checked) hiddenIds - item.name else hiddenIds + item.name
                                                onSaveHidden(nextHidden.joinToString(","))
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = accent,
                                                uncheckedColor = secondaryText
                                            ),
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isVisible) primaryText else secondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            enabled = index > 0,
                                            onClick = {
                                                val mutable = orderedItems.toMutableList()
                                                val cur = mutable[index]
                                                mutable[index] = mutable[index - 1]
                                                mutable[index - 1] = cur
                                                onSaveOrder(mutable.joinToString(",") { it.name })
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.KeyboardArrowUp,
                                                contentDescription = "Move up",
                                                tint = primaryText.copy(alpha = if (index > 0) 0.9f else 0.25f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            enabled = index < orderedItems.lastIndex,
                                            onClick = {
                                                val mutable = orderedItems.toMutableList()
                                                val cur = mutable[index]
                                                mutable[index] = mutable[index + 1]
                                                mutable[index + 1] = cur
                                                onSaveOrder(mutable.joinToString(",") { it.name })
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = "Move down",
                                                tint = primaryText.copy(alpha = if (index < orderedItems.lastIndex) 0.9f else 0.25f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                } else {
                                    val toggleValue = when (item) {
                                        BrowserMenuItemId.BLOCK_ADS -> adBlockerEnabled
                                        BrowserMenuItemId.DARK_MODE -> isDarkMode
                                        BrowserMenuItemId.DESKTOP_SITE -> isDesktopMode
                                        else -> null
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onItemClick(item)
                                                if (!item.isToggle) onDismiss()
                                            }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = item.title,
                                            tint = if (item == BrowserMenuItemId.EXIT_BROWSER) Color(0xFFFF6B6B) else secondaryText,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 14.sp
                                            ),
                                            color = if (item == BrowserMenuItemId.EXIT_BROWSER) Color(0xFFFF6B6B) else primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (toggleValue != null) {
                                            Checkbox(
                                                checked = toggleValue,
                                                onCheckedChange = { onItemClick(item) },
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = accent,
                                                    uncheckedColor = secondaryText
                                                ),
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (listToRender.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("No items visible. Tap Edit above.", color = secondaryText, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
