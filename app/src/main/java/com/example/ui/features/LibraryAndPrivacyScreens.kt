package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.home.HomeWallpaperBackdrop
import com.example.ui.theme.LocalHazeState
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.BookmarkEntity
import com.example.data.db.FilterRuleEntity
import com.example.data.db.HistoryEntity
import com.example.data.prefs.UserPreferences
import com.example.engine.DAppBridgeRequest
import com.example.ui.glass.GlassSquircleIconTile
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.BadgeAmberBg
import com.example.ui.theme.BadgeAmberFg
import com.example.ui.theme.BadgeCoralBg
import com.example.ui.theme.BadgeCoralFg
import com.example.ui.theme.BadgeCyanBg
import com.example.ui.theme.BadgeCyanFg
import com.example.ui.theme.BadgeLavenderBg
import com.example.ui.theme.BadgeLavenderFg
import com.example.ui.theme.BadgeOrangeBg
import com.example.ui.theme.BadgeOrangeFg
import com.example.ui.theme.BadgeRoseBg
import com.example.ui.theme.BadgeRoseFg
import com.example.ui.theme.BadgeSkyBg
import com.example.ui.theme.BadgeSkyFg
import com.example.ui.theme.BadgeTerracottaBg
import com.example.ui.theme.BadgeTerracottaFg
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusDangerRed
import com.example.ui.theme.StatusSecureGreen
import com.example.viewmodel.AppScreen
import java.text.DateFormat
import java.util.Date

