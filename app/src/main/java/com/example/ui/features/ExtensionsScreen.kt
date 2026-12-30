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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.ExtensionEntity
import com.example.engine.EngineCapabilities
import com.example.extensions.gecko.AmoAddonCatalogItem
import com.example.extensions.gecko.GeckoAddonItem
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
import java.util.Locale

@Composable
fun ExtensionsScreen(
    extensions: List<ExtensionEntity>,
    capabilities: EngineCapabilities,
    geckoAddons: List<GeckoAddonItem>,
    amoCatalog: List<AmoAddonCatalogItem>,
    isAmoLoading: Boolean,
    amoError: String?,
    amoSearchQuery: String,
    amoFilter: String,
    isGeckoAddonBusy: Boolean,
    onBack: () -> Unit,
    onPickExtensionArchive: () -> Unit,
    onPickXpiArchive: () -> Unit,
    onCreateUserScript: (name: String, hostPattern: String, jsCode: String) -> Unit,
    onToggleEnabled: (ExtensionEntity, Boolean) -> Unit,
    onTogglePinned: (String, Boolean) -> Unit,
    onRemove: (String) -> Unit,
    onRefreshGeckoAddons: () -> Unit,
    onUpdateAllGeckoAddons: () -> Unit,
    onToggleGeckoAddonEnabled: (String, Boolean) -> Unit,
    onToggleGeckoAddonPrivate: (String, Boolean) -> Unit,
    onUninstallGeckoAddon: (String) -> Unit,
    onOpenGeckoAddonPopup: (String) -> Unit,
    onOpenGeckoAddonPage: (String) -> Unit,
    onOpenOfficialAmoStore: () -> Unit,
    onAmoSearchQueryChange: (String) -> Unit,
    onAmoSearchSubmit: (String) -> Unit,
    onAmoFilterSelect: (String) -> Unit,
    onInstallAmoAddon: (AmoAddonCatalogItem) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val isGeckoActive = capabilities.engineId == "gecko"
    val glassStyle = LocalGlassStyle.current
    var showScriptDialog by remember { mutableStateOf(false) }
    var selectedTab by remember(isGeckoActive) {
        mutableIntStateOf(if (isGeckoActive) 0 else 2)
    }

    LaunchedEffect(isGeckoActive) {
        if (isGeckoActive) {
            onRefreshGeckoAddons()
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 1 && amoCatalog.isEmpty() && !isAmoLoading) {
            onAmoFilterSelect(amoFilter)
        }
    }

    val installedGeckoIds = remember(geckoAddons) {
        geckoAddons.map { it.id.lowercase(Locale.ROOT) }.toSet()
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Add-ons & Extensions", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = capabilities.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isGeckoActive) StatusSecureGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isGeckoAddonBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = glassStyle.accentColor
                        )
                    }
                }
            }

            // Segmented Filter Chips
            item(key = "ext_tabs") {
                Row(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = { Text("Firefox (${geckoAddons.size})") }
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = { Text("AMO Store") }
                    )
                    FilterChip(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        label = { Text("Scripts (${extensions.size})") }
                    )
                }
            }

            when (selectedTab) {
                // --- TAB 0: INSTALLED FIREFOX (GECKOVIEW) ADD-ONS ---
                0 -> {
                    item(key = "gecko_status_card") {
                        LiquidGlassSurface(
                            modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            tone = GlassTone.OBSIDIAN_PANEL
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = if (isGeckoActive) {
                                        "Official Mozilla Firefox Add-ons"
                                    } else {
                                        "Switch to GeckoView for Firefox Add-ons"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isGeckoActive) {
                                        "Signed WebExtensions from addons.mozilla.org run natively inside GeckoView with full background script, content script, and private browsing controls."
                                    } else {
                                        "You are currently using Android WebView. Go to Settings → Browser Engine → GeckoView (Firefox) and restart BeeSurf to activate native Mozilla add-ons."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isGeckoActive) MaterialTheme.colorScheme.onSurfaceVariant else StatusWarningAmber
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onOpenOfficialAmoStore,
                                        colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                                    ) {
                                        SolarLineDuotoneIcon(
                                            kind = SolarIconKind.OPEN_EXTERNAL,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            contentDescription = null,
                                            size = 16.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Open AMO")
                                    }
                                    OutlinedButton(onClick = onPickXpiArchive) {
                                        SolarLineDuotoneIcon(
                                            kind = SolarIconKind.FOLDER,
                                            tint = MaterialTheme.colorScheme.primary,
                                            contentDescription = null,
                                            size = 16.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Install .xpi")
                                    }
                                }
                                if (isGeckoActive && geckoAddons.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = onUpdateAllGeckoAddons) {
                                            Text("Check Updates")
                                        }
                                        TextButton(onClick = onRefreshGeckoAddons) {
                                            Text("Refresh List")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (geckoAddons.isEmpty()) {
                        item(key = "gecko_empty") {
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
                                        kind = SolarIconKind.EXTENSIONS,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        contentDescription = null,
                                        size = 40.dp
                                    )
                                    Text("No Firefox add-ons yet", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Browse the AMO Store tab to install uBlock Origin, Dark Reader, Bitwarden, and other signed Firefox Android extensions.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { selectedTab = 1 },
                                        colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                                    ) {
                                        Text("Browse AMO Store")
                                    }
                                }
                            }
                        }
                    } else {
                        items(geckoAddons, key = { "gecko_${it.id}" }) { addon ->
                            GeckoAddonCard(
                                addon = addon,
                                onToggleEnabled = { onToggleGeckoAddonEnabled(addon.id, it) },
                                onTogglePrivate = { onToggleGeckoAddonPrivate(addon.id, it) },
                                onOpenOptions = addon.optionsPageUrl?.let { url -> { onOpenGeckoAddonPage(url) } },
                                onOpenPopup = { onOpenGeckoAddonPopup(addon.id) },
                                onOpenAmoPage = addon.amoListingUrl?.let { url -> { onOpenGeckoAddonPage(url) } },
                                onUninstall = { onUninstallGeckoAddon(addon.id) }
                            )
                        }
                    }
                }

                // --- TAB 1: OFFICIAL MOZILLA AMO STORE (API v5) ---
                1 -> {
                    item(key = "amo_search_header") {
                        LiquidGlassSurface(
                            modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            tone = GlassTone.OBSIDIAN_PANEL
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = amoSearchQuery,
                                        onValueChange = onAmoSearchQueryChange,
                                        label = { Text("Search Firefox Add-ons") },
                                        placeholder = { Text("e.g. uBlock, Dark Reader, Bitwarden") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = { onAmoSearchSubmit(amoSearchQuery) },
                                        colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                                    ) {
                                        Text("Search")
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = amoFilter == "popular",
                                        onClick = { onAmoFilterSelect("popular") },
                                        label = { Text("Popular") }
                                    )
                                    FilterChip(
                                        selected = amoFilter == "recommended",
                                        onClick = { onAmoFilterSelect("recommended") },
                                        label = { Text("Recommended") }
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    TextButton(onClick = onOpenOfficialAmoStore) {
                                        Text("Web Store")
                                    }
                                }
                            }
                        }
                    }

                    if (isAmoLoading) {
                        item(key = "amo_loading") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(color = glassStyle.accentColor)
                                    Text(
                                        "Loading addons.mozilla.org...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else if (!amoError.isNullOrBlank()) {
                        item(key = "amo_error") {
                            LiquidGlassSurface(
                                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                tone = GlassTone.OBSIDIAN_PANEL
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Could not load AMO catalog", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = amoError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusWarningAmber
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { onAmoSearchSubmit(amoSearchQuery) }) {
                                            Text("Retry")
                                        }
                                        TextButton(onClick = onOpenOfficialAmoStore) {
                                            Text("Open Website")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(amoCatalog, key = { "amo_${it.id}_${it.slug}" }) { item ->
                            val isInstalled = installedGeckoIds.contains(item.guid.lowercase(Locale.ROOT))
                            AmoCatalogCard(
                                item = item,
                                isInstalled = isInstalled,
                                isGeckoActive = isGeckoActive,
                                onInstall = { onInstallAmoAddon(item) },
                                onOpenPage = { onOpenGeckoAddonPage(item.amoPageUrl) }
                            )
                        }
                    }
                }

                // --- TAB 2: EXISTING .CRX / .ZIP & CONTENT SCRIPT EXTENSIONS ---
                2 -> {
                    item(key = "ext_engine_status") {
                        LiquidGlassSurface(
                            modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            tone = GlassTone.OBSIDIAN_PANEL
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "WebView Scripts & .CRX Polyfill",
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
                                    Text("No scripts installed", style = MaterialTheme.typography.titleMedium)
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

@Composable
private fun GeckoAddonCard(
    addon: GeckoAddonItem,
    onToggleEnabled: (Boolean) -> Unit,
    onTogglePrivate: (Boolean) -> Unit,
    onOpenPopup: () -> Unit,
    onOpenOptions: (() -> Unit)?,
    onOpenAmoPage: (() -> Unit)?,
    onUninstall: () -> Unit
) {
    val glassStyle = LocalGlassStyle.current
    LiquidGlassSurface(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .clickable(enabled = addon.isEnabled, onClick = onOpenPopup),
        shape = RoundedCornerShape(20.dp),
        tone = GlassTone.OBSIDIAN_PANEL
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${addon.name} v${addon.version}",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (addon.isRecommended) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = StatusSecureGreen.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "Recommended",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusSecureGreen,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(if (addon.isEnabled) "Active" else "Disabled")
                            if (addon.creatorName.isNotBlank()) append(" • ${addon.creatorName}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (addon.isEnabled) StatusSecureGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = addon.isEnabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            Text(
                text = addon.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Allow in Private Browsing",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = addon.allowedInPrivateBrowsing,
                    onCheckedChange = onTogglePrivate
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenPopup,
                    enabled = addon.isEnabled,
                    colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                ) {
                    Text("Open Popup")
                }
                if (onOpenOptions != null) {
                    OutlinedButton(onClick = onOpenOptions) {
                        Text("Settings")
                    }
                }
                if (onOpenAmoPage != null) {
                    TextButton(onClick = onOpenAmoPage) {
                        Text("AMO Page")
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onUninstall) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Remove")
                }
            }
        }
    }
}

@Composable
private fun AmoCatalogCard(
    item: AmoAddonCatalogItem,
    isInstalled: Boolean,
    isGeckoActive: Boolean,
    onInstall: () -> Unit,
    onOpenPage: () -> Unit
) {
    val glassStyle = LocalGlassStyle.current
    LiquidGlassSurface(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        tone = GlassTone.OBSIDIAN_PANEL
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!item.iconUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.iconUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    GlassSquircleIconTile(
                        icon = SolarIconKind.EXTENSIONS,
                        tintColor = BadgeOrangeBg,
                        lightModeIconColor = BadgeOrangeFg,
                        contentDescription = null,
                        size = 44.dp,
                        iconSize = 22.dp,
                        cornerRadius = 12.dp
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        append(item.authorName)
                        if (item.averageRating > 0) {
                            append(" • ★ ${String.format(Locale.US, "%.1f", item.averageRating)}")
                        }
                        if (item.averageDailyUsers > 0) {
                            append(" • ${formatUserCount(item.averageDailyUsers)} users")
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (item.isRecommended) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StatusSecureGreen.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "★ Rec",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusSecureGreen,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (item.summary.isNotBlank()) {
                Text(
                    text = item.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = onOpenPage) {
                    Text("Details")
                }
                Spacer(modifier = Modifier.weight(1f))
                if (isInstalled) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StatusSecureGreen.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "Installed",
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusSecureGreen,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    Button(
                        onClick = onInstall,
                        enabled = isGeckoActive,
                        colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                    ) {
                        Text(if (isGeckoActive) "Add" else "Gecko Only")
                    }
                }
            }
        }
    }
}

private fun formatUserCount(users: Long): String = when {
    users >= 1_000_000L -> String.format(Locale.US, "%.1fM", users / 1_000_000.0)
    users >= 1_000L -> String.format(Locale.US, "%.1fK", users / 1_000.0)
    else -> users.toString()
}
