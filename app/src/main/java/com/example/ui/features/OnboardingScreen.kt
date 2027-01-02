package com.example.ui.features

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon

private val LightTextPrimary = Color(0xFF0F172A)
private val LightTextSecondary = Color(0xFF475569)
private val AccentBlue = Color(0xFF2563EB)
private val AccentIndigo = Color(0xFF4F46E5)
private val AccentTeal = Color(0xFF0D9488)
private val AccentAmber = Color(0xFFD97706)
private val TrackLight = Color(0x1F0F172A)

@Composable
fun OnboardingScreen(
    adBlockerEnabled: Boolean,
    onSetAdBlockerEnabled: (Boolean) -> Unit,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    var currentPage by remember { mutableIntStateOf(0) }
    val totalPages = 5
    val pageLabels = remember {
        listOf(
            "1 of 5 · Welcome",
            "2 of 5 · Liquid Glass",
            "3 of 5 · Privacy",
            "4 of 5 · Downloads",
            "5 of 5 · Web3 & More"
        )
    }

    var previewBlur by remember { mutableFloatStateOf(20f) }
    var previewOpacity by remember { mutableFloatStateOf(0.68f) }
    var previewReflect by remember { mutableFloatStateOf(0.85f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF2F5FB))
    ) {
        // Soft ambient light gradient backdrop matching approved White theme mockup
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x4238BDF8), Color.Transparent),
                    center = Offset(size.width * 0.14f, size.height * 0.08f),
                    radius = size.width * 0.9f
                ),
                center = Offset(size.width * 0.14f, size.height * 0.08f),
                radius = size.width * 0.9f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x38818CF8), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.22f),
                    radius = size.width * 0.85f
                ),
                center = Offset(size.width * 0.88f, size.height * 0.22f),
                radius = size.width * 0.85f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x2E2DD4BF), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.95f),
                    radius = size.width * 0.78f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.95f),
                radius = size.width * 0.78f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 18.dp)
        ) {
            // Segmented Progress Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(totalPages) { idx ->
                    val filled = idx <= currentPage
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (filled) {
                                    Brush.horizontalGradient(listOf(Color(0xFF38BDF8), AccentIndigo))
                                } else {
                                    Brush.horizontalGradient(listOf(TrackLight, TrackLight))
                                }
                            )
                            .clickable { currentPage = idx }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Step label + Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = pageLabels[currentPage].uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = LightTextSecondary
                )
                if (currentPage < totalPages - 1) {
                    TextButton(onClick = { currentPage = totalPages - 1 }) {
                        Text("Skip", color = LightTextSecondary, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Spacer(modifier = Modifier.height(36.dp))
                }
            }

            // Animated Page Body
            AnimatedContent(
                targetState = currentPage,
                transitionSpec = {
                    val forward = targetState > initialState
                    (fadeIn(tween(260)) + slideInHorizontally(tween(300)) { w ->
                        if (forward) w / 4 else -w / 4
                    }) togetherWith (fadeOut(tween(220)) + slideOutHorizontally(tween(260)) { w ->
                        if (forward) -w / 4 else w / 4
                    })
                },
                modifier = Modifier.weight(1f),
                label = "onboarding_pages"
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center
                ) {
                    when (page) {
                        0 -> WelcomePage()
                        1 -> LiquidGlassPage(
                            blurValue = previewBlur,
                            opacityValue = previewOpacity,
                            reflectValue = previewReflect,
                            onBlurChange = { previewBlur = it },
                            onOpacityChange = { previewOpacity = it },
                            onReflectChange = { previewReflect = it }
                        )
                        2 -> PrivacyPage(
                            adBlockerEnabled = adBlockerEnabled,
                            onSetAdBlockerEnabled = onSetAdBlockerEnabled
                        )
                        3 -> DownloadsPage()
                        4 -> Web3AndExtensionsPage()
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Bottom Navigation Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentPage > 0) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.72f))
                            .border(1.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(16.dp))
                            .clickable { currentPage -= 1 },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("←", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LightTextPrimary)
                    }
                }

                Button(
                    onClick = {
                        if (currentPage < totalPages - 1) {
                            currentPage += 1
                        } else {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                val rm = context.getSystemService(RoleManager::class.java)
                                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER) &&
                                    !rm.isRoleHeld(RoleManager.ROLE_BROWSER)
                                ) {
                                    runCatching {
                                        context.startActivity(rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                                    }
                                } else {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                                    }
                                }
                            } else {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                                }
                            }
                            onComplete()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (currentPage < totalPages - 1) "Continue" else "Make BeeSurf Default",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (currentPage == totalPages - 1) {
                TextButton(
                    onClick = onComplete,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Maybe Later", color = LightTextSecondary, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun GlassCard(
    modifier: Modifier = Modifier,
    alpha: Float = 0.68f,
    borderAlpha: Float = 0.88f,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = alpha.coerceIn(0.45f, 0.96f)))
            .border(1.dp, Color.White.copy(alpha = borderAlpha.coerceIn(0.4f, 1f)), RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        content()
    }
}