@Composable
fun BookmarksScreen(
    bookmarks: List<BookmarkEntity>,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onAddBookmark: (String, String, String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    preferences: UserPreferences = UserPreferences(),
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    val filtered = remember(bookmarks, query) {
        if (query.isBlank()) bookmarks
        else bookmarks.filter { it.title.contains(query, true) || it.url.contains(query, true) }
    }
    val localHazeState = remember { HazeState() }
    val glassStyle = LocalGlassStyle.current
    val headerTint = if (glassStyle.isDark) Color.White else Color(0xFF0F172A)

    CompositionLocalProvider(LocalHazeState provides localHazeState) {
    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        HomeWallpaperBackdrop(
            preferences = preferences,
            blurBoost = 12.dp,
            modifier = Modifier.fillMaxSize().then(if (com.example.ui.theme.LocalGlassStyle.current.isGlassyUi) Modifier.hazeSource(localHazeState) else Modifier)
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "bm_header") {
                LiquidGlassSurface(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    tone = GlassTone.FROSTED_DARK
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.BACK,
                                tint = headerTint,
                                contentDescription = stringResource(R.string.cd_navigate_back),
                                size = 22.dp
                            )
                        }
                        GlassSquircleIconTile(
                            icon = SolarIconKind.BOOKMARKS,
                            tintColor = Color(0xFFFB7185),
                            lightModeIconColor = Color(0xFFBE123C),
                            contentDescription = null,
                            size = 38.dp,
                            iconSize = 18.dp,
                            cornerRadius = 12.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            "Bookmarks",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = headerTint,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showAddDialog = true }, modifier = Modifier.testTag("bookmarks_add_button")) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.NEW_TAB,
                                tint = headerTint,
                                contentDescription = "Add bookmark",
                                size = 22.dp
                            )
                        }
                    }
                }
            }

            item(key = "bm_search") {
                LiquidGlassSurface(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp),
                    tone = GlassTone.FROSTED_DARK
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = headerTint.copy(alpha = 0.7f),
                            modifier = Modifier.size(20.dp)
                        )
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    "Filter bookmarks",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = headerTint.copy(alpha = 0.6f)
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = headerTint),
                                cursorBrush = SolidColor(glassStyle.accentColor),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "bm_empty") {
                    LiquidGlassSurface(
                        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        tone = GlassTone.OBSIDIAN_PANEL
                    ) {
                        Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("No bookmarks saved", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tap the bookmark icon in the browser address bar or tap + above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { bm ->
                    LiquidGlassSurface(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .clickable { onOpenUrl(bm.url) },
                        shape = RoundedCornerShape(18.dp),
                        tone = GlassTone.OBSIDIAN_PANEL
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bm.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${bm.folder} • ${bm.url}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete bookmark", modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        var folder by remember { mutableStateOf("General") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Bookmark") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") }, singleLine = true)
                    OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (url.isNotBlank()) {
                        onAddBookmark(title, url, folder)
                        showAddDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun HistoryScreen(
    history: List<HistoryEntity>,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onClearAll: () -> Unit,
    preferences: UserPreferences = UserPreferences(),
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var query by remember { mutableStateOf("") }
    val filtered = remember(history, query) {
        if (query.isBlank()) history
        else history.filter { it.title.contains(query, true) || it.url.contains(query, true) }
    }
    val formatter = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    val localHazeState = remember { HazeState() }
    val glassStyle = LocalGlassStyle.current
    val headerTint = if (glassStyle.isDark) Color.White else Color(0xFF0F172A)

    CompositionLocalProvider(LocalHazeState provides localHazeState) {
    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        HomeWallpaperBackdrop(
            preferences = preferences,
            blurBoost = 12.dp,
            modifier = Modifier.fillMaxSize().then(if (com.example.ui.theme.LocalGlassStyle.current.isGlassyUi) Modifier.hazeSource(localHazeState) else Modifier)
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "hist_header") {
                LiquidGlassSurface(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    tone = GlassTone.FROSTED_DARK
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.BACK,
                                tint = headerTint,
                                contentDescription = stringResource(R.string.cd_navigate_back),
                                size = 22.dp
                            )
                        }
                        GlassSquircleIconTile(
                            icon = SolarIconKind.HISTORY,
                            tintColor = BadgeRoseBg,
                            lightModeIconColor = BadgeRoseFg,
                            contentDescription = null,
                            size = 38.dp,
                            iconSize = 18.dp,
                            cornerRadius = 12.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            "History",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = headerTint,
                            modifier = Modifier.weight(1f)
                        )
                        if (history.isNotEmpty()) {
                            TextButton(onClick = onClearAll, modifier = Modifier.testTag("history_clear_all")) {
                                Text("Clear All", color = StatusDangerRed, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            item(key = "hist_search") {
                LiquidGlassSurface(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp),
                    tone = GlassTone.FROSTED_DARK
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = headerTint.copy(alpha = 0.7f),
                            modifier = Modifier.size(20.dp)
                        )
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    "Search browsing history",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = headerTint.copy(alpha = 0.6f)
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = headerTint),
                                cursorBrush = SolidColor(glassStyle.accentColor),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "hist_empty") {
                    LiquidGlassSurface(
                        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        tone = GlassTone.OBSIDIAN_PANEL
                    ) {
                        Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Browsing history is empty", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Visited sites in regular tabs appear here. Private tabs are never logged.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { entry ->
                    LiquidGlassSurface(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .clickable { onOpenUrl(entry.url) },
                        shape = RoundedCornerShape(18.dp),
                        tone = GlassTone.OBSIDIAN_PANEL
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${entry.url}\n${formatter.format(Date(entry.visitedAt))}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteItem(entry.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete history item", modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
fun AdBlockerScreen(
    preferences: UserPreferences,
    filterRules: List<FilterRuleEntity>,
    sessionBlockedCount: Int,
    onBack: () -> Unit,
    onToggleAdBlocker: (Boolean) -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onToggleDnt: (Boolean) -> Unit,
    onAddRule: (pattern: String, category: String) -> Unit,
    onToggleRule: (Long, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var newPattern by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf("AD") }
    val totalHits = remember(filterRules) { filterRules.sumOf { it.hitCount } }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "ab_header") {
                Row(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.BACK,
                            tint = MaterialTheme.colorScheme.onBackground,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            size = 24.dp
                        )
                    }
                    GlassSquircleIconTile(
                        icon = SolarIconKind.SHIELD,
                        tintColor = BadgeLavenderBg,
                        lightModeIconColor = BadgeLavenderFg,
                        contentDescription = null,
                        size = 40.dp,
                        iconSize = 20.dp,
                        cornerRadius = 13.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Ad-Blocker & Privacy Shield", style = MaterialTheme.typography.titleLarge)
                }
            }

            item(key = "ab_stats") {
                LiquidGlassSurface(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    tone = GlassTone.FROSTED_DARK
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Blocked Lifetime", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(totalHits.toString(), style = MaterialTheme.typography.headlineMedium, color = StatusSecureGreen)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("This Session", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(sessionBlockedCount.toString(), style = MaterialTheme.typography.headlineMedium, color = LocalGlassStyle.current.accentColor)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Enable Ad & Tracker Filtering", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = preferences.adBlockerEnabled, onCheckedChange = onToggleAdBlocker)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Force HTTPS-Only Upgrades", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = preferences.httpsOnlyEnabled, onCheckedChange = onToggleHttpsOnly)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Do Not Track (DNT: 1)", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = preferences.doNotTrackEnabled, onCheckedChange = onToggleDnt)
                        }
                    }
                }
            }

            item(key = "ab_add_rule") {
                LiquidGlassSurface(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    tone = GlassTone.OBSIDIAN_PANEL
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Add Custom Filter Rule", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = newPattern,
                            onValueChange = { newPattern = it },
                            label = { Text("Domain or URL pattern (e.g. ads.example.com)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("AD", "TRACKER", "CRYPTO", "ALLOWLIST").forEach { cat ->
                                FilterChip(selected = newCategory == cat, onClick = { newCategory = cat }, label = { Text(cat) })
                            }
                        }
                        Button(
                            onClick = {
                                if (newPattern.isNotBlank()) {
                                    onAddRule(newPattern, newCategory)
                                    newPattern = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LocalGlassStyle.current.accentColor)
                        ) { Text("Add Rule") }
                    }
                }
            }

            items(filterRules, key = { it.id }) { rule ->
                LiquidGlassSurface(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    tone = GlassTone.OBSIDIAN_PANEL
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.pattern, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono))
                            Text("${rule.category} • ${rule.hitCount} blocked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = rule.isEnabled, onCheckedChange = { onToggleRule(rule.id, it) })
                        IconButton(onClick = { onDeleteRule(rule.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete rule", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileAndBackupSheet(
    preferences: UserPreferences,
    onDismiss: () -> Unit,
    onSaveProfileName: (String) -> Unit,
    onPickAvatarPhoto: () -> Unit,
    onExportBackupJson: (includeLogins: Boolean) -> Unit,
    onImportBackupJson: () -> Unit
) {
    var draftName by remember(preferences.profileName) { mutableStateOf(preferences.profileName) }
    var includeLogins by remember { mutableStateOf(true) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Profile & Local Backup", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onPickAvatarPhoto)
                ) {
                    if (preferences.profileAvatarUri.isNotBlank()) {
                        AsyncImage(
                            model = preferences.profileAvatarUri,
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.img_default_avatar_1796185646792),
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                OutlinedButton(onClick = onPickAvatarPhoto) {
                    SolarLineDuotoneIcon(
                        kind = SolarIconKind.IMAGE,
                        tint = MaterialTheme.colorScheme.primary,
                        contentDescription = null,
                        size = 17.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Change Avatar")
                }
            }
            OutlinedTextField(
                value = draftName,
                onValueChange = { draftName = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    onSaveProfileName(draftName)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save Profile Name") }

            HorizontalDivider()
            Text(
                text = "Device-Only Storage: Export or restore bookmarks, Speed Dial, privacy toggles, and settings. Enable logins to include encrypted site cookies (wallet keys are never exported).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { includeLogins = !includeLogins }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Include Logged-in Sites (Encrypted)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = includeLogins,
                    onCheckedChange = { includeLogins = it }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { onExportBackupJson(includeLogins) }, modifier = Modifier.weight(1f)) {
                    SolarLineDuotoneIcon(
                        kind = SolarIconKind.UPLOAD,
                        tint = MaterialTheme.colorScheme.primary,
                        contentDescription = null,
                        size = 17.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export JSON")
                }
                OutlinedButton(onClick = onImportBackupJson, modifier = Modifier.weight(1f)) {
                    SolarLineDuotoneIcon(
                        kind = SolarIconKind.DOWNLOADS,
                        tint = MaterialTheme.colorScheme.primary,
                        contentDescription = null,
                        size = 17.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import JSON")
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsQuickDrawerSheet(
    onDismiss: () -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("BeeSurf Apps & Tools", style = MaterialTheme.typography.titleLarge)
            val entries = listOf(
                Triple("Web3 Wallet", AppScreen.WEB3_WALLET, Triple(SolarIconKind.WALLET, BadgeAmberBg, BadgeAmberFg)),
                Triple("Extensions Manager", AppScreen.EXTENSIONS, Triple(SolarIconKind.EXTENSIONS, BadgeOrangeBg, BadgeOrangeFg)),
                Triple("Video Grabber & Cast", AppScreen.VIDEO_GRABBER, Triple(SolarIconKind.VIDEO_GRABBER, BadgeCyanBg, BadgeCyanFg)),
                Triple("Download Manager", AppScreen.DOWNLOADS, Triple(SolarIconKind.DOWNLOADS, BadgeTerracottaBg, BadgeTerracottaFg)),
                Triple("Ad-Blocker & Privacy", AppScreen.AD_BLOCKER, Triple(SolarIconKind.SHIELD, BadgeLavenderBg, BadgeLavenderFg)),
                Triple("Bookmarks", AppScreen.BOOKMARKS, Triple(SolarIconKind.BOOKMARKS, BadgeCoralBg, BadgeCoralFg)),
                Triple("History", AppScreen.HISTORY, Triple(SolarIconKind.HISTORY, BadgeRoseBg, BadgeRoseFg)),
                Triple("Settings", AppScreen.SETTINGS, Triple(SolarIconKind.SETTINGS, BadgeSkyBg, BadgeSkyFg))
            )
            entries.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { (label, screen, badge) ->
                        LiquidGlassSurface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    onDismiss()
                                    onNavigate(screen)
                                },
                            shape = RoundedCornerShape(18.dp),
                            tone = GlassTone.OBSIDIAN_PANEL
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlassSquircleIconTile(
                                    icon = badge.first,
                                    tintColor = badge.second,
                                    lightModeIconColor = badge.third,
                                    contentDescription = label,
                                    size = 38.dp,
                                    iconSize = 19.dp,
                                    cornerRadius = 12.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteSecuritySheet(
    host: String,
    isSecureHttps: Boolean,
    blockedOnPage: Int,
    onDismiss: () -> Unit,
    onSavePermissions: (js: Boolean, cookies: Boolean, adBlock: Boolean) -> Unit
) {
    var jsAllowed by remember { mutableStateOf(true) }
    var cookiesAllowed by remember { mutableStateOf(true) }
    var adBlockOnSite by remember { mutableStateOf(true) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SolarLineDuotoneIcon(
                    kind = SolarIconKind.LOCK,
                    tint = if (isSecureHttps) StatusSecureGreen else StatusDangerRed,
                    contentDescription = null,
                    size = 24.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(host.ifBlank { "Current Site" }, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (isSecureHttps) "Connection is encrypted (HTTPS)" else "Unencrypted HTTP connection",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSecureHttps) StatusSecureGreen else StatusDangerRed
                    )
                }
            }
            Text(
                text = "Trackers & ads blocked on this page: $blockedOnPage",
                style = MaterialTheme.typography.labelLarge,
                color = LocalGlassStyle.current.accentColor
            )
            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Ad & Tracker Shield on this site")
                Switch(checked = adBlockOnSite, onCheckedChange = { adBlockOnSite = it })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Allow JavaScript")
                Switch(checked = jsAllowed, onCheckedChange = { jsAllowed = it })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Allow Site Cookies")
                Switch(checked = cookiesAllowed, onCheckedChange = { cookiesAllowed = it })
            }
            Button(
                onClick = {
                    if (host.isNotBlank()) onSavePermissions(jsAllowed, cookiesAllowed, adBlockOnSite)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save Site Permissions") }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
fun DAppConsentDialog(
    request: DAppBridgeRequest,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onReject,
        title = { Text("DApp Permission Request") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Origin: ${request.originHost}", style = MaterialTheme.typography.titleSmall)
                Text("Method: ${request.method}", style = MaterialTheme.typography.labelLarge, color = LocalGlassStyle.current.accentColor)
                if (request.payloadPreview.isNotBlank() && request.payloadPreview != "[]") {
                    Text(
                        text = request.payloadPreview,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Only approve requests from websites you trust.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(onClick = onApprove) { Text("Approve") }
        },
        dismissButton = {
            TextButton(onClick = onReject) { Text("Reject") }
        }
    )
}
