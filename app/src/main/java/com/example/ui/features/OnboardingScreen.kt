package com.example.ui.features

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon

@Composable
fun OnboardingScreen(
    adBlockerEnabled: Boolean,
    onToggleAdBlocker: (Boolean) -> Unit,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 4

    val bgBrush = Brush.verticalGradient(
        listOf(Color(0xFF0E1320), Color(0xFF151C2E), Color(0xFF0B0F1A))
    )
    val accent = Color(0xFF7C8CFF)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top 4-segment progress bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(totalSteps) { idx ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (idx <= step) accent else Color.White.copy(alpha = 0.16f))
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Main content area
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (step) {
                    0 -> {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(accent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.SHIELD,
                                tint = accent,
                                contentDescription = "Privacy",
                                size = 30.dp
                            )
                        }
                        Text(
                            text = "BeeSurf,\nPrivacy First",
                            color = Color.White,
                            fontSize = 34.sp,
                            lineHeight = 40.sp,
                            fontWeight = FontWeight.Bold
                        )
                        OnboardingFeatureCard(
                            icon = SolarIconKind.SHIELD,
                            title = "Ads & Trackers Blocker",
                            subtitle = "Blocks intrusive ads and trackers automatically while you browse.",
                            tint = Color(0xFF34D399)
                        )
                        OnboardingFeatureCard(
                            icon = SolarIconKind.LOCK,
                            title = "Encrypted Backup Vault",
                            subtitle = "Keep your tabs, history, bookmarks & settings backed up safely.",
                            tint = Color(0xFF60A5FA)
                        )
                        OnboardingFeatureCard(
                            icon = SolarIconKind.SHIELD,
                            title = "HTTPS-Only & DoH",
                            subtitle = "Automatically upgrades insecure connections whenever possible.",
                            tint = Color(0xFFA78BFA)
                        )
                        OnboardingFeatureCard(
                            icon = SolarIconKind.WALLET,
                            title = "Built-in Web3 Wallet",
                            subtitle = "Multi-chain wallet with instant floating popup and minimize bubble.",
                            tint = Color(0xFFFBBF24)
                        )
                    }
                    1 -> {
                        Text(
                            text = "Smart Ad-Blocker",
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Enjoy clean, distraction-free browsing with built-in tracker & ad blocking right out of the box.",
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Block ads & trackers",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = "Recommended for faster pages",
                                    color = Color.White.copy(alpha = 0.6f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Switch(
                                checked = adBlockerEnabled,
                                onCheckedChange = onToggleAdBlocker
                            )
                        }
                    }
                    2 -> {
                        Text(
                            text = "Video Grabber &\nFast Downloader",
                            color = Color.White,
                            fontSize = 30.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Detect HLS/MP4 videos automatically and manage multi-part downloads with live speed, ETA, Pause/Resume & Properties.",
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        OnboardingFeatureCard(
                            icon = SolarIconKind.VIDEO,
                            title = "Live Media Sniffer",
                            subtitle = "One-tap popup detects streaming videos on supported pages.",
                            tint = Color(0xFFFB7185)
                        )
                        OnboardingFeatureCard(
                            icon = SolarIconKind.DOWNLOADS,
                            title = "1DM+-Style Controls",
                            subtitle = "Rich notifications with %, speed, ETA, Pause/Stop & full file Properties.",
                            tint = Color(0xFF38BDF8)
                        )
                    }
                    else -> {
                        Text(
                            text = "Extensions &\nWeb3 Support",
                            color = Color.White,
                            fontSize = 30.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Install desktop add-ons on mobile and use your built-in multi-chain Web3 wallet from anywhere.",
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        OnboardingFeatureCard(
                            icon = SolarIconKind.EXTENSIONS,
                            title = "Gecko Add-ons Ready",
                            subtitle = "Browse & install compatible extensions right inside BeeSurf.",
                            tint = Color(0xFFC084FC)
                        )
                        OnboardingFeatureCard(
                            icon = SolarIconKind.WALLET,
                            title = "Floating Wallet Popup",
                            subtitle = "Open Web3 Wallet over any webpage and minimize to a draggable bubble.",
                            tint = Color(0xFFFBBF24)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Bottom buttons
            if (step < totalSteps - 1) {
                Button(
                    onClick = { step++ },
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(
                        text = "Continue",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        onClick = {
                            runCatching {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    val rm = context.getSystemService(RoleManager::class.java)
                                    if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                                        context.startActivity(rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                                    } else {
                                        context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                                    }
                                } else {
                                    context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                                }
                            }
                            onComplete()
                        },
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text(
                            text = "Make BeeSurf Default",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = onComplete) {
                        Text(
                            text = "Maybe Later",
                            color = Color.White.copy(alpha = 0.72f),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingFeatureCard(
    icon: SolarIconKind,
    title: String,
    subtitle: String,
    tint: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            SolarLineDuotoneIcon(
                kind = icon,
                tint = tint,
                contentDescription = title,
                size = 24.dp
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.66f),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
