package com.example.ui.features

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.DownloadEntity
import com.example.data.db.DownloadStatus
import com.example.data.prefs.UserPreferences
import com.example.downloads.formatBytes
import com.example.engine.DetectedMediaResource
import com.example.engine.formatDurationShort
import com.example.ui.glass.GlassSquircleIconTile
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.BadgeCyanBg
import com.example.ui.theme.BadgeCyanFg
import com.example.ui.theme.BadgeSkyBg
import com.example.ui.theme.BadgeSkyFg
import com.example.ui.theme.BadgeTerracottaBg
import com.example.ui.theme.BadgeTerracottaFg
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusDangerRed
import com.example.ui.theme.StatusSecureGreen
import com.example.ui.theme.StatusWarningAmber
import kotlin.math.roundToInt

private enum class DownloadStatusTab(val label: String) {
    ALL("ALL"),
    DOWNLOADING("DOWNLOADING"),
    FINISHED("FINISHED"),
    ERROR("ERROR")
}

private enum class DownloadTypeFilter(val label: String) {
    EVERYTHING("Everything"),
    COMPRESSED("Compressed"),
    DOCUMENTS("Documents"),
    MUSIC("Music"),
    VIDEOS("Videos"),
    SUBTITLES("Subtitles"),
    PHOTOS("Photos"),
    PROGRAMS("Programs"),
    OTHERS("Others")
}

private enum class DownloadSortMode(val label: String) {
    NEWEST("Newest"),
    NAME("Name"),
    SIZE("Size")
}

