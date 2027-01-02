package com.example.ui.home

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.SpeedDialEntity
import com.example.data.prefs.SearchEngineOption
import com.example.data.prefs.UserPreferences
import com.example.data.prefs.WallpaperOption
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SearchEngineGlyph
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.glass.SpeedDialIconTile
import com.example.ui.glass.VisualSearchGlyph
import com.example.ui.glass.VoiceSearchGlyph
import com.example.ui.glass.adaptiveBackdropBlur
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalHazeState
import com.example.ui.theme.ObsidianBg
import com.example.widgets.CitySearchResult
import com.example.widgets.HomeWidgetType
import com.example.widgets.HomeWidgetsState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

/**
 * BeeSurf Home Screen faithfully reproducing Reference Image 1:
 * - Full-screen photographic twilight cityscape background + subtle dark scrim
 * - Circular frosted glass profile avatar + "Welcome, TechieBeeOP" + circular Settings button
 * - Large rounded frosted Google-style omnibox with Search Engine icon, Visual Search, and Voice Search
 * - Frosted "Speed Dial" header pill
 * - Asymmetric translucent Liquid Glass Speed Dial bento cards (ETH + Uniswap tall left; BTC & SOL stacked right)
 */
@Composable
fun HomeScreen(
    preferences: UserPreferences,
    speedDialItems: List<SpeedDialEntity>,
    widgetsState: HomeWidgetsState,
    shouldFocusSearch: Boolean,
    isBlurredOverlayActive: Boolean,
    onConsumeSearchFocus: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onSelectSearchEngine: (String) -> Unit,
    onVoiceSearchClick: () -> Unit,
    onVisualSearchClick: () -> Unit,
    onShortcutClick: (SpeedDialEntity) -> Unit,
    onAddShortcut: (title: String, url: String, iconKey: String) -> Unit,
    onUpdateShortcut: (SpeedDialEntity, String, String, String) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onMoveShortcut: (SpeedDialEntity, Int) -> Unit,
    onAddWidget: (HomeWidgetType) -> Unit,
    onRemoveWidget: (HomeWidgetType) -> Unit,
    onMoveWidget: (HomeWidgetType, Int) -> Unit,
    onToggleClockVariant: () -> Unit,
    onSearchWeatherCities: suspend (String) -> List<CitySearchResult>,
    onSelectWeatherCity: (CitySearchResult) -> Unit,
    onRequestWeatherGps: () -> Unit,
    onRefreshWeather: () -> Unit,
    onUpdateQuickEvent: (String, String) -> Unit,
    onUpdateDockShortcut: (Int, String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val glassStyle = LocalGlassStyle.current
    val hazeState = LocalHazeState.current
    val primaryGlassText = if (glassStyle.isDark) GlassWhite else Color(0xFF0F172A)
    var queryText by remember { mutableStateOf("") }
    var isEditingSpeedDial by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showWidgetPicker by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<SpeedDialEntity?>(null) }
    var showEngineMenu by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(shouldFocusSearch) {
        if (shouldFocusSearch) {
            searchFocusRequester.requestFocus()
            onConsumeSearchFocus()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Full-screen Photographic Background Wallpaper acting as real-time Haze blur source
        HomeWallpaperBackdrop(
            preferences = preferences,
            blurBoost = if (isBlurredOverlayActive) 8.dp else 0.dp,
            modifier = if (com.example.ui.theme.LocalGlassStyle.current.isGlassyUi && hazeState != null) Modifier.hazeSource(hazeState) else Modifier
        )

        // 2. Main scrollable Home content respecting edge-to-edge top/bottom safe areas
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .adaptiveBackdropBlur(if (isBlurredOverlayActive) 6.dp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Top Greeting Header (Circular Avatar + "Welcome, TechieBeeOP" + Circular Settings Gear)
            if (preferences.showGreetingWidget) {
                item(key = "home_header") {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Circular Frosted Profile Avatar
                        LiquidGlassSurface(
                            modifier = Modifier
                                .size(60.dp)
                                .testTag("home_profile_avatar")
                                .clickable(role = Role.Button, onClick = onOpenProfile),
                            shape = CircleShape,
                            tone = GlassTone.FROSTED_LIGHT,
                            elevation = 8.dp
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (preferences.profileAvatarUri.isNotBlank()) {
                                    AsyncImage(
                                        model = preferences.profileAvatarUri,
                                        contentDescription = stringResource(R.string.cd_profile_avatar),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                                    )
                                } else {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.PROFILE,
                                        tint = GlassWhite.copy(alpha = 0.90f),
                                        contentDescription = stringResource(R.string.cd_profile_avatar),
                                        size = 30.dp,
                                        strokeWidth = 1.5.dp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.welcome_prefix),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 21.sp,
                                    lineHeight = 25.sp
                                ),
                                color = GlassWhite
                            )
                            Text(
                                text = preferences.profileName,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp,
                                    lineHeight = 27.sp
                                ),
                                color = GlassWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Circular Frosted Glass Settings Button
                        LiquidGlassSurface(
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("home_settings_button")
                                .clickable(role = Role.Button, onClick = onOpenSettings),
                            shape = CircleShape,
                            tone = if (glassStyle.isDark) GlassTone.FROSTED_DARK else GlassTone.FROSTED_LIGHT,
                            elevation = 8.dp
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.SETTINGS,
                                    tint = if (glassStyle.isDark) GlassWhite else Color(0xFF0F172A),
                                    contentDescription = stringResource(R.string.cd_open_settings),
                                    size = 24.dp,
                                    strokeWidth = 1.5.dp
                                )
                            }
                        }
                    }
                }
            }

            // Large Pill-Shaped Frosted Google-Style Search & URL Bar with Adaptive High-Contrast Readability
            item(key = "home_search_bar") {
                Spacer(modifier = Modifier.height(6.dp))
                val searchBarShape = RoundedCornerShape(30.dp)
                val isDarkSearch = glassStyle.isDark
                val isGlassySearch = glassStyle.isGlassyUi
                // Exact 4-theme tuning: Dark Obsidian / Light Frost use crisp solid-frosted floor (no haze wash);
                // Glassy Dark / Glassy Light keep live haze blur with balanced tint & specular edge.
                val sFrac = glassStyle.translucency.coerceIn(0f, 1f)
                val searchBarTint = when {
                    isGlassySearch && isDarkSearch -> Color(0xFF0F172A).copy(alpha = (0.28f + 0.42f * sFrac).coerceIn(0.28f, 0.70f))
                    isGlassySearch && !isDarkSearch -> Color(0xFFFFFFFF).copy(alpha = (0.40f + 0.42f * sFrac).coerceIn(0.40f, 0.82f))
                    isDarkSearch -> Color(0xFF0F172A).copy(alpha = (0.58f + 0.36f * sFrac).coerceIn(0.58f, 0.94f))
                    else -> Color(0xFFFFFFFF).copy(alpha = (0.60f + 0.34f * sFrac).coerceIn(0.60f, 0.94f))
                }
                val searchBarFallback = searchBarTint
                val searchBarBorder = when {
                    isGlassySearch && isDarkSearch -> Color.White.copy(alpha = 0.28f)
                    isGlassySearch && !isDarkSearch -> Color.White.copy(alpha = 0.72f)
                    isDarkSearch -> Color.White.copy(alpha = 0.18f)
                    else -> Color(0xFF0F172A).copy(alpha = 0.10f)
                }
                val searchTextColor = if (isDarkSearch) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                val searchHintColor = if (isDarkSearch) {
                    Color(0xFFF8FAFC).copy(alpha = 0.85f)
                } else {
                    Color(0xFF0F172A).copy(alpha = 0.60f)
                }
                // Text shadow only on dark glass; on light glass it would look like a smudge
                val searchTextShadow = if (isDarkSearch) {
                    Shadow(
                        color = Color.Black.copy(alpha = 0.80f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 6f
                    )
                } else {
                    null
                }
                val searchBarHazeStyle = remember(searchBarTint, searchBarFallback, isDarkSearch) {
                    HazeStyle(
                        backgroundColor = if (isDarkSearch) Color(0xFF0F172A) else Color(0xFFFFFFFF),
                        tints = listOf(HazeTint(searchBarTint)),
                        blurRadius = glassStyle.blurRadiusDp.coerceIn(0f, 32f).dp,
                        noiseFactor = 0.03f,
                        fallbackTint = HazeTint(searchBarFallback)
                    )
                }
                Box(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .height(60.dp)
                        .clip(searchBarShape)
                        .then(
                            if (isGlassySearch && hazeState != null) {
                                Modifier.hazeEffect(state = hazeState, style = searchBarHazeStyle)
                            } else {
                                Modifier.background(searchBarFallback)
                            }
                        )
                        .border(width = 1.2.dp, color = searchBarBorder, shape = searchBarShape)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .testTag("home_search_engine_selector")
                                    .clickable(role = Role.Button) { showEngineMenu = true },
                                contentAlignment = Alignment.Center
                            ) {
                                SearchEngineGlyph(engineId = preferences.searchEngineId, size = 26.dp)
                            }
                            DropdownMenu(
                                expanded = showEngineMenu,
                                onDismissRequest = { showEngineMenu = false }
                            ) {
                                SearchEngineOption.entries.forEach { engine ->
                                    DropdownMenuItem(
                                        text = { Text(engine.displayName) },
                                        onClick = {
                                            showEngineMenu = false
                                            onSelectSearchEngine(engine.id)
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (queryText.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_or_enter_url),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Normal,
                                        fontSize = 17.sp,
                                        shadow = searchTextShadow
                                    ),
                                    color = searchHintColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = queryText,
                                onValueChange = { queryText = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleMedium.copy(
                                    color = searchTextColor,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 17.sp,
                                    shadow = searchTextShadow
                                ),
                                cursorBrush = SolidColor(searchTextColor),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        if (queryText.isNotBlank()) {
                                            onSubmitQuery(queryText)
                                            queryText = ""
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester)
                                    .testTag("home_search_input")
                            )
                        }

                        // Visual Search (Lens) Button
                        IconButton(
                            onClick = onVisualSearchClick,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("home_visual_search_button")
                        ) {
                            VisualSearchGlyph(size = 24.dp)
                        }

                        // Voice Search (Mic) Button
                        IconButton(
                            onClick = onVoiceSearchClick,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("home_voice_search_button")
                        ) {
                            VoiceSearchGlyph(size = 24.dp)
                        }
                    }
                }
            }

            // Speed Dial Header Pill & Bento Cards (Reference Image 1)
            if (preferences.showSpeedDialWidget) {
                item(key = "speed_dial_header") {
                    Spacer(modifier = Modifier.height(10.dp))
                    LiquidGlassSurface(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(18.dp),
                        tone = GlassTone.FROSTED_DARK,
                        elevation = 8.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(GlassWhite.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.APPS_MENU,
                                    tint = GlassWhite.copy(alpha = 0.94f),
                                    contentDescription = null,
                                    size = 19.dp,
                                    strokeWidth = 1.5.dp
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.speed_dial),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 17.sp
                                ),
                                color = primaryGlassText,
                                modifier = Modifier.weight(1f)
                            )
                            // Optional + Widgets button right next to + (Add Shortcut) and Edit
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (glassStyle.isDark) Color.White.copy(alpha = 0.12f)
                                        else Color(0xFF0F172A).copy(alpha = 0.08f)
                                    )
                                    .testTag("speed_dial_add_widgets_button")
                                    .clickable(role = Role.Button) { showWidgetPicker = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.WIDGETS,
                                    tint = primaryGlassText.copy(alpha = 0.92f),
                                    contentDescription = stringResource(R.string.cd_add_widgets),
                                    size = 16.dp
                                )
                                Text(
                                    text = "+ Widgets",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp
                                    ),
                                    color = primaryGlassText
                                )
                            }
                            Spacer(modifier = Modifier.width(2.dp))
                            IconButton(
                                onClick = { showAddDialog = true },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("speed_dial_add_button")
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.NEW_TAB,
                                    tint = primaryGlassText.copy(alpha = 0.92f),
                                    contentDescription = "Add shortcut",
                                    size = 20.dp,
                                    strokeWidth = 1.5.dp
                                )
                            }
                            IconButton(
                                onClick = { isEditingSpeedDial = !isEditingSpeedDial },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("speed_dial_edit_toggle")
                            ) {
                                if (isEditingSpeedDial) {
                                    Icon(
                                        imageVector = Icons.Rounded.Done,
                                        contentDescription = "Finish editing shortcuts",
                                        tint = glassStyle.accentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.EDIT,
                                        tint = primaryGlassText.copy(alpha = 0.88f),
                                        contentDescription = "Edit shortcuts",
                                        size = 19.dp,
                                        strokeWidth = 1.5.dp
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "speed_dial_cards") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (preferences.speedDialLayout == "BENTO" && speedDialItems.size >= 4 && !isEditingSpeedDial) {
                            // Exact Asymmetric Bento Layout matching Reference Image 1
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Left Tall Frosted Card (ETH + Uniswap)
                                LiquidGlassSurface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(194.dp),
                                    shape = RoundedCornerShape(24.dp),
                                    tone = GlassTone.FROSTED_LIGHT,
                                    elevation = 12.dp
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp, vertical = 18.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        SpeedDialBentoRow(
                                            item = speedDialItems[0],
                                            onClick = { onShortcutClick(speedDialItems[0]) }
                                        )
                                        SpeedDialBentoRow(
                                            item = speedDialItems[1],
                                            onClick = { onShortcutClick(speedDialItems[1]) }
                                        )
                                    }
                                }

                                // Right Stacked Frosted Cards (BTC + SOL)
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SpeedDialSingleGlassCard(
                                        item = speedDialItems[2],
                                        onClick = { onShortcutClick(speedDialItems[2]) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(91.dp)
                                    )
                                    SpeedDialSingleGlassCard(
                                        item = speedDialItems[3],
                                        onClick = { onShortcutClick(speedDialItems[3]) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(91.dp)
                                    )
                                }
                            }

                            // Additional custom shortcuts beyond the initial 4 bento slots
                            val extras = speedDialItems.drop(4)
                            extras.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    pair.forEach { item ->
                                        SpeedDialSingleGlassCard(
                                            item = item,
                                            onClick = { onShortcutClick(item) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(82.dp)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            // Editable / Compact Grid mode
                            speedDialItems.forEachIndexed { index, item ->
                                LiquidGlassSurface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button) {
                                            if (isEditingSpeedDial) editingShortcut = item else onShortcutClick(item)
                                        },
                                    shape = RoundedCornerShape(20.dp),
                                    tone = GlassTone.FROSTED_LIGHT,
                                    elevation = 10.dp
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SpeedDialIconTile(
                                            iconKey = item.iconKey,
                                            fallbackTitle = item.title,
                                            size = 44.dp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = GlassWhite,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = item.url.removePrefix("https://").removePrefix("http://"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = GlassWhite.copy(alpha = 0.78f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isEditingSpeedDial) {
                                            IconButton(
                                                onClick = { onMoveShortcut(item, -1) },
                                                enabled = index > 0
                                            ) {
                                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up", tint = GlassWhite)
                                            }
                                            IconButton(
                                                onClick = { onMoveShortcut(item, 1) },
                                                enabled = index < speedDialItems.lastIndex
                                            ) {
                                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down", tint = GlassWhite)
                                            }
                                            IconButton(onClick = { onDeleteShortcut(item.id) }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Delete shortcut", tint = Color(0xFFFFB4AB))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Optional Android 16 Liquid Glass Widgets rendered cleanly below Speed Dial
            if (widgetsState.activeWidgets.isNotEmpty()) {
                item(key = "home_optional_widgets_shelf") {
                    HomeWidgetsShelf(
                        state = widgetsState,
                        isEditMode = isEditingSpeedDial,
                        onRemoveWidget = onRemoveWidget,
                        onMoveWidget = onMoveWidget,
                        onToggleClockVariant = onToggleClockVariant,
                        onSearchWeatherCities = onSearchWeatherCities,
                        onSelectWeatherCity = onSelectWeatherCity,
                        onRequestWeatherGps = onRequestWeatherGps,
                        onRefreshWeather = onRefreshWeather,
                        onUpdateQuickEvent = onUpdateQuickEvent,
                        onOpenDockUrl = onSubmitQuery,
                        onUpdateDockShortcut = onUpdateDockShortcut
                    )
                }
            }
        }
    }

    if (showWidgetPicker) {
        WidgetPickerBottomSheet(
            activeWidgets = widgetsState.activeWidgets,
            onAddWidget = onAddWidget,
            onRemoveWidget = onRemoveWidget,
            onDismiss = { showWidgetPicker = false }
        )
    }

    if (showAddDialog) {
        SpeedDialEditorDialog(
            title = "Add Speed Dial Shortcut",
            initialTitle = "",
            initialUrl = "https://",
            initialIconKey = "WEB",
            onDismiss = { showAddDialog = false },
            onSave = { name, url, icon ->
                onAddShortcut(name, url, icon)
                showAddDialog = false
            }
        )
    }

    editingShortcut?.let { target ->
        SpeedDialEditorDialog(
            title = "Edit Shortcut",
            initialTitle = target.title,
            initialUrl = target.url,
            initialIconKey = target.iconKey,
            onDismiss = { editingShortcut = null },
            onSave = { name, url, icon ->
                onUpdateShortcut(target, name, url, icon)
                editingShortcut = null
            }
        )
    }
}

@Composable
internal fun HomeWallpaperBackdrop(
    preferences: UserPreferences,
    blurBoost: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    showAtmosphericScrim: Boolean = true
) {
    val wallpaper = WallpaperOption.fromId(preferences.wallpaperId)
    Box(modifier = modifier.fillMaxSize()) {
        when (wallpaper) {
            WallpaperOption.CITY_TWILIGHT -> {
                Image(
                    painter = painterResource(id = R.drawable.img_wallpaper_city_1796185645393),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .adaptiveBackdropBlur(blurBoost)
                )
            }
            WallpaperOption.LIQUID_AURORA -> {
                Image(
                    painter = painterResource(id = R.drawable.img_wallpaper_aurora_1796185646214),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .adaptiveBackdropBlur(blurBoost)
                )
            }
            WallpaperOption.CUSTOM_URI -> {
                if (preferences.customWallpaperUri.isNotBlank()) {
                    AsyncImage(
                        model = preferences.customWallpaperUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .adaptiveBackdropBlur(blurBoost)
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_wallpaper_city_1796185645393),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .adaptiveBackdropBlur(blurBoost)
                    )
                }
            }
            WallpaperOption.OBSIDIAN_MINIMAL -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF171E33), ObsidianBg, Color(0xFF0A0D16))
                            )
                        )
                )
            }
        }

        // Subtle atmospheric dark scrim preserving photographic crispness & high white-text contrast
        if (showAtmosphericScrim) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xFF0A101E).copy(alpha = 0.44f),
                            0.45f to Color(0xFF0C1220).copy(alpha = 0.24f),
                            1f to Color(0xFF090E1A).copy(alpha = 0.56f)
                        )
                    )
            )
        }
    }
}

