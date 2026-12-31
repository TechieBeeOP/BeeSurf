package com.example.ui.features

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.extensions.gecko.GeckoAddonItem
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusSecureGreen

/**
 * Compact Mises-style floating frosted-glass extension list dialog shown over the active webpage.
 * Matches BeeSurf's Liquid Glass / Haze interface. Tapping any extension immediately opens its
 * live popup window (e.g. MetaMask, uBlock Origin, SandVPN).
 */
@Composable
fun ExtensionsQuickPickerDialog(
    addons: List<GeckoAddonItem>,
    isGeckoActive: Boolean,
    onSelectAddon: (GeckoAddonItem) -> Unit,
    onOpenManageScreen: () -> Unit,
    onOpenAmoStore: () -> Unit,
    onDismiss: () -> Unit
) {
    val glassStyle = LocalGlassStyle.current
    val isDark = glassStyle.isDark
    val primaryText = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val secondaryText = if (isDark) Color(0xFFE2E8F0).copy(alpha = 0.72f) else Color(0xFF334155).copy(alpha = 0.78f)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF0F172A).copy(alpha = 0.10f)
    val rowBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.42f)
    val rowBorder = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.65f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .heightIn(max = 520.dp),
            shape = RoundedCornerShape(28.dp),
            tone = GlassTone.FROSTED_DARK,
            elevation = 16.dp,
            borderWidth = 1.2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Extensions",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = primaryText
                        )
                        Text(
                            text = "Tap any add-on to open its popup",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryText
                        )
                    }
                    TextButton(onClick = {
                        onDismiss()
                        onOpenManageScreen()
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = glassStyle.accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Manage", color = glassStyle.accentColor, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = primaryText)
                    }
                }

                HorizontalDivider(color = dividerColor)

                if (!isGeckoActive) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Firefox extensions run on the GeckoView engine.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = secondaryText
                        )
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenManageScreen()
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                        ) {
                            Text("Open Extensions Manager")
                        }
                    }
                } else if (addons.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "No Firefox extensions installed yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = secondaryText
                        )
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenAmoStore()
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                        ) {
                            Text("Get Extensions (AMO)")
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(addons, key = { it.id }) { addon ->
                            val badgeColors = extensionBadgeColors(addon.name, addon.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(rowBg)
                                    .border(1.dp, rowBorder, RoundedCornerShape(18.dp))
                                    .clickable(enabled = addon.isEnabled) {
                                        onDismiss()
                                        onSelectAddon(addon)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(Brush.linearGradient(badgeColors)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = addon.name.trim().take(2).uppercase().ifBlank { "EX" },
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = addon.name,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (addon.isEnabled) primaryText else secondaryText
                                    )
                                    Text(
                                        text = if (addon.isEnabled) "v${addon.version} • Tap to open popup" else "Disabled in Manager",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (addon.isEnabled) StatusSecureGreen else secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (addon.isEnabled) StatusSecureGreen
                                            else secondaryText.copy(alpha = 0.45f)
                                        )
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = dividerColor)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = {
                            onDismiss()
                            onOpenAmoStore()
                        }) {
                            Text(
                                text = "+ Add from AMO Store",
                                color = glassStyle.accentColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(rowBg)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${addons.count { it.isEnabled }} active",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = secondaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun extensionBadgeColors(name: String, id: String): List<Color> {
    val key = "${name.lowercase()} ${id.lowercase()}"
    return when {
        "metamask" in key -> listOf(Color(0xFFF6851B), Color(0xFFE2761B))
        "ublock" in key -> listOf(Color(0xFF991B1B), Color(0xFFDC2626))
        "vpn" in key -> listOf(Color(0xFF1D4ED8), Color(0xFF38BDF8))
        "adblock" in key -> listOf(Color(0xFF047857), Color(0xFF10B981))
        "imagus" in key -> listOf(Color(0xFF7C3AED), Color(0xFFA855F7))
        else -> {
            val palettes = listOf(
                listOf(Color(0xFF6366F1), Color(0xFF8B5CF6)),
                listOf(Color(0xFF0284C7), Color(0xFF06B6D4)),
                listOf(Color(0xFFEA580C), Color(0xFFF59E0B)),
                listOf(Color(0xFFDB2777), Color(0xFFF43F5E))
            )
            palettes[kotlin.math.abs(key.hashCode()) % palettes.size]
        }
    }
}