@Composable
private fun FeatureRow(
    icon: SolarIconKind,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            SolarLineDuotoneIcon(
                kind = icon,
                tint = iconTint,
                contentDescription = title,
                size = 20.dp
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = LightTextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                color = LightTextSecondary
            )
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
private fun WelcomePage() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(92.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White.copy(alpha = 0.72f))
                .border(1.dp, Color.White.copy(alpha = 0.95f), RoundedCornerShape(26.dp))
                .padding(5.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_beesurf_launcher_logo),
                contentDescription = "BeeSurf Logo",
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(21.dp)),
                contentScale = ContentScale.Crop
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Welcome to BeeSurf",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = LightTextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "A fast Gecko-powered Android browser with Liquid Glass design, built-in privacy, media tools, and Web3 support.",
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
            color = LightTextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OverviewMiniCard("Liquid Glass UI", "4 themes & live optics", Modifier.weight(1f))
            OverviewMiniCard("Privacy Shield", "Ad-block, DoH & Vault", Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OverviewMiniCard("Pro Downloader", "HLS sniffer & subfolders", Modifier.weight(1f))
            OverviewMiniCard("Web3 & Add-ons", "Extensions & popup wallet", Modifier.weight(1f))
        }
    }
}

@Composable
private fun OverviewMiniCard(title: String, subtitle: String, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier) {
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = LightTextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = LightTextSecondary
            )
        }
    }
}

@Composable
private fun LiquidGlassPage(
    blurValue: Float,
    opacityValue: Float,
    reflectValue: Float,
    onBlurChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onReflectChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Liquid Glass UI",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = LightTextPrimary
        )
        Text(
            text = "Choose from four balanced themes—Dark Obsidian, Light Frost, Glassy Dark, and Glassy Light—and tune blur, translucency, and reflection.",
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
            color = LightTextSecondary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThemeChip("Dark Obsidian", Color(0xFF0F172A), Modifier.weight(1f))
            ThemeChip("Light Frost", Color(0xFFF1F5F9), Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThemeChip("Glassy Dark", Color(0xFF3730A3), Modifier.weight(1f))
            ThemeChip("Glassy Light", Color(0xFFBAE6FD), Modifier.weight(1f))
        }

        GlassCard(alpha = opacityValue, borderAlpha = reflectValue) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FeatureRow(
                    icon = SolarIconKind.SETTINGS,
                    iconTint = AccentBlue,
                    iconBg = AccentBlue.copy(alpha = 0.12f),
                    title = "Live Glass Controls",
                    subtitle = "Preview how cards adapt right here."
                )
                Spacer(modifier = Modifier.height(4.dp))
                SliderLabel("Blur", "${blurValue.toInt()} dp")
                Slider(
                    value = blurValue,
                    onValueChange = onBlurChange,
                    valueRange = 4f..30f,
                    colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue)
                )
                SliderLabel("Translucency", "${(opacityValue * 100).toInt()}%")
                Slider(
                    value = opacityValue,
                    onValueChange = onOpacityChange,
                    valueRange = 0.45f..0.95f,
                    colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue)
                )
                SliderLabel("Reflection", "${(reflectValue * 100).toInt()}%")
                Slider(
                    value = reflectValue,
                    onValueChange = onReflectChange,
                    valueRange = 0.4f..1f,
                    colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue)
                )
            }
        }
    }
}

@Composable
private fun ThemeChip(name: String, swatch: Color, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(1.dp, Color(0x330F172A), CircleShape)
            )
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = LightTextPrimary
            )
        }
    }
}

@Composable
private fun SliderLabel(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LightTextSecondary)
        Text(value, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = LightTextPrimary)
    }
}

