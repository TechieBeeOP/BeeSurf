package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    onOpenFile: (DownloadEntity) -> Unit,
    onShareFile: (DownloadEntity) -> Unit,
    onUpdateMaxConcurrent: (Int) -> Unit = {},
    onUpdatePartsPerFile: (Int) -> Unit = {},
    onToggleSpeedLimit: (Boolean) -> Unit = {},
    onUpdateSpeedLimitKb: (Int) -> Unit = {},
    onToggleApplySpeedLimitToAll: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val accent = LocalGlassStyle.current.accentColor
    var selectedTab by remember { mutableStateOf(DownloadStatusTab.ALL) }
    var selectedType by remember { mutableStateOf(DownloadTypeFilter.EVERYTHING) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showLeftMenuDrawer by remember { mutableStateOf(false) }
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

    val visibleDownloads = remember(typeFiltered, selectedTab, searchQuery) {
        typeFiltered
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
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Surface(color = accent.copy(alpha = 0.20f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("downloads_back_button")
                    ) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.BACK,
                            tint = MaterialTheme.colorScheme.onBackground,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            size = 22.dp
                        )
                    }
                    IconButton(
                        onClick = { showLeftMenuDrawer = true },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("downloads_left_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Download settings menu",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (selectedType == DownloadTypeFilter.EVERYTHING) "Downloads" else selectedType.label,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            searchActive = !searchActive
                            if (!searchActive) searchQuery = ""
                        }
                    ) {
                        Icon(
                            imageVector = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search downloads"
                        )
                    }
                    IconButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("downloads_add_url_button")
                    ) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.NEW_TAB,
                            tint = MaterialTheme.colorScheme.onBackground,
                            contentDescription = "Add download URL",
                            size = 22.dp
                        )
                    }
                }
            }

            if (searchActive) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search file name...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            TabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = accent.copy(alpha = 0.14f)
            ) {
                val counts = listOf(typeFiltered.size, downloadingCount, finishedCount, errorCount)
                DownloadStatusTab.entries.forEachIndexed { idx, tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = {
                            Text(
                                text = "${tab.label} (${counts[idx]})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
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
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.DOWNLOADS,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            contentDescription = null,
                            size = 42.dp
                        )
                        Text("No downloads in ${selectedTab.label.lowercase()}", style = MaterialTheme.typography.titleMedium)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 92.dp)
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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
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
            title = { Text("New Direct Download") },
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
                }) { Text("Download") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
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
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(onClick = onDismiss)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(min = 290.dp, max = 330.dp)
                .clickable(enabled = false) {},
            color = MaterialTheme.colorScheme.surface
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
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Settings", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close menu")
                        }
                    }
                    Text(
                        text = "TYPES",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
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
                            .background(
                                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                else Color.Transparent
                            )
                            .clickable { onSelectType(type) }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = type.label,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                        )
                        Text(
                            text = "($count)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    Text(
                        text = "DOWNLOAD",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Number of downloads: ${preferences.maxConcurrentDownloads}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = preferences.maxConcurrentDownloads.toFloat(),
                            onValueChange = { onUpdateMaxConcurrent(it.roundToInt().coerceIn(1, 6)) },
                            valueRange = 1f..6f,
                            steps = 4
                        )

                        Text(
                            text = "Number of parts: ${preferences.downloadPartsPerFile}",
                            style = MaterialTheme.typography.bodyMedium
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
                            Text("Enable speed limit", style = MaterialTheme.typography.bodyMedium)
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
                            Text("Apply speed limit to all", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = preferences.applySpeedLimitToAll,
                                enabled = preferences.speedLimitEnabled,
                                onCheckedChange = onToggleApplySpeedLimitToAll
                            )
                        }

                        Text(
                            text = "Download speed limit: ${preferences.speedLimitKbPerSec} KB/s",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (preferences.speedLimitEnabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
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
    val solarIcon = if (item.mimeType.startsWith("video/")) SolarIconKind.VIDEO else SolarIconKind.DOWNLOADS
    val progress = if (item.totalBytes > 0) {
        (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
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
                    text = item.fileName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val speedText = if (item.speedBytesPerSec > 0) " • ${formatBytes(item.speedBytesPerSec)}/s" else ""
                val sizeText = if (item.totalBytes > 0) {
                    "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
                } else {
                    formatBytes(item.downloadedBytes)
                }
                val resumeLabel = if (item.supportsResume) "Resume: Yes" else "Resume: No"
                Text(
                    text = "${item.status} • $sizeText$speedText • $resumeLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = when (item.status) {
                        DownloadStatus.COMPLETED -> StatusSecureGreen
                        DownloadStatus.FAILED, DownloadStatus.CANCELED -> StatusDangerRed
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete record", modifier = Modifier.size(18.dp))
            }
        }

        if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = LocalGlassStyle.current.accentColor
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
                        SolarLineDuotoneIcon(kind = SolarIconKind.PAUSE, tint = MaterialTheme.colorScheme.primary, contentDescription = null, size = 15.dp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pause")
                    }
                    OutlinedButton(onClick = onCancel, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        Text("Cancel")
                    }
                }
                DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
                    Button(onClick = onResume, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Resume")
                    }
                }
                DownloadStatus.COMPLETED -> {
                    Button(onClick = onOpen, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        Text("Open")
                    }
                    OutlinedButton(onClick = onShare, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share")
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
