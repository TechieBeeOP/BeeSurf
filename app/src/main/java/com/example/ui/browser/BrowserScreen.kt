package com.example.ui.browser

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.BookmarkEntity
import com.example.data.db.ExtensionEntity
import com.example.data.db.HistoryEntity
import com.example.data.db.TabEntity
import com.example.data.prefs.UserPreferences
import com.example.engine.PendingExternalAppPrompt
import com.example.engine.PopupWebViewState
import com.example.engine.TabRenderState
import com.example.engine.UrlResolver
import com.example.engine.WebLongPressTarget
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.glass.adaptiveBackdropBlur
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalHazeState
import com.example.ui.theme.StatusSecureGreen
import com.example.ui.theme.StatusWarningAmber
import dev.chrisbanes.haze.hazeSource

/**
 * Full-bleed edge-to-edge BeeSurf Browser Screen:
 * - Live WebView fills 100% of the screen from status bar to gesture bar with ZERO dark bottom cutout.
 * - Top floating Liquid Glass address bar sits over a 100% transparent backdrop so scrolling webpages
 *   flow continuously underneath both the top floating bar and the bottom floating navigation bar.
 * - Automatically adapts glass pill contrast when viewing bright white sites vs dark websites.
 */
@Composable
fun BrowserScreen(
    activeTab: TabEntity?,
    renderState: TabRenderState?,
    preferences: UserPreferences,
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntity>,
    pinnedExtensions: List<ExtensionEntity>,
    detectedMediaCount: Int,
    activePopupWebView: PopupWebViewState? = null,
    onClosePopupWebView: () -> Unit = {},
    isBlurredOverlayActive: Boolean,
    isChromeVisible: Boolean,
    shouldFocusAddressBar: Boolean,
    longPressTarget: WebLongPressTarget?,
    pendingExternalAppPrompt: PendingExternalAppPrompt?,
    onConsumeAddressFocus: () -> Unit,
    onVisibleBarInsetsChanged: (topDp: Int, bottomDp: Int) -> Unit,
    getTabWebView: (tabId: String, isPrivate: Boolean, initialUrl: String?) -> View,
    onOpenProfile: () -> Unit,
    onOpenSiteSecurity: () -> Unit,
    onOpenVideoGrabber: () -> Unit,
    onToggleBookmark: () -> Unit,
    onNavigateUrl: (String) -> Unit,
    onSwipeTab: (Int) -> Unit = {},
    onReloadOrStop: () -> Unit,
    onOpenExtensions: () -> Unit,
    onDismissLongPress: () -> Unit,
    onLongPressOpenInApp: (String) -> Unit,
    onLongPressOpenNewTab: (String) -> Unit,
    onLongPressOpenBackgroundTab: (String) -> Unit,
    onLongPressOpenIncognitoTab: (String) -> Unit,
    onLongPressCopyText: (String, String) -> Unit,
    onLongPressSaveImage: (String) -> Unit,
    onConfirmExternalApp: () -> Unit,
    onStayInBrowserForExternalApp: () -> Unit,
    onDismissExternalAppPrompt: () -> Unit,
    modifier: Modifier = Modifier
) {
    val baseGlassStyle = LocalGlassStyle.current
    val hazeState = LocalHazeState.current
    // Adapt glass pill legibility to the live rendered webpage luminance while keeping backdrops clean
    val adaptiveGlassStyle = remember(baseGlassStyle, renderState?.isPageLight) {
        when (renderState?.isPageLight) {
            true -> baseGlassStyle.copy(isDark = false)
            false -> baseGlassStyle.copy(isDark = true)
            null -> baseGlassStyle
        }
    }

    val currentUrl = renderState?.url?.ifBlank { activeTab?.url.orEmpty() }.orEmpty()
    val displayHost = remember(currentUrl) {
        UrlResolver.extractDisplayHost(currentUrl).ifBlank { "Search or enter URL" }
    }
    val isBookmarked = remember(bookmarks, currentUrl) {
        currentUrl.isNotBlank() && bookmarks.any { it.url == currentUrl }
    }

    var isEditingUrl by remember { mutableStateOf(false) }
    var draftUrlValue by remember(currentUrl) {
        mutableStateOf(TextFieldValue(text = currentUrl, selection = TextRange(currentUrl.length, 0)))
    }
    var previewUrl by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val stopEditing: () -> Unit = {
        isEditingUrl = false
        keyboard?.hide()
        focusManager.clearFocus()
    }
    // Leave edit mode when the tab changes or a menu opens
    LaunchedEffect(activeTab?.id, isBlurredOverlayActive) {
        if (isEditingUrl) stopEditing()
    }
    // ...and when the user closes the keyboard
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var imeWasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible, isEditingUrl) {
        if (!isEditingUrl) imeWasVisible = false
        else if (imeVisible) imeWasVisible = true
        else if (imeWasVisible) stopEditing()
    }
    BackHandler(enabled = isEditingUrl) { stopEditing() }
    val swipeTab by rememberUpdatedState(onSwipeTab)

    // Keep the top frosted-glass address bar visible while scrolling down so the webpage
    // scrolls cleanly behind it; start content right below it when chrome is expanded/at top.
    val topBarVisible = true
    val statusBarHeightDp = with(LocalDensity.current) {
        WindowInsets.statusBars.getTop(this).toDp().value.toInt()
    }
    // Keep top inset stable so scrolling never resizes the web viewport or causes jump/stick loops;
    // the floating bottom bar overlays cleanly and slides away smoothly without relayout jitter.
    val compactStatusTopDp = statusBarHeightDp.coerceAtLeast(24) + 2
    val effectiveTopInsetDp = compactStatusTopDp + (if (pinnedExtensions.isNotEmpty() && !isEditingUrl) 76 else 44)
    val effectiveBottomInsetDp = 0

    LaunchedEffect(activeTab?.id, effectiveTopInsetDp, effectiveBottomInsetDp) {
        onVisibleBarInsetsChanged(effectiveTopInsetDp, effectiveBottomInsetDp)
    }

    LaunchedEffect(shouldFocusAddressBar) {
        if (shouldFocusAddressBar) {
            draftUrlValue = TextFieldValue(
                text = currentUrl,
                selection = TextRange(currentUrl.length, 0)
            )
            isEditingUrl = true
            onConsumeAddressFocus()
        }
    }

    LaunchedEffect(isEditingUrl) {
        if (isEditingUrl) {
            // Select the whole address so one key press replaces or deletes it
            draftUrlValue = draftUrlValue.copy(selection = TextRange(draftUrlValue.text.length, 0))
            runCatching { focusRequester.requestFocus() }
        }
    }

    val draftText = draftUrlValue.text
    val suggestions = remember(draftText, isEditingUrl, bookmarks, history) {
        if (!isEditingUrl || draftText.isBlank()) emptyList()
        else {
            val q = draftText.trim().lowercase()
            val bm = bookmarks.filter { it.title.lowercase().contains(q) || it.url.lowercase().contains(q) }
                .map { it.title to it.url }
            val hi = history.filter { it.title.lowercase().contains(q) || it.url.lowercase().contains(q) }
                .map { it.title to it.url }
            (bm + hi).distinctBy { it.second }.take(5)
        }
    }

    val containerBg = remember(renderState?.pageBackgroundColorArgb, baseGlassStyle.isDark) {
        renderState?.pageBackgroundColorArgb?.let { Color(it) }
            ?: if (baseGlassStyle.isDark) Color(0xFF121622) else Color(0xFFF6F8FC)
    }

    val isGlassyNow = com.example.ui.theme.LocalGlassStyle.current.isGlassyUi
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (isGlassyNow || activeTab == null) Modifier.background(containerBg)
                else Modifier
            )
    ) {
        // Layer 1: Safe-Area Live Web Content Viewport acting as real-time Haze backdrop source
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (com.example.ui.theme.LocalGlassStyle.current.isGlassyUi && hazeState != null) Modifier.hazeSource(hazeState) else Modifier)
        ) {
            if (activeTab != null) {
                key(activeTab.id) {
                    AndroidView(
                        factory = {
                            val v = getTabWebView(activeTab.id, activeTab.isPrivate, activeTab.url)
                            (v.parent as? ViewGroup)?.removeView(v)
                            v
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("browser_web_viewport")
                    )
                }
            }
        }

        if (isEditingUrl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { stopEditing() } }
            )
        }

        // Layer 2: Floating Auto-Hiding Top Liquid Glass Chrome (Infinity Scroll)
        CompositionLocalProvider(LocalGlassStyle provides adaptiveGlassStyle) {
            val chromeIsDark = adaptiveGlassStyle.isDark
            AnimatedVisibility(
                visible = topBarVisible,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(180)),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = compactStatusTopDp.dp, bottom = 2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 1DM-style Floating Video Grabber Trigger with Live Crimson Count Badge
                    if (!isEditingUrl) {
                        val badgeScale by animateFloatAsState(
                            targetValue = if (detectedMediaCount > 0) 1f else 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "grabber_badge_scale"
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("browser_video_grabber_badge"),
                            contentAlignment = Alignment.Center
                        ) {
                            LiquidGlassSurface(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable(role = Role.Button, onClick = onOpenVideoGrabber),
                                shape = CircleShape,
                                tone = GlassTone.FROSTED_DARK,
                                solidSurfaceAlpha = if (chromeIsDark) 0.78f else 0.82f,
                                elevation = 10.dp,
                                borderWidth = 1.15.dp
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.DOWNLOADS,
                                        tint = when {
                                            detectedMediaCount > 0 -> if (chromeIsDark) GlassWhite else Color(0xFF0F172A)
                                            chromeIsDark -> GlassWhite.copy(alpha = 0.65f)
                                            else -> Color(0xFF475569)
                                        },
                                        contentDescription = stringResource(R.string.cd_video_grabber_badge),
                                        size = 21.dp,
                                        strokeWidth = 1.6.dp
                                    )
                                }
                            }
                            if (detectedMediaCount > 0) {
                                val badgeText = if (detectedMediaCount > 99) "99+" else detectedMediaCount.toString()
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 2.dp, y = (-2).dp)
                                        .scale(badgeScale)
                                        .widthIn(min = 21.dp)
                                        .height(21.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFE53935))
                                        .border(1.2.dp, Color.White.copy(alpha = 0.92f), CircleShape)
                                        .padding(horizontal = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 10.5.sp,
                                            fontFamily = JetBrainsMono
                                        ),
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Floating Crystal-Clear Adaptive Liquid Glass Address Pill
                    LiquidGlassSurface(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                        shape = RoundedCornerShape(19.dp),
                        tone = GlassTone.FROSTED_DARK,
                        solidSurfaceAlpha = if (chromeIsDark) 0.78f else 0.82f,
                        elevation = 10.dp,
                        borderWidth = 1.15.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp)
                                // Swipe left/right on the address bar to switch tabs
                                .pointerInput(isEditingUrl) {
                                    if (!isEditingUrl) {
                                        var total = 0f
                                        detectHorizontalDragGestures(
                                            onDragStart = { total = 0f },
                                            onDragEnd = {
                                                val threshold = 56.dp.toPx()
                                                if (total < -threshold) swipeTab(1)
                                                else if (total > threshold) swipeTab(-1)
                                            },
                                            onHorizontalDrag = { change, amount ->
                                                total += amount
                                                change.consume()
                                            }
                                        )
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // HTTPS Lock / Site Security Trigger
                            IconButton(
                                onClick = onOpenSiteSecurity,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("browser_security_button")
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = if (renderState?.isSecureHttps != false) SolarIconKind.LOCK else SolarIconKind.SHIELD,
                                    tint = if (renderState?.isSecureHttps != false) {
                                        if (chromeIsDark) GlassWhite.copy(alpha = 0.90f) else StatusSecureGreen
                                    } else {
                                        StatusWarningAmber
                                    },
                                    contentDescription = stringResource(R.string.cd_site_security),
                                    size = 18.dp,
                                    strokeWidth = 1.5.dp
                                )
                            }

                            if (isEditingUrl) {
                                BasicTextField(
                                    value = draftUrlValue,
                                    onValueChange = { draftUrlValue = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = JetBrainsMono,
                                        color = if (chromeIsDark) GlassWhite else Color(0xFF0F172A),
                                        fontSize = 14.sp
                                    ),
                                    cursorBrush = SolidColor(adaptiveGlassStyle.accentColor),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            stopEditing()
                                            if (draftUrlValue.text.isNotBlank()) onNavigateUrl(draftUrlValue.text)
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(focusRequester)
                                        .testTag("browser_url_input")
                                )
                                IconButton(
                                    onClick = stopEditing,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.CLOSE,
                                        tint = if (chromeIsDark) GlassWhite.copy(alpha = 0.86f) else Color(0xFF334155),
                                        contentDescription = "Cancel edit",
                                        size = 18.dp,
                                        strokeWidth = 1.5.dp
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .testTag("browser_address_pill")
                                        .clickable(role = Role.Button) {
                                            draftUrlValue = TextFieldValue(
                                                text = currentUrl,
                                                selection = TextRange(currentUrl.length, 0)
                                            )
                                            isEditingUrl = true
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = displayHost,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 16.sp
                                        ),
                                        color = if (chromeIsDark) GlassWhite.copy(alpha = 0.94f) else Color(0xFF0F172A),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    val blockedCount = renderState?.blockedCountOnPage ?: 0
                                    if (blockedCount > 0) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(adaptiveGlassStyle.accentColor.copy(alpha = if (chromeIsDark) 0.24f else 0.16f))
                                                .padding(horizontal = 5.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            SolarLineDuotoneIcon(
                                                kind = SolarIconKind.SHIELD,
                                                tint = adaptiveGlassStyle.accentColor,
                                                contentDescription = null,
                                                size = 12.dp,
                                                strokeWidth = 1.4.dp
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = blockedCount.toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = adaptiveGlassStyle.accentColor
                                            )
                                        }
                                    }
                                }

                                // Quick Bookmark toggle
                                IconButton(
                                    onClick = onToggleBookmark,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("browser_bookmark_button")
                                ) {
                                    SolarLineDuotoneIcon(
                                        kind = if (isBookmarked) SolarIconKind.BOOKMARK_ACTIVE else SolarIconKind.BOOKMARKS,
                                        tint = if (isBookmarked) adaptiveGlassStyle.accentColor else (if (chromeIsDark) GlassWhite.copy(alpha = 0.80f) else Color(0xFF334155)),
                                        contentDescription = "Bookmark page",
                                        size = 18.dp,
                                        strokeWidth = 1.5.dp
                                    )
                                }

                                // Refresh / Stop button
                                IconButton(
                                    onClick = onReloadOrStop,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("browser_refresh_button")
                                ) {
                                    SolarLineDuotoneIcon(
                                        kind = if (renderState?.isLoading == true) SolarIconKind.CLOSE else SolarIconKind.REFRESH,
                                        tint = if (chromeIsDark) GlassWhite.copy(alpha = 0.92f) else Color(0xFF0F172A),
                                        contentDescription = if (renderState?.isLoading == true) {
                                            stringResource(R.string.cd_stop_loading)
                                        } else {
                                            stringResource(R.string.cd_refresh_page)
                                        },
                                        size = 20.dp,
                                        strokeWidth = 1.5.dp
                                    )
                                }
                            }
                        }
                    }


                    // Floating Circular Profile Avatar (or Private Mode indicator)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .border(
                                width = 1.4.dp,
                                color = when {
                                    activeTab?.isPrivate == true -> Color(0xFFA78BFA)
                                    chromeIsDark -> GlassWhite.copy(alpha = 0.62f)
                                    else -> Color(0xFF0F172A).copy(alpha = 0.20f)
                                },
                                shape = CircleShape
                            )
                            .testTag("browser_profile_avatar")
                            .clickable(role = Role.Button, onClick = onOpenProfile),
                        contentAlignment = Alignment.Center
                    ) {
                        if (activeTab?.isPrivate == true) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF2D225A).copy(alpha = 0.85f)),
                                contentAlignment = Alignment.Center
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.PRIVATE_TAB,
                                    tint = Color(0xFFDDD6FE),
                                    contentDescription = "Private browsing active",
                                    size = 22.dp,
                                    strokeWidth = 1.5.dp
                                )
                            }
                        } else if (preferences.profileAvatarUri.isNotBlank()) {
                            AsyncImage(
                                model = preferences.profileAvatarUri,
                                contentDescription = stringResource(R.string.cd_profile_avatar),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_default_avatar_1796185646792),
                                contentDescription = stringResource(R.string.cd_profile_avatar),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                }

                // Floating slim progress bar directly beneath the glass address bar
                AnimatedVisibility(
                    visible = renderState?.isLoading == true,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    LinearProgressIndicator(
                        progress = { ((renderState?.progress ?: 15) / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 5.dp, start = 62.dp, end = 6.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = adaptiveGlassStyle.accentColor,
                        trackColor = Color.Transparent
                    )
                }

                // Pinned Extension Toolbar Integration (floating glass pills)
                if (pinnedExtensions.isNotEmpty() && !isEditingUrl) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(pinnedExtensions, key = { it.id }) { ext ->
                            LiquidGlassSurface(
                                modifier = Modifier.clickable(onClick = onOpenExtensions),
                                shape = RoundedCornerShape(12.dp),
                                tone = GlassTone.FROSTED_DARK,
                                elevation = 4.dp,
                                borderWidth = 0.9.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.EXTENSIONS,
                                        tint = adaptiveGlassStyle.accentColor,
                                        contentDescription = ext.name,
                                        size = 14.dp,
                                        strokeWidth = 1.4.dp
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = ext.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (chromeIsDark) GlassWhite else Color(0xFF0F172A),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            // Autocomplete suggestions dropdown while editing address bar
            if (suggestions.isNotEmpty()) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 66.dp, start = 16.dp, end = 16.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    tone = GlassTone.OBSIDIAN_PANEL,
                    elevation = 16.dp
                ) {
                    LazyColumn(modifier = Modifier.padding(vertical = 6.dp)) {
                        items(suggestions, key = { (title, url) -> "$title:$url" }) { (title, url) ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        stopEditing()
                                        onNavigateUrl(url)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (chromeIsDark) GlassWhite else Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = url,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (chromeIsDark) GlassWhite.copy(alpha = 0.68f) else Color(0xFF475569),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Layer 3: Floating Popup WebView Modal for reCAPTCHA, Cloudflare Turnstile & OAuth windows
        if (activePopupWebView != null) {
            BackHandler(onBack = onClosePopupWebView)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .height(540.dp)
                        .testTag("browser_popup_webview_modal"),
                    shape = RoundedCornerShape(24.dp),
                    tone = GlassTone.OBSIDIAN_PANEL,
                    elevation = 20.dp
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.LOCK,
                                tint = StatusSecureGreen,
                                contentDescription = null,
                                size = 18.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activePopupWebView.title.ifBlank { "Verification" },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (baseGlassStyle.isDark) GlassWhite else Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val popupHost = UrlResolver.extractDisplayHost(activePopupWebView.url)
                                if (popupHost.isNotBlank()) {
                                    Text(
                                        text = popupHost,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = if (baseGlassStyle.isDark) GlassWhite.copy(alpha = 0.68f) else Color(0xFF475569),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onClosePopupWebView,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("browser_popup_close_button")
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.CLOSE,
                                    tint = if (baseGlassStyle.isDark) GlassWhite else Color(0xFF0F172A),
                                    contentDescription = "Close popup window",
                                    size = 20.dp
                                )
                            }
                        }

                        key(activePopupWebView.id) {
                            AndroidView(
                                factory = {
                                    val v = activePopupWebView.webView
                                    (v.parent as? ViewGroup)?.removeView(v)
                                    v
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                            )
                        }
                    }
                }
            }
        }

        // Layer 4: Clean Frosted Long-Press Context Menu for Links & Images
        longPressTarget?.let { target ->
            WebLongPressContextDialog(
                target = target,
                onPreview = { url -> previewUrl = url },
                onOpenInApp = onLongPressOpenInApp,
                onOpenInNewTab = onLongPressOpenNewTab,
                onOpenInBackgroundTab = onLongPressOpenBackgroundTab,
                onOpenInIncognitoTab = onLongPressOpenIncognitoTab,
                onCopyLinkText = { text -> onLongPressCopyText("Link text copied", text) },
                onCopyLink = { url -> onLongPressCopyText("Link copied", url) },
                onSaveImage = onLongPressSaveImage,
                onDismiss = onDismissLongPress
            )
        }

        // Layer 5: Floating Dismissible Link Preview Mini-WebView Sheet
        previewUrl?.let { url ->
            LinkPreviewBottomSheet(
                url = url,
                onOpenInNewTab = onLongPressOpenNewTab,
                onDismiss = { previewUrl = null }
            )
        }

        // Layer 6: Quick Confirmation Prompt for Installed Native External App Links
        pendingExternalAppPrompt?.let { prompt ->
            ExternalAppConfirmDialog(
                prompt = prompt,
                onConfirmOpenApp = onConfirmExternalApp,
                onStayInBrowser = onStayInBrowserForExternalApp,
                onDismiss = onDismissExternalAppPrompt
            )
        }
    }
}
