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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.ExtensionCompat
import com.example.data.db.ExtensionEntity
import com.example.engine.EngineCapabilities
import com.example.ui.glass.GlassSquircleIconTile
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.BadgeOrangeBg
import com.example.ui.theme.BadgeOrangeFg
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusSecureGreen
import com.example.ui.theme.StatusWarningAmber

@Composable
fun ExtensionsScreen(
    extensions: List<ExtensionEntity>,
    capabilities: EngineCapabilities,
    onBack: () -> Unit,
    onPickExtensionArchive: () -> Unit,
    onCreateUserScript: (name: String, hostPattern: String, jsCode: String) -> Unit,
    onToggleEnabled: (ExtensionEntity, Boolean) -> Unit,
    onTogglePinned: (String, Boolean) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val glassStyle = LocalGlassStyle.current
    var showScriptDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "ext_header") {
                Row(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("extensions_back_button")) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.BACK,
                            tint = MaterialTheme.colorScheme.onBackground,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            size = 24.dp
                        )
                    }
                    GlassSquircleIconTile(
                        icon = SolarIconKind.EXTENSIONS,
                        tintColor = BadgeOrangeBg,
                        lightModeIconColor = BadgeOrangeFg,
                        contentDescription = null,
                        size = 40.dp,
                        iconSize = 20.dp,
                        cornerRadius = 13.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Extensions Manager", style = MaterialTheme.typography.titleLarge)
                }
            }

            // Honest Engine Compatibility Status Banner
            item(key = "ext_engine_status") {
                LiquidGlassSurface(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    tone = GlassTone.OBSIDIAN_PANEL
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Engine: ${capabilities.displayName}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Chrome .crx / .zip extensions parse _locales/en/messages.json automatically and run with BeeSurf's lightweight chrome.runtime, chrome.storage.local, and chrome.i18n polyfill shim.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onPickExtensionArchive,
                                colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor),
                                modifier = Modifier.testTag("extensions_pick_crx_button")
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.FOLDER,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    contentDescription = null,
                                    size = 16.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Inspect .crx / .zip")
                            }
                            OutlinedButton(
                                onClick = { showScriptDialog = true },
                                modifier = Modifier.testTag("extensions_add_script_button")
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.CODE,
                                    tint = MaterialTheme.colorScheme.primary,
                                    contentDescription = null,
                                    size = 16.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Content Script")
                            }
                        }
                    }
                }
            }

            if (extensions.isEmpty()) {
                item(key = "ext_empty") {
                    LiquidGlassSurface(
                        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        tone = GlassTone.OBSIDIAN_PANEL
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.EXTENSIONS,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                contentDescription = null,
                                size = 40.dp
                            )
                            Text("No extensions installed", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Import a Chrome .crx/.zip package to inspect its manifest & permissions, or add a compatible DOM content script.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(extensions, key = { it.id }) { ext ->
                    LiquidGlassSurface(
                        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        tone = GlassTone.OBSIDIAN_PANEL
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${ext.name} v${ext.version}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (ext.isEnabled) "Active (MV${ext.manifestVersion} • Polyfill Ready)" else "Ready (MV${ext.manifestVersion} • Content Script)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ext.isEnabled) StatusSecureGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = ext.isEnabled,
                                    enabled = true,
                                    onCheckedChange = { onToggleEnabled(ext, it) }
                                )
                            }
                            Text(ext.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "Permissions: ${ext.permissionsCsv}\nHosts: ${ext.hostMatchesCsv}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = ext.compatibilityNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onTogglePinned(ext.id, !ext.pinnedToToolbar) }) {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.PIN,
                                        tint = MaterialTheme.colorScheme.primary,
                                        contentDescription = null,
                                        size = 16.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (ext.pinnedToToolbar) "Unpin Toolbar" else "Pin to Toolbar")
                                }
                                TextButton(onClick = { onRemove(ext.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Remove")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScriptDialog) {
        var name by remember { mutableStateOf("Reading Contrast Helper") }
        var host by remember { mutableStateOf("<all_urls>") }
        var js by remember {
            mutableStateOf("document.documentElement.style.scrollBehavior = 'smooth';")
        }
        AlertDialog(
            onDismissRequest = { showScriptDialog = false },
            title = { Text("Add Content Script Extension") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Extension Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Host Match (<all_urls> or domain)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = js,
                        onValueChange = { js = it },
                        label = { Text("JavaScript Content Script") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (js.isNotBlank()) {
                        onCreateUserScript(name, host, js)
                        showScriptDialog = false
                    }
                }) { Text("Install") }
            },
            dismissButton = {
                TextButton(onClick = { showScriptDialog = false }) { Text("Cancel") }
            }
        )
    }
}