@Composable
private fun PrivacyPage(
    adBlockerEnabled: Boolean,
    onSetAdBlockerEnabled: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Privacy & Security",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = LightTextPrimary
        )
        Text(
            text = "Browse cleanly with automatic tracker blocking, encrypted DNS, and secure local backup.",
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
            color = LightTextSecondary
        )

        GlassCard {
            FeatureRow(
                icon = SolarIconKind.SHIELD,
                iconTint = AccentTeal,
                iconBg = AccentTeal.copy(alpha = 0.14f),
                title = "Block Ads & Trackers",
                subtitle = if (adBlockerEnabled) "Enabled across all tabs" else "Paused — tap to enable",
                trailing = {
                    Switch(
                        checked = adBlockerEnabled,
                        onCheckedChange = onSetAdBlockerEnabled,
                        colors = SwitchDefaults.colors(checkedTrackColor = AccentTeal)
                    )
                }
            )
        }
        GlassCard {
            FeatureRow(
                icon = SolarIconKind.LOCK,
                iconTint = AccentBlue,
                iconBg = AccentBlue.copy(alpha = 0.12f),
                title = "HTTPS-Only & DoH",
                subtitle = "Upgrades insecure sites and encrypts DNS queries."
            )
        }
        GlassCard {
            FeatureRow(
                icon = SolarIconKind.FOLDER,
                iconTint = AccentIndigo,
                iconBg = AccentIndigo.copy(alpha = 0.12f),
                title = "Encrypted Backup Vault",
                subtitle = "Safely back up tabs, history, bookmarks, and settings."
            )
        }
    }
}

@Composable
private fun DownloadsPage() {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Video Grabber &\nDownloads",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = LightTextPrimary
        )
        Text(
            text = "Capture streaming HLS/MP4 videos and manage every file with rich notifications and tap-to-copy details.",
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
            color = LightTextSecondary
        )

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Video_1080p.mp4",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LightTextPrimary
                    )
                    Text(
                        text = "4.2 MB/s",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = AccentBlue
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(TrackLight)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(Color(0xFF38BDF8), AccentIndigo)))
                    )
                }
                Text(
                    text = "68% · 48.5 / 71.3 MB · ETA 00:05",
                    style = MaterialTheme.typography.bodySmall,
                    color = LightTextSecondary
                )
            }
        }
        GlassCard {
            FeatureRow(
                icon = SolarIconKind.VIDEO,
                iconTint = AccentIndigo,
                iconBg = AccentIndigo.copy(alpha = 0.12f),
                title = "Live HLS / MP4 Sniffer",
                subtitle = "One-tap video detection on supported pages."
            )
        }
        GlassCard {
            FeatureRow(
                icon = SolarIconKind.DOWNLOADS,
                iconTint = AccentTeal,
                iconBg = AccentTeal.copy(alpha = 0.14f),
                title = "Auto Category Subfolders",
                subtitle = "Sorted into Videos, Images, Audio, Docs & Compressed."
            )
        }
    }
}

@Composable
private fun Web3AndExtensionsPage() {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Extensions, AI &\nWeb3 Wallet",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = LightTextPrimary
        )
        Text(
            text = "Full desktop power on mobile—with add-ons, smart sharing, and a floating multi-chain wallet.",
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
            color = LightTextSecondary
        )

        GlassCard {
            FeatureRow(
                icon = SolarIconKind.EXTENSIONS,
                iconTint = AccentIndigo,
                iconBg = AccentIndigo.copy(alpha = 0.12f),
                title = "Gecko Add-ons & Share Sheet",
                subtitle = "Install browser extensions and open shared links directly in BeeSurf."
            )
        }
        GlassCard {
            FeatureRow(
                icon = SolarIconKind.WALLET,
                iconTint = AccentAmber,
                iconBg = AccentAmber.copy(alpha = 0.14f),
                title = "Floating Web3 Wallet Popup",
                subtitle = "Open over any DApp, view live USD balances, and minimize to a draggable bubble."
            )
        }
        GlassCard {
            FeatureRow(
                icon = SolarIconKind.SPARKLE,
                iconTint = AccentTeal,
                iconBg = AccentTeal.copy(alpha = 0.14f),
                title = "Built-in Widgets & AI Tools",
                subtitle = "Speed Dial, clock, media controller, and quick AI actions from one bar."
            )
        }
    }
}
