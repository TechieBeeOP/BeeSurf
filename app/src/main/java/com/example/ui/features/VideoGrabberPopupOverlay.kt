package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.downloads.formatBytes
import com.example.engine.DetectedMediaResource
import com.example.engine.formatDurationShort
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusWarningAmber

private enum class GrabberFilterType(val label: String) {
    ALL("All media"),
    HLS("HLS streams (.m3u8)"),
    DIRECT_VIDEO("Direct videos (MP4/WebM)"),
    AUDIO("Audio only")
}

private enum class GrabberSortMode(val label: String) {
    SIZE_DESC("Largest size first"),
    QUALITY_DESC("Highest quality first"),
    DURATION_DESC("Longest duration"),
    NAME_ASC("Filename (A-Z)"),
    NEWEST("Newest detected")
}

/**
 * 1DM-inspired floating Crystal-Clear Liquid Glass "File(s) detected!" popup overlay.
 * Displays real probed HLS variants & direct videos with size, segment count, resolution,
 * duration, TS-to-MP4 conversion toggle, multi-select batch download, filter/sort/reset,
 * and a 3-dot menu supporting Stream/Preview directly in a new BeeSurf browser tab.
 */
@Composable
fun VideoGrabberPopupOverlay(
    visible: Boolean,
    detectedMedia: List<DetectedMediaResource>,
    convertTsToMp4: Boolean,
    onToggleConvertTsToMp4: (Boolean) -> Unit,
    onDownloadSingle: (resource: DetectedMediaResource, customFileName: String?, convertTsToMp4: Boolean, wifiOnly: Boolean, startImmediately: Boolean) -> Unit,
    onDownloadBatch: (resources: List<DetectedMediaResource>, convertTsToMp4: Boolean) -> Unit,
    onStreamInNewTab: (DetectedMediaResource) -> Unit,
    onResetAndRescan: () -> Unit,
    onClearAll: () -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassStyle = LocalGlassStyle.current
    val clipboard = LocalClipboardManager.current

    var filterType by remember { mutableStateOf(GrabberFilterType.ALL) }
    var hideSmallPreviews by remember { mutableStateOf(true) } // Confirmed default: auto-hide clips < 1 MB
    var sortMode by remember { mutableStateOf(GrabberSortMode.SIZE_DESC) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DetectedMediaResource?>(null) }
    var confirmTarget by remember { mutableStateOf<DetectedMediaResource?>(null) }

    val filteredAndSorted = remember(detectedMedia, filterType, hideSmallPreviews, sortMode) {
        detectedMedia
            .filter { item ->
                if (hideSmallPreviews && item.isSmallPreview) return@filter false
                when (filterType) {
                    GrabberFilterType.ALL -> true
                    GrabberFilterType.HLS -> item.isHlsPlaylist
                    GrabberFilterType.DIRECT_VIDEO -> !item.isHlsPlaylist && !item.mimeType.startsWith("audio/")
                    GrabberFilterType.AUDIO -> item.mimeType.startsWith("audio/")
                }
            }
            .let { list ->
                when (sortMode) {
                    GrabberSortMode.SIZE_DESC -> list.sortedWith(
                        compareByDescending<DetectedMediaResource> { !it.isSmallPreview }
                            .thenByDescending { it.sizeBytes }
                            .thenByDescending { it.videoHeight }
                    )
                    GrabberSortMode.QUALITY_DESC -> list.sortedWith(
                        compareByDescending<DetectedMediaResource> { it.videoHeight }
                            .thenByDescending { it.sizeBytes }
                    )
                    GrabberSortMode.DURATION_DESC -> list.sortedWith(
                        compareByDescending<DetectedMediaResource> { it.durationSeconds }
                            .thenByDescending { it.sizeBytes }
                    )
                    GrabberSortMode.NAME_ASC -> list.sortedBy { it.title.lowercase() }
                    GrabberSortMode.NEWEST -> list.sortedByDescending { it.detectedAt }
                }
            }
    }

    val downloadableIds = remember(filteredAndSorted) {
        filteredAndSorted.filterNot { it.isDrmProtected }.map { it.id }.toSet()
    }
    val allSelected = downloadableIds.isNotEmpty() && selectedIds.containsAll(downloadableIds)
    val hiddenSmallCount = remember(detectedMedia) { detectedMedia.count { it.isSmallPreview } }

    val isDark = glassStyle.isDark
    val primaryText = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val secondaryText = if (isDark) Color(0xFFCBD5E1) else Color(0xFF475569)
    val mutedText = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color(0xFF0F172A).copy(alpha = 0.10f)
    val accent = glassStyle.accentColor
    val warningOrange = if (isDark) Color(0xFFFF9E43) else Color(0xFFD9531E)

    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = scaleIn(
                    initialScale = 0.94f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium)
                ) + fadeIn(),
                exit = scaleOut(targetScale = 0.95f) + fadeOut()
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(0.86f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("video_grabber_popup"),
                    shape = RoundedCornerShape(26.dp),
                    tone = GlassTone.OBSIDIAN_PANEL,
                    solidSurfaceAlpha = 0.94f,
                    elevation = 24.dp,
                    borderWidth = 1.25.dp
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Top Header: "File(s) detected!" + Filter Button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "File(s) detected!",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 21.sp
                                ),
                                color = primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            Box {
                                IconButton(
                                    onClick = { showFilterMenu = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("grabber_filter_button")
                                ) {
                                    FilterFunnelIcon(
                                        tint = if (filterType != GrabberFilterType.ALL || !hideSmallPreviews) accent else primaryText.copy(alpha = 0.80f),
                                        size = 21.dp
                                    )
                                }
                                DropdownMenu(
                                    expanded = showFilterMenu,
                                    onDismissRequest = { showFilterMenu = false }
                                ) {
                                    GrabberFilterType.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = option.label,
                                                        fontWeight = if (filterType == option) FontWeight.SemiBold else FontWeight.Normal
                                                    )
                                                    if (filterType == option) {
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                                                    }
                                                }
                                            },
                                            onClick = {
                                                filterType = option
                                                showFilterMenu = false
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = {
                                            val suffix = if (hiddenSmallCount > 0) " ($hiddenSmallCount)" else ""
                                            Text(
                                                text = if (hideSmallPreviews) "Show clips < 1 MB$suffix" else "Hide clips < 1 MB$suffix",
                                                color = accent,
                                                fontWeight = FontWeight.Medium
                                            )
                                        },
                                        onClick = {
                                            hideSmallPreviews = !hideSmallPreviews
                                            showFilterMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        // Subtitle + RESET button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Select any file to download",
                                style = MaterialTheme.typography.bodyMedium,
                                color = secondaryText,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    filterType = GrabberFilterType.ALL
                                    hideSmallPreviews = true
                                    sortMode = GrabberSortMode.SIZE_DESC
                                    multiSelectMode = false
                                    selectedIds = emptySet()
                                    onResetAndRescan()
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("grabber_reset_button")
                            ) {
                                Text(
                                    text = "RESET",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    )
                                )
                            }
                        }

                        // Convert TS to MP4 checkbox
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleConvertTsToMp4(!convertTsToMp4) }
                                .padding(start = 6.dp, end = 18.dp, top = 2.dp, bottom = 2.dp)
                                .testTag("grabber_convert_ts_checkbox"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = convertTsToMp4,
                                onCheckedChange = onToggleConvertTsToMp4,
                                colors = CheckboxDefaults.colors(checkedColor = accent)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Convert ts files to mp4 (video) and aac (audio)",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = primaryText
                                )
                                Text(
                                    text = "(Note: If you enable file conversion external subtitles might get out of sync in some cases)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = mutedText
                                )
                            }
                        }

                        // Multi-select & Select All row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 14.dp, top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        multiSelectMode = !multiSelectMode
                                        if (!multiSelectMode) selectedIds = emptySet()
                                    }
                                    .testTag("grabber_multiselect_toggle"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = multiSelectMode,
                                    onCheckedChange = { enabled ->
                                        multiSelectMode = enabled
                                        if (!enabled) selectedIds = emptySet()
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = accent)
                                )
                                Text(
                                    text = "Select files to download",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = primaryText
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clickable(enabled = multiSelectMode && downloadableIds.isNotEmpty()) {
                                        selectedIds = if (allSelected) emptySet() else downloadableIds
                                    }
                                    .testTag("grabber_select_all_toggle"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = multiSelectMode && allSelected,
                                    enabled = multiSelectMode && downloadableIds.isNotEmpty(),
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) downloadableIds else emptySet()
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = accent)
                                )
                                Text(
                                    text = "Select all",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (multiSelectMode) primaryText else mutedText
                                )
                            }
                        }

                        // Preview advice banner
                        Text(
                            text = "Note: Always preview link using the Stream or Preview option from the 3 dot menu before downloading to avoid any issue (like no sound, blank screen etc) after download",
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                            color = warningOrange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 6.dp)
                        )

                        // Batch download button when multi-select has checked items
                        if (multiSelectMode && selectedIds.isNotEmpty()) {
                            val chosen = filteredAndSorted.filter { it.id in selectedIds && !it.isDrmProtected }
                            Button(
                                onClick = {
                                    if (chosen.isNotEmpty()) {
                                        onDownloadBatch(chosen, convertTsToMp4)
                                        selectedIds = emptySet()
                                        multiSelectMode = false
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 4.dp)
                                    .height(44.dp)
                                    .testTag("grabber_download_selected_button")
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.DOWNLOADS,
                                    tint = Color.White,
                                    contentDescription = null,
                                    size = 18.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Download Selected (${chosen.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }

                        HorizontalDivider(color = dividerColor, thickness = 1.dp)

                        // Detected Media List
                        if (filteredAndSorted.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.VIDEO_GRABBER,
                                        tint = mutedText,
                                        contentDescription = null,
                                        size = 44.dp
                                    )
                                    Text(
                                        text = if (detectedMedia.isEmpty()) {
                                            "No full videos detected yet"
                                        } else {
                                            "All detected clips match active filters"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = primaryText
                                    )
                                    Text(
                                        text = if (detectedMedia.isEmpty()) {
                                            "Play the video on this webpage for 1-2 seconds, then tap RESET to detect all HLS qualities and direct MP4 streams."
                                        } else {
                                            "Small preview clips under 1 MB ($hiddenSmallCount) are hidden automatically. Open the Filter icon above to view them."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryText
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                items(filteredAndSorted, key = { it.id }) { item ->
                                    DetectedMediaItemRow(
                                        item = item,
                                        multiSelectMode = multiSelectMode,
                                        isSelected = item.id in selectedIds,
                                        primaryText = primaryText,
                                        secondaryText = secondaryText,
                                        mutedText = mutedText,
                                        accent = accent,
                                        onRowClick = {
                                            if (item.isDrmProtected) {
                                                onNotify("DRM-protected stream cannot be downloaded")
                                            } else if (multiSelectMode) {
                                                selectedIds = if (item.id in selectedIds) {
                                                    selectedIds - item.id
                                                } else {
                                                    selectedIds + item.id
                                                }
                                            } else {
                                                confirmTarget = item
                                            }
                                        },
                                        onDownload = {
                                            if (item.isDrmProtected) {
                                                onNotify("DRM-protected stream cannot be downloaded")
                                            } else {
                                                confirmTarget = item
                                            }
                                        },
                                        onStreamPreview = { onStreamInNewTab(item) },
                                        onRenameAndDownload = { renameTarget = item },
                                        onCopyUrl = {
                                            clipboard.setText(AnnotatedString(item.url))
                                            onNotify("Stream URL copied")
                                        }
                                    )
                                    HorizontalDivider(
                                        color = dividerColor,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = dividerColor, thickness = 1.dp)

                        // Bottom Footer Action Bar: CLEAR ALL | SORT | CLOSE
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    selectedIds = emptySet()
                                    onClearAll()
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("grabber_clear_all_button")
                            ) {
                                Text(
                                    text = "CLEAR ALL",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp
                                    ),
                                    color = accent
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            Box {
                                TextButton(
                                    onClick = { showSortMenu = true },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("grabber_sort_button")
                                ) {
                                    Text(
                                        text = "SORT",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.5.sp
                                        ),
                                        color = accent
                                    )
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    GrabberSortMode.entries.forEach { mode ->
                                        DropdownMenuItem(
                                            text = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = mode.label,
                                                        fontWeight = if (sortMode == mode) FontWeight.SemiBold else FontWeight.Normal
                                                    )
                                                    if (sortMode == mode) {
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                                                    }
                                                }
                                            },
                                            onClick = {
                                                sortMode = mode
                                                showSortMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("grabber_close_button")
                            ) {
                                Text(
                                    text = "CLOSE",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp
                                    ),
                                    color = accent
                                )
                            }
                        }
                    }
                }
            }
        }
    }


    // 1DM-style "Download file!" Confirmation Dialog when tapping any detected file
    confirmTarget?.let { target ->
        var draftName by remember(target.id) { mutableStateOf(target.title) }
        var wifiOnly by remember(target.id) { mutableStateOf(false) }
        val context = androidx.compose.ui.platform.LocalContext.current
        val freeStorageText = remember {
            runCatching {
                val stat = android.os.StatFs(android.os.Environment.getDataDirectory().path)
                val avail = formatBytes(stat.availableBytes)
                val total = formatBytes(stat.totalBytes)
                "$avail / $total free"
            }.getOrDefault("Storage info unavailable")
        }
        val fileSizeText = remember(target.sizeBytes, target.isEstimatedSize) {
            if (target.sizeBytes > 0L) {
                val b = formatBytes(target.sizeBytes)
                if (target.isEstimatedSize) "~$b" else b
            } else {
                "Unknown size"
            }
        }
        AlertDialog(
            onDismissRequest = { confirmTarget = null },
            title = { Text("Download file!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = target.url,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(target.url))
                            onNotify("Link copied")
                        }) { Text("Copy") }
                        TextButton(onClick = {
                            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, target.url)
                            }
                            runCatching {
                                context.startActivity(android.content.Intent.createChooser(sendIntent, "Share link"))
                            }
                        }) { Text("Share") }
                    }
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        label = { Text("Save as") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Size: $fileSizeText  •  Storage: $freeStorageText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { wifiOnly = !wifiOnly }
                    ) {
                        Checkbox(checked = wifiOnly, onCheckedChange = { wifiOnly = it })
                        Text("Wi-Fi only", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        val finalName = draftName.trim().ifBlank { target.title }
                        onDownloadSingle(target, finalName, convertTsToMp4, wifiOnly, false)
                        onNotify("Added to queue: $finalName")
                        confirmTarget = null
                    }) { Text("ADD") }
                    Button(onClick = {
                        val finalName = draftName.trim().ifBlank { target.title }
                        onDownloadSingle(target, finalName, convertTsToMp4, wifiOnly, true)
                        confirmTarget = null
                    }) { Text("START") }
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmTarget = null }) { Text("CANCEL") }
            }
        )
    }

    // Rename & Download dialog
    renameTarget?.let { target ->
        var draftName by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename & Download") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = { Text("Filename") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grabber_rename_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val finalName = draftName.trim().ifBlank { target.title }
                        onDownloadSingle(target, finalName, convertTsToMp4, false, true)
                        renameTarget = null
                    }
                ) { Text("Download") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DetectedMediaItemRow(
    item: DetectedMediaResource,
    multiSelectMode: Boolean,
    isSelected: Boolean,
    primaryText: Color,
    secondaryText: Color,
    mutedText: Color,
    accent: Color,
    onRowClick: () -> Unit,
    onDownload: () -> Unit,
    onStreamPreview: () -> Unit,
    onRenameAndDownload: () -> Unit,
    onCopyUrl: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val sizeLabel = remember(item.sizeBytes, item.isEstimatedSize) {
        if (item.sizeBytes > 0L) {
            val formatted = formatBytes(item.sizeBytes).replace(" ", "")
            if (item.isEstimatedSize) "~$formatted" else formatted
        } else {
            item.format
        }
    }
    val durationLabel = remember(item.durationSeconds) { formatDurationShort(item.durationSeconds) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick)
            .padding(start = if (multiSelectMode) 6.dp else 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
            .testTag("grabber_media_row_${item.id.take(8)}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (multiSelectMode) {
            Checkbox(
                checked = isSelected,
                enabled = !item.isDrmProtected,
                onCheckedChange = { onRowClick() },
                colors = CheckboxDefaults.colors(checkedColor = accent)
            )
        }

        // Left metadata column: Film reel icon + size (~440.3MB) + HLS parts (137 parts)
        Column(
            modifier = Modifier.width(74.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            SolarLineDuotoneIcon(
                kind = if (item.mimeType.startsWith("audio/")) SolarIconKind.DOWNLOADS else SolarIconKind.VIDEO,
                tint = if (item.isDrmProtected) StatusWarningAmber else primaryText.copy(alpha = 0.78f),
                contentDescription = null,
                size = 24.dp,
                strokeWidth = 1.6.dp
            )
            Text(
                text = sizeLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.segmentCount > 0) {
                Text(
                    text = "${item.segmentCount} parts",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp
                    ),
                    color = mutedText,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Center column: CDN URL snippet + Bold clean filename + Resolution + Duration
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.url,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp
                ),
                color = mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                color = primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.resolutionLabel.isNullOrBlank()) {
                Text(
                    text = "Resolution: ${item.resolutionLabel}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = secondaryText,
                    maxLines = 1
                )
            }
            if (durationLabel.isNotBlank()) {
                Text(
                    text = "Duration: $durationLabel",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = secondaryText,
                    maxLines = 1
                )
            }
            if (item.isDrmProtected) {
                Text(
                    text = "DRM Protected (restricted)",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusWarningAmber
                )
            }
        }

        // Right column: 3-dot options menu
        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("grabber_row_menu_${item.id.take(8)}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Media options",
                    tint = secondaryText,
                    modifier = Modifier.size(22.dp)
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    text = { Text("Stream / Preview (New Tab)") },
                    onClick = {
                        menuExpanded = false
                        onStreamPreview()
                    }
                )
                DropdownMenuItem(
                    leadingIcon = {
                        SolarLineDuotoneIcon(kind = SolarIconKind.DOWNLOADS, tint = accent, contentDescription = null, size = 18.dp)
                    },
                    text = { Text("Download") },
                    enabled = !item.isDrmProtected,
                    onClick = {
                        menuExpanded = false
                        onDownload()
                    }
                )
                DropdownMenuItem(
                    leadingIcon = {
                        SolarLineDuotoneIcon(kind = SolarIconKind.EDIT, tint = secondaryText, contentDescription = null, size = 18.dp)
                    },
                    text = { Text("Rename & Download") },
                    enabled = !item.isDrmProtected,
                    onClick = {
                        menuExpanded = false
                        onRenameAndDownload()
                    }
                )
                DropdownMenuItem(
                    leadingIcon = {
                        SolarLineDuotoneIcon(kind = SolarIconKind.DUPLICATE, tint = secondaryText, contentDescription = null, size = 18.dp)
                    },
                    text = { Text("Copy URL") },
                    onClick = {
                        menuExpanded = false
                        onCopyUrl()
                    }
                )
            }
        }
    }
}

@Composable
private fun FilterFunnelIcon(
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.14f, h * 0.18f)
            lineTo(w * 0.86f, h * 0.18f)
            lineTo(w * 0.58f, h * 0.52f)
            lineTo(w * 0.58f, h * 0.84f)
            lineTo(w * 0.42f, h * 0.74f)
            lineTo(w * 0.42f, h * 0.52f)
            close()
        }
        drawPath(path = path, color = tint)
        drawLine(
            color = tint,
            start = Offset(w * 0.14f, h * 0.18f),
            end = Offset(w * 0.86f, h * 0.18f),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
        )
    }
}
