package com.example.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.glass.IridescentCenterOrb
import com.example.ui.glass.SolarBoldDuotoneIcon
import com.example.ui.glass.SolarIconKind
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalHazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

private enum class NavPillSlot {
    HOME,
    SEARCH,
    TABS,
    APPS
}

/**
 * Floating Liquid Glass bottom navigation capsule matching Reference Images 1, 2, and 3.
 * Features a balanced medium height (64dp) with symmetrical top/bottom inner padding (5dp),
 * a subtle floating gap above the system navigation inset, and a smooth spring-animated
 * gliding Liquid Glass pill indicator that slides to the tapped navigation slot.
 *
 * Dynamically switches between:
 *  - NORMAL MODE: Home | Search | Center Orb | Tabs | Apps
 *  - ACTION MENU MODE: Back | Forward | Center Orb | Tabs | Home
 */
@Composable
fun BottomGlassNavBar(
    isActionMenuOpen: Boolean,
    isHomeActive: Boolean,
    isTabsActive: Boolean,
    isAppsActive: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    tabCount: Int,
    onHomeClick: () -> Unit,
    onSearchClick: () -> Unit,
    onCenterOrbClick: () -> Unit,
    onTabsClick: () -> Unit,
    onAppsClick: () -> Unit,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSearchActive: Boolean = false,
    isCollapsed: Boolean = false
) {
    val glassStyle = LocalGlassStyle.current
    val hazeState = LocalHazeState.current
    val isDark = glassStyle.isDark

    // Icon & label palette: dark mode unchanged, light mode now white for readability over the glass
    // Dark mode keeps the light glyphs; light mode uses dark glyphs so they stay visible on white pages
    val activeIconColor = if (isDark) Color(0xFFFFFFFF) else Color(0xFF0F172A)
    val inactiveIconColor = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155)
    val activeLabelColor = if (isDark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val inactiveLabelColor = if (isDark) Color(0xFFF1F5F9).copy(alpha = 0.82f) else Color(0xFF334155)

    // Dual-theme balanced semi-frosted ("half-blur") glass capsule:
    // Keeps a subtle hint of the page colors underneath while keeping icons/labels crisp.
    val navSlider = ((glassStyle.translucency.coerceIn(0.05f, 0.85f) - 0.05f) / 0.80f).coerceIn(0f, 1f)
    val isGlassy = glassStyle.isGlassyUi
    val navAlpha = if (isGlassy) {
        if (isDark) (0.26f + 0.30f * navSlider) else (0.34f + 0.30f * navSlider)
    } else {
        if (isDark) (0.42f + 0.36f * navSlider) else (0.48f + 0.34f * navSlider)
    }
    val navFallbackAlpha = (navAlpha + 0.14f).coerceAtMost(0.92f)
    val navBlurDp = if (isGlassy) glassStyle.blurRadiusDp.coerceIn(16f, 22f).dp else 0.dp
    val navTint = if (isDark) Color(0xFF141824).copy(alpha = navAlpha) else Color(0xFFFFFFFF).copy(alpha = navAlpha)
    val navFallback = if (isDark) Color(0xFF141824).copy(alpha = navFallbackAlpha) else Color(0xFFFFFFFF).copy(alpha = navFallbackAlpha)
    val navBorder = if (isDark) Color.White.copy(alpha = if (isGlassy) glassStyle.reflection.coerceIn(0.42f, 0.72f) else glassStyle.reflection.coerceIn(0.24f, 0.55f)) else Color(0xFF0F172A).copy(alpha = (glassStyle.reflection * 0.46f).coerceIn(0.12f, 0.30f))
    val navCapsuleShape = RoundedCornerShape(33.dp)
    val navHazeStyle = remember(navTint, navFallback, navBlurDp, isDark) {
        HazeStyle(
            backgroundColor = if (isDark) Color(0xFF0F172A) else Color(0xFFFFFFFF),
            tints = listOf(HazeTint(navTint)),
            blurRadius = navBlurDp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(navFallback)
        )
    }

    // Tracks the currently illuminated gliding pill slot and remembers the last slot for smooth fade/slide transitions
    var activePillSlot by remember {
        mutableStateOf<NavPillSlot?>(
            when {
                isAppsActive -> NavPillSlot.APPS
                isTabsActive -> NavPillSlot.TABS
                isSearchActive -> NavPillSlot.SEARCH
                isHomeActive -> NavPillSlot.HOME
                else -> null
            }
        )
    }
    var lastAnchorSlot by remember { mutableStateOf(activePillSlot ?: NavPillSlot.HOME) }

    // Synchronize the gliding pill with screen & drawer state changes
    LaunchedEffect(isHomeActive, isTabsActive, isAppsActive, isActionMenuOpen) {
        val syncedSlot = when {
            isActionMenuOpen -> null
            isAppsActive -> NavPillSlot.APPS
            isTabsActive -> NavPillSlot.TABS
            isHomeActive -> NavPillSlot.HOME
            else -> null
        }
        activePillSlot = syncedSlot
        if (syncedSlot != null) {
            lastAnchorSlot = syncedSlot
        }
    }

    LaunchedEffect(isSearchActive) {
        if (isSearchActive && !isActionMenuOpen) {
            activePillSlot = NavPillSlot.SEARCH
            lastAnchorSlot = NavPillSlot.SEARCH
        }
    }

    val visiblePillSlot = if (isActionMenuOpen) null else activePillSlot

    AnimatedVisibility(
        visible = !isCollapsed,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(180)),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(160)),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(navCapsuleShape)
                    .then(
                        if (hazeState != null) {
                            Modifier.then(if (isGlassy) Modifier.hazeEffect(state = hazeState, style = navHazeStyle) else Modifier.background(navTint))
                        } else {
                            Modifier.background(navFallback)
                        }
                    )
                    .border(width = 1.dp, color = navBorder, shape = navCapsuleShape)
            ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                val slotUnitWidth = maxWidth / 5.1f
                val pillWidth = (slotUnitWidth - 2.dp).coerceAtLeast(52.dp)
                val pillHeight = maxHeight // 54.dp -> exact 5.dp top and 5.dp bottom inside 64.dp capsule
                val pillShape = RoundedCornerShape(pillHeight / 2)

                val targetSlotCenterX = when (visiblePillSlot ?: lastAnchorSlot) {
                    NavPillSlot.HOME -> slotUnitWidth * 0.5f
                    NavPillSlot.SEARCH -> slotUnitWidth * 1.5f
                    NavPillSlot.TABS -> slotUnitWidth * 3.6f
                    NavPillSlot.APPS -> slotUnitWidth * 4.6f
                }
                val targetOffsetX = (targetSlotCenterX - pillWidth / 2f)
                    .coerceIn(0.dp, (maxWidth - pillWidth).coerceAtLeast(0.dp))

                val animatedOffsetX by animateDpAsState(
                    targetValue = targetOffsetX,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "gliding_glass_pill_offset_x"
                )
                val animatedPillAlpha by animateFloatAsState(
                    targetValue = if (visiblePillSlot != null) 1f else 0f,
                    animationSpec = tween(durationMillis = 180),
                    label = "gliding_glass_pill_alpha"
                )

                // Layer 1: Smooth gliding matte frosted active pill behind the navigation slots
                if (animatedPillAlpha > 0.01f) {
                    val pillFillColor = if (glassStyle.isDark) {
                        Color.White.copy(alpha = 0.16f)
                    } else {
                        Color(0xFF0F172A).copy(alpha = 0.10f)
                    }
                    val pillBorderColor = if (glassStyle.isDark) {
                        Color.White.copy(alpha = (glassStyle.reflection * 0.95f).coerceIn(0.10f, 0.55f))
                    } else {
                        Color.Black.copy(alpha = 0.08f)
                    }
                    Box(
                        modifier = Modifier
                            .offset(x = animatedOffsetX)
                            .width(pillWidth)
                            .fillMaxHeight()
                            .alpha(animatedPillAlpha)
                            .clip(pillShape)
                            .background(pillFillColor)
                            .border(width = 1.dp, color = pillBorderColor, shape = pillShape)
                            .testTag("nav_gliding_active_pill")
                    )
                }

                // Layer 2: 5-slot navigation items vertically centered with symmetrical top/bottom spacing
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    // Slot 1 & Slot 2 animate smoothly between Normal Mode (Home/Search) and Action Menu Mode (Back/Forward)
                    AnimatedContent(
                        targetState = isActionMenuOpen,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        modifier = Modifier
                            .weight(2f)
                            .fillMaxHeight(),
                        label = "left_nav_slots"
                    ) { menuOpen ->
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (menuOpen) {
                                NavBarActionItem(
                                    icon = SolarIconKind.BACK,
                                    label = stringResource(R.string.nav_back),
                                    isActive = false,
                                    enabled = canGoBack,
                                    activeIconColor = activeIconColor,
                                    inactiveIconColor = inactiveIconColor,
                                    activeLabelColor = activeLabelColor,
                                    inactiveLabelColor = inactiveLabelColor,
                                    onClick = onBackClick,
                                    testTag = "nav_back_button",
                                    modifier = Modifier.weight(1f)
                                )
                                NavBarActionItem(
                                    icon = SolarIconKind.FORWARD,
                                    label = stringResource(R.string.nav_forward),
                                    isActive = false,
                                    enabled = canGoForward,
                                    activeIconColor = activeIconColor,
                                    inactiveIconColor = inactiveIconColor,
                                    activeLabelColor = activeLabelColor,
                                    inactiveLabelColor = inactiveLabelColor,
                                    onClick = onForwardClick,
                                    testTag = "nav_forward_button",
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                NavBarActionItem(
                                    icon = SolarIconKind.HOME,
                                    label = stringResource(R.string.nav_home),
                                    isActive = visiblePillSlot == NavPillSlot.HOME,
                                    activeIconColor = activeIconColor,
                                    inactiveIconColor = inactiveIconColor,
                                    activeLabelColor = activeLabelColor,
                                    inactiveLabelColor = inactiveLabelColor,
                                    onClick = {
                                        activePillSlot = NavPillSlot.HOME
                                        lastAnchorSlot = NavPillSlot.HOME
                                        onHomeClick()
                                    },
                                    testTag = "nav_home_button",
                                    modifier = Modifier.weight(1f)
                                )
                                NavBarActionItem(
                                    icon = SolarIconKind.SEARCH,
                                    label = stringResource(R.string.nav_search),
                                    isActive = visiblePillSlot == NavPillSlot.SEARCH,
                                    activeIconColor = activeIconColor,
                                    inactiveIconColor = inactiveIconColor,
                                    activeLabelColor = activeLabelColor,
                                    inactiveLabelColor = inactiveLabelColor,
                                    onClick = {
                                        activePillSlot = NavPillSlot.SEARCH
                                        lastAnchorSlot = NavPillSlot.SEARCH
                                        onSearchClick()
                                    },
                                    testTag = "nav_search_button",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Slot 3: Glowing Center Action Orb
                    Box(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        IridescentCenterOrb(
                            isHomeVariant = isHomeActive && !isActionMenuOpen,
                            isMenuOpen = isActionMenuOpen,
                            onClick = onCenterOrbClick,
                            contentDesc = stringResource(R.string.cd_center_action_menu),
                            size = 48.dp
                        )
                    }

                    // Slot 4 & Slot 5 animate between (Tabs/Apps) and (Tabs/Home)
                    AnimatedContent(
                        targetState = isActionMenuOpen,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        modifier = Modifier
                            .weight(2f)
                            .fillMaxHeight(),
                        label = "right_nav_slots"
                    ) { menuOpen ->
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NavBarTabsItem(
                                tabCount = tabCount,
                                isActive = visiblePillSlot == NavPillSlot.TABS,
                                isDark = isDark,
                                activeIconColor = activeIconColor,
                                inactiveIconColor = inactiveIconColor,
                                activeLabelColor = activeLabelColor,
                                inactiveLabelColor = inactiveLabelColor,
                                onClick = {
                                    activePillSlot = NavPillSlot.TABS
                                    lastAnchorSlot = NavPillSlot.TABS
                                    onTabsClick()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (menuOpen) {
                                NavBarActionItem(
                                    icon = SolarIconKind.HOME,
                                    label = stringResource(R.string.nav_home),
                                    isActive = false,
                                    activeIconColor = activeIconColor,
                                    inactiveIconColor = inactiveIconColor,
                                    activeLabelColor = activeLabelColor,
                                    inactiveLabelColor = inactiveLabelColor,
                                    onClick = {
                                        activePillSlot = NavPillSlot.HOME
                                        lastAnchorSlot = NavPillSlot.HOME
                                        onHomeClick()
                                    },
                                    testTag = "nav_menu_home_button",
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                NavBarActionItem(
                                    icon = SolarIconKind.APPS_MENU,
                                    label = stringResource(R.string.nav_apps),
                                    isActive = visiblePillSlot == NavPillSlot.APPS,
                                    activeIconColor = activeIconColor,
                                    inactiveIconColor = inactiveIconColor,
                                    activeLabelColor = activeLabelColor,
                                    inactiveLabelColor = inactiveLabelColor,
                                    onClick = {
                                        activePillSlot = NavPillSlot.APPS
                                        lastAnchorSlot = NavPillSlot.APPS
                                        onAppsClick()
                                    },
                                    testTag = "nav_apps_button",
                                    modifier = Modifier.weight(1f)
                                )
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
private fun NavBarActionItem(
    icon: SolarIconKind,
    label: String,
    isActive: Boolean,
    activeIconColor: Color,
    inactiveIconColor: Color,
    activeLabelColor: Color,
    inactiveLabelColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val contentAlpha = if (enabled) 1f else 0.36f
    val iconTint = (if (isActive) activeIconColor else inactiveIconColor).copy(alpha = contentAlpha)
    val labelTint = (if (isActive) activeLabelColor else inactiveLabelColor).copy(alpha = contentAlpha)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(27.dp))
            .testTag(testTag)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            SolarBoldDuotoneIcon(
                kind = icon,
                tint = iconTint,
                contentDescription = label,
                size = 26.dp
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = labelTint,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun NavBarTabsItem(
    tabCount: Int,
    isActive: Boolean,
    isDark: Boolean,
    activeIconColor: Color,
    inactiveIconColor: Color,
    activeLabelColor: Color,
    inactiveLabelColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconTint = if (isActive) activeIconColor else inactiveIconColor
    val labelTint = if (isActive) activeLabelColor else inactiveLabelColor
    val badgeBg = if (isDark) Color(0xFF334155) else Color(0xFF0F172A)
    val badgeBorder = if (isDark) GlassWhite.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.85f)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(27.dp))
            .testTag("nav_tabs_button")
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                SolarBoldDuotoneIcon(
                    kind = SolarIconKind.TABS,
                    tint = iconTint,
                    contentDescription = stringResource(R.string.nav_tabs),
                    size = 26.dp
                )
                if (tabCount > 0) {
                    Box(
                        modifier = Modifier
                            .offset(x = 6.dp, y = (-3).dp)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(badgeBg)
                            .border(0.8.dp, badgeBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (tabCount > 99) "99" else tabCount.toString(),
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 10.sp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = stringResource(R.string.nav_tabs),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = labelTint,
                maxLines = 1
            )
        }
    }
}
