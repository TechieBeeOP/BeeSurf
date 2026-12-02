package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.DownloadEntity
import com.example.data.db.DownloadStatus
import com.example.downloads.formatBytes
import com.example.engine.DetectedMediaResource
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

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    onBack: () -> Unit,
    onEnqueueManualUrl: (url: String, fileName: String) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
    onOpenFile: (DownloadEntity) -> Unit,
    onShareFile: (DownloadEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var showAddDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "dl_header") {
                Row(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("downloads_back_button")) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.BACK,
                            tint = MaterialTheme.colorScheme.onBackground,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            size = 24.dp
                        )
                    }
                    GlassSquircleIconTile(
                        icon = SolarIconKind.DOWNLOADS,
                        tintColor = BadgeTerracottaBg,
                        lightModeIconColor = BadgeTerracottaFg,
                        contentDescription = null,
                        size = 40.dp,
                        iconSize = 20.dp,
                        cornerRadius = 13.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Download Manager",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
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

            if (downloads.isEmpty()) {
                item(key = "dl_empty") {
                    LiquidGlassSurface(
                        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        tone = GlassTone.OBSIDIAN_PANEL
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.DOWNLOADS,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                contentDescription = null,
                                size = 42.dp
                            )
                            Text("No downloads yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Tap any downloadable file while browsing, queue detected videos from Video Grabber, or tap + to download a direct HTTPS URL.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(downloads, key = { it.id }) { item ->
                    DownloadItemCard(
                        item = item,
                        onPause = { onPause(item.id) },
                        onResume = { onResume(item.id) },
                        onCancel = { onCancel(item.id) },
                        onDelete = { onDelete(item.id) },
                        onOpen = { onOpenFile(item) },
                        onShare = { onShareFile(item) }
                    )
                }
            }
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
                    val cleanName = name.ifBlank { url.substringAfterLast('/').substringBefore('?').ifBlank { "download.bin" } }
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
private fun DownloadItemCard(
    item: DownloadEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit
) {
    val solarIcon = if (item.mimeType.startsWith("video/")) SolarIconKind.VIDEO else SolarIconKind.DOWNLOADS
    val progress = if (item.totalBytes > 0) (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    LiquidGlassSurface(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        tone = GlassTone.OBSIDIAN_PANEL
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassSquircleIconTile(
                    icon = solarIcon,
                    tintColor = BadgeTerracottaBg,
                    lightModeIconColor = BadgeTerracottaFg,
                    contentDescription = null,
                    size = 42.dp,
                    iconSize = 20.dp,
                    cornerRadius = 13.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val speedText = if (item.speedBytesPerSec > 0) " • ${formatBytes(item.speedBytesPerSec)}/s" else ""
                    val sizeText = if (item.totalBytes > 0) "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}" else formatBytes(item.downloadedBytes)
                    Text(
                        text = "${item.status} • $sizeText$speedText",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = when (item.status) {
                            DownloadStatus.COMPLETED -> StatusSecureGreen
                            DownloadStatus.FAILED -> StatusDangerRed
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete record", modifier = Modifier.size(19.dp))
                }
            }

            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = LocalGlassStyle.current.accentColor
                )
            }

            if (!item.errorMessage.isNullOrBlank()) {
                val statusColor = when (item.status) {
                    DownloadStatus.COMPLETED -> StatusSecureGreen
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> LocalGlassStyle.current.accentColor
                    else -> StatusDangerRed
                }
                Text(text = item.errorMessage, style = MaterialTheme.typography.bodySmall, color = statusColor)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (item.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        OutlinedButton(onClick = onPause) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.PAUSE,
                                tint = MaterialTheme.colorScheme.primary,
                                contentDescription = null,
                                size = 16.dp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pause")
                        }
                        OutlinedButton(onClick = onCancel) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.CLOSE,
                                tint = MaterialTheme.colorScheme.primary,
                                contentDescription = null,
                                size = 16.dp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel")
                        }
                    }
                    DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
                        Button(onClick = onResume) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Resume")
                        }
                    }
                    DownloadStatus.COMPLETED -> {
                        Button(onClick = onOpen) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.OPEN_EXTERNAL,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                contentDescription = null,
                                size = 16.dp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Open")
                        }
                        OutlinedButton(onClick = onShare) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share")
                        }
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

            item(key = "vg_actions_banner") {
                LiquidGlassSurface(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    tone = GlassTone.OBSIDIAN_PANEL
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cast & Media Handoff", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Send playable non-DRM streams to Android media players or cast displays.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        OutlinedButton(onClick = onOpenCastPicker) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.CAST,
                                tint = MaterialTheme.colorScheme.primary,
                                contentDescription = null,
                                size = 16.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cast")
                        }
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
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.VIDEO_GRABBER,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                contentDescription = null,
                                size = 40.dp
                            )
                            Text("No media streams detected on current tab", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Browse a page with HTML5 video/audio and tap Rescan. DRM-encrypted streams are flagged and never bypassed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val sizeStr = if (res.sizeBytes > 0L) {
                                    val b = formatBytes(res.sizeBytes)
                                    if (res.isEstimatedSize) " • ~$b" else " • $b"
                                } else ""
                                val partsStr = if (res.segmentCount > 0) " • ${res.segmentCount} parts" else ""
                                Text(
                                    text = "${res.format} • ${res.qualityLabel}$sizeStr$partsStr",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (res.isDrmProtected) StatusWarningAmber else glassStyle.accentColor
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                if (res.isDrmProtected) {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.LOCK,
                                        tint = StatusWarningAmber,
                                        contentDescription = "DRM Protected",
                                        size = 16.dp
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("DRM Protected", style = MaterialTheme.typography.labelSmall, color = StatusWarningAmber)
                                }
                            }
                            Text(
                                text = res.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val metaBits = buildList {
                                if (!res.resolutionLabel.isNullOrBlank()) add("Resolution: ${res.resolutionLabel}")
                                if (res.durationSeconds > 0.0) add("Duration: ${com.example.engine.formatDurationShort(res.durationSeconds)}")
                            }.joinToString("  •  ")
                            if (metaBits.isNotBlank()) {
                                Text(
                                    text = metaBits,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = res.url,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onQueueDownload(res) },
                                    enabled = !res.isDrmProtected,
                                    colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                                ) {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.DOWNLOADS,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        contentDescription = null,
                                        size = 16.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (res.isDrmProtected) "Restricted" else "Download")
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

            if (completedMediaDownloads.isNotEmpty()) {
                item(key = "vg_saved_header") {
                    Text(
                        text = "Downloaded Media Library",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(top = 6.dp)
                    )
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
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.VIDEO,
                                tint = glassStyle.accentColor,
                                contentDescription = null,
                                size = 22.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatBytes(file.downloadedBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onOpenLocalFile(file) }) { Text("Play") }
                        }
                    }
                }
            }
        }
    }
}
