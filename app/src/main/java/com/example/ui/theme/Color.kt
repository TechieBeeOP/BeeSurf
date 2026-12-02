package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Core Obsidian & Frost surfaces matching Reference Images 1-4
val ObsidianBg = Color(0xFF121622)
val ObsidianSurface = Color(0xFF1A2032)
val ObsidianElevated = Color(0xFF232B42)
val ObsidianCardTint = Color(0xFF2B344D)

val LightFrostBg = Color(0xFFEEF2F9)
val LightFrostSurface = Color(0xFFFFFFFF)
val LightFrostElevated = Color(0xFFE3EAF6)

// Specular glass whites & borders
val GlassWhite = Color(0xFFFFFFFF)
val GlassPearl = Color(0xFFDCE3F0)
val GlassSilver = Color(0xFF9BA7BE)
val GlassSlate = Color(0xFF1B2234)

// Text hierarchy
val TextPrimaryDark = Color(0xFFF6F8FC)
val TextSecondaryDark = Color(0xFFB4BDD1)
val TextMutedDark = Color(0xFF838FA8)

val TextPrimaryLight = Color(0xFF121826)
val TextSecondaryLight = Color(0xFF475569)
val TextMutedLight = Color(0xFF64748B)

// Customizable Accent Palette
val AccentPeriwinkle = Color(0xFF8E9BFF)
val AccentCyan = Color(0xFF38BDF8)
val AccentViolet = Color(0xFFA78BFA)
val AccentEmerald = Color(0xFF34D399)
val AccentCoral = Color(0xFFFB7185)

// Iridescent Center Action Orb stops
val OrbViolet = Color(0xFF8B6BFF)
val OrbLavender = Color(0xFFC4A7FF)
val OrbCyan = Color(0xFF5EEAD4)
val OrbSky = Color(0xFF60A5FA)
val OrbPink = Color(0xFFF472B6)
val OrbGold = Color(0xFFFCD34D)

// Pastel Rounded-Square Icon Backgrounds (exact palette from Images 1, 3, 4)
val BadgeSkyBg = Color(0xFFC4E3FF)
val BadgeSkyFg = Color(0xFF3B82C4)

val BadgeCyanBg = Color(0xFFC4F1FA)
val BadgeCyanFg = Color(0xFF2D9BB4)

val BadgePeriwinkleBg = Color(0xFFC9CEFF)
val BadgePeriwinkleFg = Color(0xFF5D67D6)

val BadgeAmberBg = Color(0xFFFCE2A6)
val BadgeAmberFg = Color(0xFFC7851B)

val BadgeOrangeBg = Color(0xFFFCD08A)
val BadgeOrangeFg = Color(0xFFD17A1F)

val BadgeTerracottaBg = Color(0xFFF7C4A2)
val BadgeTerracottaFg = Color(0xFFBE6A38)

val BadgeCoralBg = Color(0xFFFBA894)
val BadgeCoralFg = Color(0xFFC44D36)

val BadgeRoseBg = Color(0xFFF8B4B8)
val BadgeRoseFg = Color(0xFFC84B58)

val BadgeLavenderBg = Color(0xFFDDD2FB)
val BadgeLavenderFg = Color(0xFF7B5EC8)

val BadgeNeutralBg = Color(0xFFDCE1EA)
val BadgeNeutralFg = Color(0xFF475569)

// Speed Dial Crypto Pastel Tiles (Image 1)
val EthTileBg = Color(0xFFE7E8FA)
val EthTileFg = Color(0xFF7E84C9)

val UniswapTileBg = Color(0xFFFCE2E8)
val UniswapTileFg = Color(0xFFE06384)

val BtcTileBg = Color(0xFFFEEDD4)
val BtcTileFg = Color(0xFFF29A38)

val SolTileBg = Color(0xFFDCF6EB)
val SolTileFg = Color(0xFF14B8A6)

// Status tones
val StatusSecureGreen = Color(0xFF34D399)
val StatusWarningAmber = Color(0xFFFBBF24)
val StatusDangerRed = Color(0xFFF87171)

enum class AccentOption(val id: String, val label: String, val color: Color) {
    PERIWINKLE("PERIWINKLE", "Periwinkle", AccentPeriwinkle),
    CYAN("CYAN", "Liquid Cyan", AccentCyan),
    VIOLET("VIOLET", "Nebula Violet", AccentViolet),
    EMERALD("EMERALD", "Mint Emerald", AccentEmerald),
    CORAL("CORAL", "Sunset Coral", AccentCoral);

    companion object {
        fun fromId(id: String): AccentOption = entries.firstOrNull { it.id == id } ?: PERIWINKLE
    }
}