private val LightTextPrimary = Color(0xFF0F172A)
private val LightTextSecondary = Color(0xFF475569)
private val LightGlassFill = Color.White.copy(alpha = 0.78f)
private val LightGlassBorder = Color.White.copy(alpha = 0.92f)

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    preferences: UserPreferences = UserPreferences(),
    onBack: () -> Unit,
    onEnqueueManualUrl: (url: String, fileName: String) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDeleteWithOption: (id: String, deleteFile: Boolean) -> Unit = { id, _ -> onDelete(id) },
    onOpenFile: (DownloadEntity) -> Unit,
    onShareFile: (DownloadEntity) -> Unit,
    onUpdateMaxConcurrent: (Int) -> Unit = {},
    onUpdatePartsPerFile: (Int) -> Unit = {},
    onToggleSpeedLimit: (Boolean) -> Unit = {},
    onUpdateSpeedLimitKb: (Int) -> Unit = {},
    onToggleApplySpeedLimitToAll: (Boolean) -> Unit = {},
    onOpenAdBlocker: () -> Unit = {},
    onOpenVideoGrabber: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val accent = LocalGlassStyle.current.accentColor
    var selectedTab by remember { mutableStateOf(DownloadStatusTab.ALL) }
    var selectedType by remember { mutableStateOf(DownloadTypeFilter.EVERYTHING) }
    var showClearFinishedDialog by remember { mutableStateOf(false) }
    var deleteFinishedFilesToo by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(DownloadSortMode.NEWEST) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showLeftMenuDrawer by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val typeFiltered = remember(downloads, selectedType) {
        if (selectedType == DownloadTypeFilter.EVERYTHING) downloads
        else downloads.filter { matchesTypeFilter(it, selectedType) }
    }

    val downloadingCount = remember(typeFiltered) {
        typeFiltered.count {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.PAUSED
        }
    }
    val finishedCount = remember(typeFiltered) {
        typeFiltered.count { it.status == DownloadStatus.COMPLETED }
    }
    val errorCount = remember(typeFiltered) {
        typeFiltered.count { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED }
    }

    val visibleDownloads = remember(typeFiltered, selectedTab, searchQuery, sortMode) {
        val base = typeFiltered
            .filter { item ->
                when (selectedTab) {
                    DownloadStatusTab.ALL -> true
                    DownloadStatusTab.DOWNLOADING ->
                        item.status == DownloadStatus.DOWNLOADING ||
                            item.status == DownloadStatus.QUEUED ||
                            item.status == DownloadStatus.PAUSED
                    DownloadStatusTab.FINISHED -> item.status == DownloadStatus.COMPLETED
                    DownloadStatusTab.ERROR ->
                        item.status == DownloadStatus.FAILED || item.status == DownloadStatus.CANCELED
                }
            }
            .filter { item ->
                searchQuery.isBlank() ||
                    item.fileName.contains(searchQuery, ignoreCase = true) ||
                    item.sourceUrl.contains(searchQuery, ignoreCase = true)
            }
        when (sortMode) {
            DownloadSortMode.NEWEST -> base
            DownloadSortMode.NAME -> base.sortedBy { it.fileName.lowercase() }
            DownloadSortMode.SIZE -> base.sortedByDescending { maxOf(it.totalBytes, it.downloadedBytes) }
        }
    }

    val lightFrostedBg = remember(accent) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFEAF0FA),
                Color(0xFFF4F7FC),
                Color(0xFFEBF0F8)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(lightFrostedBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Frosted-glass 1DM+-style top bar (always light theme)
            Surface(
                color = Color.White.copy(alpha = 0.76f),
                shadowElevation = 2.dp
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showLeftMenuDrawer = true },
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("downloads_left_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Types and download settings",
                                tint = LightTextPrimary
                            )
                        }
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("downloads_back_button")
                        ) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.BACK,
                                tint = LightTextPrimary,
                                contentDescription = stringResource(R.string.cd_navigate_back),
                                size = 21.dp
                            )
                        }
                        Text(
                            text = if (selectedType == DownloadTypeFilter.EVERYTHING) "Downloads" else selectedType.label,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LightTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 2.dp)
                        )
                        IconButton(
                            onClick = {
                                searchActive = !searchActive
                                if (!searchActive) searchQuery = ""
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Search downloads",
                                tint = LightTextPrimary
                            )
                        }
                        Box {
                            TextButton(
                                onClick = { showSortMenu = true },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = sortMode.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = accent
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                containerColor = Color.White
                            ) {
                                DownloadSortMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Sort by ${mode.label}",
                                                color = if (mode == sortMode) accent else LightTextPrimary,
                                                fontWeight = if (mode == sortMode) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            sortMode = mode
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More download options",
                                    tint = LightTextPrimary
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                containerColor = Color.White.copy(alpha = 0.96f)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Pause all active", color = LightTextPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        downloads.filter { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
                                            .forEach { onPause(it.id) }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Resume all paused", color = LightTextPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        downloads.filter { it.status == DownloadStatus.PAUSED }
                                            .forEach { onResume(it.id) }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Retry failed downloads", color = LightTextPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        downloads.filter { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED }
                                            .forEach { onResume(it.id) }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear finished records", color = StatusDangerRed) },
                                    onClick = {
                                        showOverflowMenu = false
                                        deleteFinishedFilesToo = false
                                        showClearFinishedDialog = true
                                    }
                                )
                                HorizontalDivider(color = Color(0xFF0F172A).copy(alpha = 0.10f))
                                DropdownMenuItem(
                                    text = { Text("Download location", color = LightTextPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showLocationDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Manage adblock hosts & filters", color = LightTextPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenAdBlocker()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Grabber (Video sniffer)", color = LightTextPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenVideoGrabber()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Data usage / Speed limit", color = LightTextPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showLeftMenuDrawer = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Disable battery optimization", color = LightTextPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        runCatching {
                                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                            } else {
                                                Intent(Settings.ACTION_SETTINGS)
                                            }
                                            context.startActivity(intent)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Give folder permission", color = LightTextPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        runCatching {
                                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", context.packageName, null)
                                            }
                                            context.startActivity(intent)
                                        }
                                    }
                                )
                                HorizontalDivider(color = Color(0xFF0F172A).copy(alpha = 0.10f))
                                DropdownMenuItem(
                                    text = { Text("Add URL manually", color = accent, fontWeight = FontWeight.SemiBold) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showAddDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("About Downloads", color = LightTextSecondary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showAboutDialog = true
                                    }
                                )
                            }
                        }
                    }

                    if (searchActive) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search file name or URL...", color = LightTextSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    ScrollableTabRow(
                        selectedTabIndex = selectedTab.ordinal,
                        containerColor = Color.Transparent,
                        contentColor = accent,
                        edgePadding = 8.dp
                    ) {
                        val counts = listOf(typeFiltered.size, downloadingCount, finishedCount, errorCount)
                        DownloadStatusTab.entries.forEachIndexed { idx, tab ->
                            Tab(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                selectedContentColor = accent,
                                unselectedContentColor = LightTextSecondary,
                                text = {
                                    Text(
                                        text = "${tab.label} (${counts[idx]})",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (visibleDownloads.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(LightGlassFill)
                            .border(1.dp, LightGlassBorder, RoundedCornerShape(24.dp))
                            .padding(horizontal = 32.dp, vertical = 28.dp)
                    ) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.DOWNLOADS,
                            tint = accent,
                            contentDescription = null,
                            size = 44.dp
                        )
                        Text(
                            text = "No downloads in ${selectedTab.label.lowercase()}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LightTextPrimary
                        )
                        Text(
                            text = "Tap + to add a direct link or download from any webpage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LightTextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleDownloads, key = { it.id }) { item ->
                        DownloadCompactRow(
                            item = item,
                            onPause = { onPause(item.id) },
                            onResume = { onResume(item.id) },
                            onCancel = { onCancel(item.id) },
                            onDelete = { onDelete(item.id) },
                            onOpen = { onOpenFile(item) },
                            onShare = { onShareFile(item) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(84.dp)) }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = accent,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            SolarLineDuotoneIcon(
                kind = SolarIconKind.NEW_TAB,
                tint = Color.White,
                contentDescription = "New download",
                size = 24.dp
            )
        }

        if (showLeftMenuDrawer) {
            DownloadLeftMenuDrawer(
                downloads = downloads,
                selectedType = selectedType,
                preferences = preferences,
                onSelectType = {
                    selectedType = it
                    showLeftMenuDrawer = false
                },
                onUpdateMaxConcurrent = onUpdateMaxConcurrent,
                onUpdatePartsPerFile = onUpdatePartsPerFile,
                onToggleSpeedLimit = onToggleSpeedLimit,
                onUpdateSpeedLimitKb = onUpdateSpeedLimitKb,
                onToggleApplySpeedLimitToAll = onToggleApplySpeedLimitToAll,
                onDismiss = { showLeftMenuDrawer = false }
            )
        }
    }

    if (showAddDialog) {
        var url by remember { mutableStateOf("https://") }
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = Color.White,
            title = { Text("New Direct Download", color = LightTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Direct File URL (HTTPS)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("File Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanName = name.ifBlank {
                        url.substringAfterLast('/').substringBefore('?').ifBlank { "download.bin" }
                    }
                    onEnqueueManualUrl(url, cleanName)
                    showAddDialog = false
                }) { Text("Download", color = accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel", color = LightTextSecondary) }
            }
        )
    }

    if (showClearFinishedDialog) {
        val finishedList = downloads.filter { it.status == DownloadStatus.COMPLETED }
        AlertDialog(
            onDismissRequest = { showClearFinishedDialog = false },
            containerColor = Color.White,
            title = {
                Text(
                    text = "Confirm!",
                    color = LightTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Delete finished downloads (${finishedList.size}) from BeeSurf list?",
                        color = Color(0xFF475569),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deleteFinishedFilesToo = !deleteFinishedFilesToo }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = deleteFinishedFilesToo,
                            onCheckedChange = { deleteFinishedFilesToo = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Delete file(s) from storage as well",
                            color = LightTextPrimary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearFinishedDialog = false }) {
                    Text("NO", color = accent, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearFinishedDialog = false
                        finishedList.forEach { item ->
                            onDeleteWithOption(item.id, deleteFinishedFilesToo)
                        }
                    }
                ) {
                    Text("DELETE", color = StatusDangerRed, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showLocationDialog) {
        AlertDialog(
            onDismissRequest = { showLocationDialog = false },
            containerColor = Color.White,
            title = { Text("Download Location", color = LightTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Files are saved to your device's public Downloads folder:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LightTextSecondary
                    )
                    Text(
                        text = "/storage/emulated/0/Download/BeeSurf",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                        color = LightTextPrimary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLocationDialog = false }) {
                    Text("OK", color = accent, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = Color.White,
            title = { Text("BeeSurf Download Manager", color = LightTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Multi-part downloads, pause/resume support, speed limiting, type filters, and direct integration with Video Grabber and AdBlocker.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LightTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("Close", color = accent, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun DownloadLeftMenuDrawer(
    downloads: List<DownloadEntity>,
    selectedType: DownloadTypeFilter,
    preferences: UserPreferences,
    onSelectType: (DownloadTypeFilter) -> Unit,
    onUpdateMaxConcurrent: (Int) -> Unit,
    onUpdatePartsPerFile: (Int) -> Unit,
    onToggleSpeedLimit: (Boolean) -> Unit,
    onUpdateSpeedLimitKb: (Int) -> Unit,
    onToggleApplySpeedLimitToAll: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalGlassStyle.current.accentColor
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A).copy(alpha = 0.28f))
            .clickable(onClick = onDismiss)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(min = 290.dp, max = 330.dp)
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
                )
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
            color = Color(0xFFF8FAFE).copy(alpha = 0.94f),
            shadowElevation = 14.dp
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Settings",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = LightTextPrimary
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close menu", tint = LightTextPrimary)
                        }
                    }
                    Text(
                        text = "TYPES",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                    )
                }

                items(DownloadTypeFilter.entries) { type ->
                    val count = if (type == DownloadTypeFilter.EVERYTHING) {
                        downloads.size
                    } else {
                        downloads.count { matchesTypeFilter(it, type) }
                    }
                    val active = type == selectedType
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (active) accent.copy(alpha = 0.14f)
                                else Color.Transparent
                            )
                            .clickable { onSelectType(type) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = type.label,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (active) accent else LightTextPrimary
                        )
                        Text(
                            text = "($count)",
                            style = MaterialTheme.typography.labelMedium,
                            color = LightTextSecondary
                        )
                    }
                }

                item {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        color = Color(0xFF0F172A).copy(alpha = 0.08f)
                    )
                    Text(
                        text = "DOWNLOAD",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Number of downloads: ${preferences.maxConcurrentDownloads}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LightTextPrimary
                        )
                        Slider(
                            value = preferences.maxConcurrentDownloads.toFloat(),
                            onValueChange = { onUpdateMaxConcurrent(it.roundToInt().coerceIn(1, 6)) },
                            valueRange = 1f..6f,
                            steps = 4
                        )

                        Text(
                            text = "Number of parts: ${preferences.downloadPartsPerFile}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LightTextPrimary
                        )
                        Slider(
                            value = preferences.downloadPartsPerFile.toFloat(),
                            onValueChange = { onUpdatePartsPerFile(it.roundToInt().coerceIn(1, 16)) },
                            valueRange = 1f..16f
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Enable speed limit", style = MaterialTheme.typography.bodyMedium, color = LightTextPrimary)
                            Switch(
                                checked = preferences.speedLimitEnabled,
                                onCheckedChange = onToggleSpeedLimit
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Apply speed limit to all", style = MaterialTheme.typography.bodyMedium, color = LightTextPrimary)
                            Switch(
                                checked = preferences.applySpeedLimitToAll,
                                enabled = preferences.speedLimitEnabled,
                                onCheckedChange = onToggleApplySpeedLimitToAll
                            )
                        }

                        Text(
                            text = "Download speed limit: ${preferences.speedLimitKbPerSec} KB/s",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (preferences.speedLimitEnabled) LightTextPrimary else LightTextSecondary
                        )
                        Slider(
                            value = preferences.speedLimitKbPerSec.toFloat(),
                            enabled = preferences.speedLimitEnabled,
                            onValueChange = { onUpdateSpeedLimitKb(it.roundToInt().coerceIn(64, 10240)) },
                            valueRange = 64f..4096f
                        )
                    }
                }
            }
        }
    }
}

private fun matchesTypeFilter(item: DownloadEntity, filter: DownloadTypeFilter): Boolean {
    val name = item.fileName.lowercase()
    val mime = item.mimeType.lowercase()
    return when (filter) {
        DownloadTypeFilter.EVERYTHING -> true
        DownloadTypeFilter.COMPRESSED -> name.endsWith(".zip") || name.endsWith(".rar") || name.endsWith(".7z") || name.endsWith(".tar")
        DownloadTypeFilter.DOCUMENTS -> name.endsWith(".pdf") || name.endsWith(".doc") || name.endsWith(".docx") || name.endsWith(".txt")
        DownloadTypeFilter.MUSIC -> mime.startsWith("audio/") || name.endsWith(".mp3") || name.endsWith(".m4a")
        DownloadTypeFilter.VIDEOS -> mime.startsWith("video/") || name.endsWith(".mp4") || name.endsWith(".mkv") || name.endsWith(".ts")
        DownloadTypeFilter.SUBTITLES -> name.endsWith(".srt") || name.endsWith(".vtt") || name.endsWith(".ass")
        DownloadTypeFilter.PHOTOS -> mime.startsWith("image/") || name.endsWith(".jpg") || name.endsWith(".png") || name.endsWith(".webp")
        DownloadTypeFilter.PROGRAMS -> name.endsWith(".apk") || name.endsWith(".xapk")
        DownloadTypeFilter.OTHERS -> !matchesTypeFilter(item, DownloadTypeFilter.COMPRESSED) &&
            !matchesTypeFilter(item, DownloadTypeFilter.DOCUMENTS) &&
            !matchesTypeFilter(item, DownloadTypeFilter.MUSIC) &&
            !matchesTypeFilter(item, DownloadTypeFilter.VIDEOS) &&
            !matchesTypeFilter(item, DownloadTypeFilter.SUBTITLES) &&
            !matchesTypeFilter(item, DownloadTypeFilter.PHOTOS) &&
            !matchesTypeFilter(item, DownloadTypeFilter.PROGRAMS)
    }
}

@Composable
private fun DownloadCompactRow(
    item: DownloadEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit
) {
    val rowContext = LocalContext.current
    var rowMenuOpen by remember { mutableStateOf(false) }
    var showPropertiesDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember(item.fileName) { mutableStateOf(item.fileName) }
    val solarIcon = if (item.mimeType.startsWith("video/")) SolarIconKind.VIDEO else SolarIconKind.DOWNLOADS
    val progress = if (item.totalBytes > 0) {
        (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else if (item.status == DownloadStatus.COMPLETED) 1f else 0f
    val pctText = "${(progress * 100).roundToInt()}%"
    val accent = LocalGlassStyle.current.accentColor

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LightGlassFill)
            .border(1.dp, LightGlassBorder, RoundedCornerShape(18.dp))
            .clickable {
                if (item.status == DownloadStatus.COMPLETED) onOpen()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassSquircleIconTile(
                icon = solarIcon,
                tintColor = BadgeTerracottaBg,
                lightModeIconColor = BadgeTerracottaFg,
                contentDescription = null,
                size = 38.dp,
                iconSize = 18.dp,
                cornerRadius = 11.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildAnnotatedString {
                        append(item.fileName)
                        append(" (Resume: ")
                        withStyle(
                            SpanStyle(
                                color = if (item.supportsResume) StatusSecureGreen else StatusWarningAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                        ) {
                            append(if (item.supportsResume) "Yes" else "No")
                        }
                        append(")")
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LightTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val speedText = if (item.speedBytesPerSec > 0) " • ${formatBytes(item.speedBytesPerSec)}/s" else ""
                val sizeText = if (item.totalBytes > 0) {
                    formatBytes(item.totalBytes)
                } else {
                    formatBytes(item.downloadedBytes)
                }
                Text(
                    text = "$pctText | $sizeText$speedText • ${item.status.lowercase().replaceFirstChar { it.uppercase() }}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = when (item.status) {
                        DownloadStatus.COMPLETED -> StatusSecureGreen
                        DownloadStatus.FAILED, DownloadStatus.CANCELED -> StatusDangerRed
                        else -> LightTextSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(onClick = { rowMenuOpen = true }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "File actions",
                        tint = LightTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = rowMenuOpen,
                    onDismissRequest = { rowMenuOpen = false },
                    containerColor = Color.White
                ) {
                    if (item.status == DownloadStatus.COMPLETED) {
                        DropdownMenuItem(
                            text = { Text("Open", color = LightTextPrimary) },
                            onClick = { rowMenuOpen = false; onOpen() }
                        )
                        DropdownMenuItem(
                            text = { Text("Share", color = LightTextPrimary) },
                            onClick = { rowMenuOpen = false; onShare() }
                        )
                        DropdownMenuItem(
                            text = { Text("Open folder", color = LightTextPrimary) },
                            onClick = {
                                rowMenuOpen = false
                                runCatching {
                                    val folderIntent = android.content.Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)
                                    rowContext.startActivity(folderIntent)
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Redownload", color = LightTextPrimary) },
                            onClick = { rowMenuOpen = false; onResume() }
                        )
                    } else if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED) {
                        DropdownMenuItem(
                            text = { Text("Pause", color = LightTextPrimary) },
                            onClick = { rowMenuOpen = false; onPause() }
                        )
                        DropdownMenuItem(
                            text = { Text("Cancel", color = StatusWarningAmber) },
                            onClick = { rowMenuOpen = false; onCancel() }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Resume / Retry", color = accent) },
                            onClick = { rowMenuOpen = false; onResume() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Copy download link", color = LightTextPrimary) },
                        onClick = {
                            rowMenuOpen = false
                            val cm = rowContext.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Download URL", item.sourceUrl))
                            android.widget.Toast.makeText(rowContext, "Link copied", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Rename file", color = LightTextPrimary) },
                        onClick = {
                            rowMenuOpen = false
                            renameDraft = item.fileName
                            showRenameDialog = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Properties", color = LightTextPrimary, fontWeight = FontWeight.Medium) },
                        onClick = {
                            rowMenuOpen = false
                            showPropertiesDialog = true
                        }
                    )
                    HorizontalDivider(color = Color(0xFF0F172A).copy(alpha = 0.08f))
                    DropdownMenuItem(
                        text = { Text("Remove", color = StatusDangerRed) },
                        onClick = { rowMenuOpen = false; onDelete() }
                    )
                }
            }
        }

        if (showPropertiesDialog) {
            val dateFmt = remember { java.text.SimpleDateFormat("MMM dd, yyyy hh:mm a", java.util.Locale.US) }
            val addedText = remember(item.createdAt) { dateFmt.format(java.util.Date(item.createdAt)) }
            val sizeText = if (item.totalBytes > 0) "${formatBytes(item.totalBytes)} (${item.totalBytes} bytes)" else "Unknown"
            val finText = "${formatBytes(item.downloadedBytes)} (${item.downloadedBytes} bytes)"
            val speedText = if (item.speedBytesPerSec > 0) "${formatBytes(item.speedBytesPerSec)}/s" else "—"
            val displayPath = item.localPath.ifBlank { "/storage/emulated/0/Download/BeeSurf" }
            AlertDialog(
                onDismissRequest = { showPropertiesDialog = false },
                containerColor = Color.White,
                title = { Text("Properties!", color = LightTextPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        @Composable
                        fun PropRow(label: String, value: String, copyable: Boolean = false) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (copyable && value.isNotBlank()) {
                                            Modifier.clickable {
                                                val cm = rowContext.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                                cm?.setPrimaryClip(android.content.ClipData.newPlainText(label, value))
                                                android.widget.Toast.makeText(rowContext, "Copied $label", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        } else Modifier
                                    )
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = label,
                                    color = LightTextSecondary,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.width(100.dp)
                                )
                                Text(
                                    text = if (copyable) "$value  ⧉" else value,
                                    color = if (copyable) accent else LightTextPrimary,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        PropRow("Name", item.fileName, copyable = true)
                        PropRow("Download link", item.sourceUrl, copyable = true)
                        PropRow(
                            "Download page link",
                            item.pageUrl.ifBlank { "—" },
                            copyable = item.pageUrl.isNotBlank()
                        )
                        PropRow("Path", displayPath, copyable = true)
                        PropRow("Resume", if (item.supportsResume) "Yes" else "No")
                        PropRow("Size", sizeText)
                        PropRow("Finished", finText)
                        PropRow("Speed", speedText)
                        PropRow("Date added", addedText)
                        PropRow("Status", item.status)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (item.status == DownloadStatus.COMPLETED) {
                            TextButton(onClick = { showPropertiesDialog = false; onShare() }) {
                                Text("SHARE", color = accent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        TextButton(onClick = { showPropertiesDialog = false }) {
                            Text("CLOSE", color = LightTextSecondary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                confirmButton = {
                    if (item.status == DownloadStatus.COMPLETED) {
                        TextButton(onClick = { showPropertiesDialog = false; onOpen() }) {
                            Text("OPEN", color = accent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            )
        }

        if (showRenameDialog) {
            AlertDialog(
                onDismissRequest = { showRenameDialog = false },
                containerColor = Color.White,
                title = { Text("Rename file", color = LightTextPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                dismissButton = {
                    TextButton(onClick = { showRenameDialog = false }) {
                        Text("Cancel", color = LightTextSecondary)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val trimmed = renameDraft.trim()
                        if (trimmed.isNotEmpty() && item.localPath.isNotBlank()) {
                            val oldFile = java.io.File(item.localPath)
                            if (oldFile.exists()) {
                                val target = java.io.File(oldFile.parentFile, trimmed)
                                val ok = runCatching { oldFile.renameTo(target) }.getOrDefault(false)
                                android.widget.Toast.makeText(
                                    rowContext,
                                    if (ok) "Renamed to $trimmed" else "Rename failed",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                android.widget.Toast.makeText(rowContext, "File not found on disk", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                        showRenameDialog = false
                    }) {
                        Text("Rename", color = accent, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = accent,
                trackColor = accent.copy(alpha = 0.16f)
            )
        }

        if (!item.errorMessage.isNullOrBlank()) {
            Text(
                text = item.errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = if (item.status == DownloadStatus.COMPLETED) StatusSecureGreen else StatusWarningAmber,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (item.status) {
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                    OutlinedButton(onClick = onPause, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        SolarLineDuotoneIcon(kind = SolarIconKind.PAUSE, tint = accent, contentDescription = null, size = 15.dp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pause", color = accent)
                    }
                    OutlinedButton(onClick = onCancel, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        Text("Cancel", color = LightTextSecondary)
                    }
                }
                DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
                    Button(
                        onClick = onResume,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Resume")
                    }
                }
                DownloadStatus.COMPLETED -> {
                    Button(
                        onClick = onOpen,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Open")
                    }
                    OutlinedButton(onClick = onShare, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share", color = accent)
                    }
                }
            }
        }
    }
}

@Composable
fun VideoGrabberScreen(
    isVideoHubMode: Boolean,
    detectedMedia: List<DetectedMediaResource>,
    completedMediaDownloads: List<DownloadEntity>,
    onBack: () -> Unit,
    onRescanActiveTab: () -> Unit,
    onQueueDownload: (DetectedMediaResource) -> Unit,
    onPlayExternal: (url: String, mime: String) -> Unit,
    onOpenLocalFile: (DownloadEntity) -> Unit,
    onOpenCastPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val glassStyle = LocalGlassStyle.current

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "vg_header") {
                Row(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("video_grabber_back")) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.BACK,
                            tint = MaterialTheme.colorScheme.onBackground,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            size = 24.dp
                        )
                    }
                    GlassSquircleIconTile(
                        icon = if (isVideoHubMode) SolarIconKind.VIDEO else SolarIconKind.VIDEO_GRABBER,
                        tintColor = if (isVideoHubMode) BadgeSkyBg else BadgeCyanBg,
                        lightModeIconColor = if (isVideoHubMode) BadgeSkyFg else BadgeCyanFg,
                        contentDescription = null,
                        size = 40.dp,
                        iconSize = 20.dp,
                        cornerRadius = 13.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isVideoHubMode) "Video & Casting Hub" else "Video Grabber",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Respects DRM & site copyright protections",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onOpenCastPicker, modifier = Modifier.testTag("video_cast_button")) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.CAST,
                            tint = MaterialTheme.colorScheme.onBackground,
                            contentDescription = "Cast to compatible device",
                            size = 22.dp
                        )
                    }
                    IconButton(onClick = onRescanActiveTab, modifier = Modifier.testTag("video_rescan_button")) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.REFRESH,
                            tint = MaterialTheme.colorScheme.onBackground,
                            contentDescription = "Rescan active webpage",
                            size = 22.dp
                        )
                    }
                }
            }

            if (detectedMedia.isEmpty()) {
                item(key = "vg_empty") {
                    LiquidGlassSurface(
                        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        tone = GlassTone.OBSIDIAN_PANEL
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No media streams detected on current tab", style = MaterialTheme.typography.titleMedium)
                            Button(
                                onClick = onRescanActiveTab,
                                colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                            ) {
                                Text("Scan Current Page")
                            }
                        }
                    }
                }
            } else {
                items(detectedMedia, key = { it.id }) { res ->
                    LiquidGlassSurface(
                        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        tone = GlassTone.OBSIDIAN_PANEL
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(res.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val metaBits = buildList {
                                if (!res.resolutionLabel.isNullOrBlank()) add("Resolution: ${res.resolutionLabel}")
                                if (res.durationSeconds > 0.0) add("Duration: ${formatDurationShort(res.durationSeconds)}")
                            }.joinToString("  •  ")
                            if (metaBits.isNotBlank()) {
                                Text(
                                    text = metaBits,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onQueueDownload(res) },
                                    enabled = !res.isDrmProtected,
                                    colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                                ) {
                                    Text("Download")
                                }
                                OutlinedButton(
                                    onClick = { onPlayExternal(res.url, res.mimeType) },
                                    enabled = !res.isDrmProtected
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Play")
                                }
                            }
                        }
                    }
                }
            }

            items(completedMediaDownloads, key = { "saved_${it.id}" }) { file ->
                LiquidGlassSurface(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    tone = GlassTone.OBSIDIAN_PANEL
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatBytes(file.downloadedBytes), style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { onOpenLocalFile(file) }) { Text("Play") }
                    }
                }
            }
        }
    }
}