@Composable
private fun SpeedDialBentoRow(
    item: SpeedDialEntity,
    onClick: () -> Unit
) {
    val textColor = if (LocalGlassStyle.current.isDark) GlassWhite else Color(0xFF0F172A)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .testTag("speed_dial_item_${item.title.lowercase()}")
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SpeedDialIconTile(
            iconKey = item.iconKey,
            fallbackTitle = item.title,
            size = 48.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SpeedDialSingleGlassCard(
    item: SpeedDialEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textColor = if (LocalGlassStyle.current.isDark) GlassWhite else Color(0xFF0F172A)
    LiquidGlassSurface(
        modifier = modifier
            .testTag("speed_dial_card_${item.title.lowercase()}")
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        tone = GlassTone.FROSTED_LIGHT,
        elevation = 12.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpeedDialIconTile(
                iconKey = item.iconKey,
                fallbackTitle = item.title,
                size = 46.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                ),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SpeedDialEditorDialog(
    title: String,
    initialTitle: String,
    initialUrl: String,
    initialIconKey: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialTitle) }
    var url by remember { mutableStateOf(initialUrl) }
    var iconKey by remember { mutableStateOf(initialIconKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Label (e.g. ETH, GitHub)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Website URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = iconKey,
                    onValueChange = { iconKey = it },
                    label = { Text("Badge Style (ETH, UNISWAP, BTC, SOL, WEB)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (url.isNotBlank()) onSave(name, url, iconKey) },
                modifier = Modifier.testTag("speed_dial_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
