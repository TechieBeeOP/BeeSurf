package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.BadgeAmberBg
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusDangerRed
import com.example.ui.theme.StatusSecureGreen
import com.example.viewmodel.WalletUiState
import com.example.wallet.ChainFamily
import com.example.wallet.SupportedWeb3Networks
import com.example.wallet.WalletTokenAsset
import com.example.wallet.Web3CryptoEngine

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Web3WalletScreen(
    walletState: WalletUiState,
    activeChainId: String,
    onBack: () -> Unit,
    onCreateWallet: (pin: String, label: String) -> Unit,
    onImportMnemonic: (pin: String, mnemonic: String, label: String) -> Unit,
    onImportPrivateKey: (pin: String, privateKeyHex: String, label: String) -> Unit,
    onImportWatchAddress: (pin: String, address: String, label: String) -> Unit,
    onUnlock: (pin: String) -> Unit,
    onLock: () -> Unit,
    onDismissNewMnemonic: () -> Unit,
    onAddAccount: (label: String) -> Unit,
    onSelectAccount: (String) -> Unit,
    onSelectNetwork: (String) -> Unit,
    onRefreshRpc: () -> Unit,
    onLookupErc20Metadata: (String) -> Unit,
    onClearErc20Lookup: () -> Unit,
    onAddCustomToken: (contractAddress: String, symbol: String, name: String, decimals: Int) -> Unit,
    onRemoveCustomToken: (contractAddress: String) -> Unit,
    onEstimateSendGas: (token: WalletTokenAsset, toAddress: String, amountText: String) -> Unit,
    onConfirmSend: (token: WalletTokenAsset, toAddress: String, amountText: String) -> Unit,
    onClearSendTxState: () -> Unit,
    onResetVault: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val glassStyle = LocalGlassStyle.current
    val palette = remember(glassStyle.isDark, glassStyle.accentColor) {
        WalletGlassPalette.forMode(isDark = glassStyle.isDark, accent = glassStyle.accentColor)
    }
    val clipboard = LocalClipboardManager.current
    val activeNetwork = SupportedWeb3Networks.byId(activeChainId)

    var showNetworkMenu by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }
    var showReceiveModal by remember { mutableStateOf(false) }
    var showAddTokenModal by remember { mutableStateOf(false) }
    var sendModalInitialTokenId by remember { mutableStateOf<String?>(null) }
    var showSendModal by remember { mutableStateOf(false) }
    var showAllNetworks by remember { mutableStateOf(true) }
    var activeWalletTab by remember { mutableStateOf("tokens") }

    val activeAccount = walletState.activeAccount
    val activeAddress = if (activeNetwork.family == ChainFamily.EVM) {
        activeAccount?.evmAddress.orEmpty()
    } else {
        activeAccount?.solanaAddress.orEmpty()
    }
    val tokenList = remember(walletState.telemetry, activeNetwork) {
        walletState.telemetry?.tokens ?: listOf(
            WalletTokenAsset(
                id = "${activeNetwork.id}:native",
                symbol = activeNetwork.symbol,
                name = activeNetwork.name,
                contractAddress = null,
                decimals = if (activeNetwork.family == ChainFamily.EVM) 18 else 9,
                isNative = true,
                isCustom = false,
                rawBalance = java.math.BigInteger.ZERO,
                formattedBalance = "0.00"
            )
        )
    }

    // Soft ambient glassmorphism backdrop gradient tailored strictly for Light (#F5F7FA) vs Dark (#0B0E14)
    val backdropBrush = remember(palette.isDark, palette.accent) {
        if (palette.isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF0A1A3D),
                    Color(0xFF050B1F),
                    Color(0xFF040817)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFDCEEFF),
                    Color(0xFFEDF6FF),
                    Color(0xFFF5FAFF)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropBrush)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Bar: Back + Network Selector + Account Switcher + Lock
            item(key = "wallet_top_bar") {
                Row(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(palette.cardSurface)
                            .border(1.dp, palette.cardBorder, CircleShape)
                            .testTag("wallet_back_button")
                    ) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.BACK,
                            tint = palette.primaryText,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            size = 20.dp
                        )
                    }

                    Image(
                        painter = painterResource(id = R.drawable.ic_beesurf_wallet_bee),
                        contentDescription = "BeeSurf Wallet",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(1.2.dp, palette.accent.copy(alpha = 0.55f), CircleShape)
                    )

                    if (walletState.isUnlocked) {
                        // Network Selector Pill
                        Box(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(palette.cardSurface)
                                    .border(1.dp, palette.cardBorder, RoundedCornerShape(22.dp))
                                    .clickable { showNetworkMenu = true }
                                    .padding(horizontal = 12.dp)
                                    .testTag("wallet_network_selector"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (activeNetwork.isTestnet) BadgeAmberBg else StatusSecureGreen)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = activeNetwork.name,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Select network",
                                    tint = palette.secondaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showNetworkMenu,
                                onDismissRequest = { showNetworkMenu = false },
                                modifier = Modifier.background(palette.elevatedSurface)
                            ) {
                                SupportedWeb3Networks.all.forEach { net ->
                                    val selected = net.id == activeNetwork.id
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(if (net.isTestnet) BadgeAmberBg else StatusSecureGreen)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = net.name,
                                                        color = palette.primaryText,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                    Text(
                                                        text = net.symbol,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.secondaryText
                                                    )
                                                }
                                                if (selected) {
                                                    Icon(
                                                        Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = palette.accent,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            showNetworkMenu = false
                                            onSelectNetwork(net.id)
                                        }
                                    )
                                }
                            }
                        }

                        // Account Switcher Pill
                        Box {
                            Row(
                                modifier = Modifier
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(palette.cardSurface)
                                    .border(1.dp, palette.cardBorder, RoundedCornerShape(22.dp))
                                    .clickable { showAccountMenu = true }
                                    .padding(horizontal = 12.dp)
                                    .testTag("wallet_account_switcher"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = activeAccount?.label?.take(10) ?: "Account",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.primaryText,
                                    maxLines = 1
                                )
                                Icon(
                                    Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Switch account",
                                    tint = palette.secondaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showAccountMenu,
                                onDismissRequest = { showAccountMenu = false },
                                modifier = Modifier.background(palette.elevatedSurface)
                            ) {
                                val accounts = walletState.vaultData?.accounts.orEmpty()
                                accounts.forEach { acc ->
                                    val selected = acc.id == activeAccount?.id
                                    val previewAddr = if (activeNetwork.family == ChainFamily.EVM) {
                                        Web3CryptoEngine.formatShortAddress(acc.evmAddress)
                                    } else {
                                        Web3CryptoEngine.formatShortAddress(acc.solanaAddress)
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = acc.label + if (acc.isWatchOnly) " (Watch)" else "",
                                                        color = palette.primaryText,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                    if (previewAddr.isNotBlank()) {
                                                        Text(
                                                            text = previewAddr,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                            color = palette.secondaryText
                                                        )
                                                    }
                                                }
                                                if (selected) {
                                                    Icon(
                                                        Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = palette.accent,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            showAccountMenu = false
                                            onSelectAccount(acc.id)
                                        }
                                    )
                                }
                                HorizontalDivider(color = palette.cardBorder)
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Rounded.Add,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Derive New Account",
                                                color = palette.accent,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    },
                                    onClick = {
                                        showAccountMenu = false
                                        showAddAccountDialog = true
                                    }
                                )
                            }
                        }

                        // Lock Vault Icon
                        IconButton(
                            onClick = onLock,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(palette.cardSurface)
                                .border(1.dp, palette.cardBorder, CircleShape)
                                .testTag("wallet_lock_button")
                        ) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = "Lock wallet",
                                tint = palette.primaryText,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    } else {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Web3 Wallet",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = palette.primaryText
                            )
                            Text(
                                text = "BIP-44 Standard • AES-256 Encrypted",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusSecureGreen
                            )
                        }
                    }
                }
            }

            if (!walletState.hasVault) {
                item(key = "wallet_onboarding") {
                    WalletSetupCard(
                        palette = palette,
                        authError = walletState.authError,
                        onCreateWallet = onCreateWallet,
                        onImportMnemonic = onImportMnemonic,
                        onImportPrivateKey = onImportPrivateKey,
                        onImportWatchAddress = onImportWatchAddress
                    )
                }
            } else if (!walletState.isUnlocked) {
                item(key = "wallet_unlock") {
                    WalletUnlockCard(
                        palette = palette,
                        authError = walletState.authError,
                        onUnlock = onUnlock,
                        onRequestReset = { showWipeConfirm = true }
                    )
                }
            } else {
                // Newly Generated Recovery Phrase Backup Banner
                if (!walletState.newlyCreatedMnemonic.isNullOrBlank()) {
                    item(key = "mnemonic_backup") {
                        WalletGlassCard(palette = palette) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Back Up Your 12-Word Recovery Phrase",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (palette.isDark) BadgeAmberBg else Color(0xFFB45309)
                                )
                                Text(
                                    text = "Standard BIP-39/BIP-44 (m/44'/60'/0'/0/0) phrase compatible with MetaMask and Trust Wallet. Store it offline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.secondaryText
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.pillBg)
                                        .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = walletState.newlyCreatedMnemonic,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                                        color = palette.primaryText
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        clipboard.setText(AnnotatedString(walletState.newlyCreatedMnemonic))
                                        onNotify("Recovery phrase copied — clear clipboard after saving")
                                    }) {
                                        Text("Copy Phrase", color = palette.primaryText)
                                    }
                                    Button(
                                        onClick = onDismissNewMnemonic,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.accent,
                                            contentColor = palette.onAccent
                                        )
                                    ) {
                                        Text("I Saved It")
                                    }
                                }
                            }
                        }
                    }
                }

                // Universal Multi-Chain Network Filter Bar (All Networks default + individual chains)
                item(key = "wallet_universal_chain_bar") {
                    LazyRow(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "chip_all_networks") {
                            val selected = showAllNetworks
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (selected) palette.accent else palette.cardSurface)
                                    .border(1.dp, if (selected) palette.accent else palette.cardBorder, RoundedCornerShape(18.dp))
                                    .clickable {
                                        showAllNetworks = true
                                        activeWalletTab = "tokens"
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "All Networks",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) Color.White else palette.primaryText
                                )
                            }
                        }
                        items(SupportedWeb3Networks.all, key = { "chain_pill_${it.id}" }) { net ->
                            val selected = !showAllNetworks && net.id == activeNetwork.id
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (selected) palette.accent else palette.cardSurface)
                                    .border(1.dp, if (selected) palette.accent else palette.cardBorder, RoundedCornerShape(18.dp))
                                    .clickable {
                                        showAllNetworks = false
                                        onSelectNetwork(net.id)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) Color.White else if (net.isTestnet) BadgeAmberBg else StatusSecureGreen)
                                    )
                                    Text(
                                        text = net.symbol,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) Color.White else palette.primaryText
                                    )
                                }
                            }
                        }
                    }
                }

                // Segmented View Tabs: Tokens | Discover DApps
                item(key = "wallet_view_tabs") {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.cardSurface)
                            .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("tokens" to "Tokens", "discover" to "Discover DApps").forEach { (tabKey, label) ->
                            val selected = activeWalletTab == tabKey
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) palette.accent else Color.Transparent)
                                    .clickable { activeWalletTab = tabKey }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) Color.White else palette.secondaryText
                                )
                            }
                        }
                    }
                }

                // Universal All Networks Token Card or Discover DApps Card
                if (activeWalletTab == "discover") {
                    item(key = "wallet_discover_dapps") {
                        WalletGlassCard(palette = palette) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Popular DApps & Testnets",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.primaryText
                                )
                                Text(
                                    text = "Connects via EIP-6963 as BeeSurf Wallet alongside MetaMask/Rabby.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.secondaryText
                                )
                                listOf(
                                    Triple("Uniswap", "Swap & Liquidity", "https://app.uniswap.org"),
                                    Triple("OpenSea", "NFT Marketplace", "https://opensea.io"),
                                    Triple("PancakeSwap", "BNB Smart Chain DEX", "https://pancakeswap.finance"),
                                    Triple("Lido", "Liquid Staking", "https://stake.lido.fi"),
                                    Triple("Aave", "Lending & Borrowing", "https://app.aave.com"),
                                    Triple("Galxe", "Web3 Quests & Testnets", "https://app.galxe.com")
                                ).forEach { (title, sub, url) ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(palette.pillBg)
                                            .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                                            .clickable { onOpenInBrowser(url) }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(title, color = palette.primaryText, fontWeight = FontWeight.SemiBold)
                                            Text(sub, style = MaterialTheme.typography.labelSmall, color = palette.secondaryText)
                                        }
                                        Text(
                                            text = "Open",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = palette.accent
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (showAllNetworks) {
                    item(key = "wallet_all_networks_overview") {
                        WalletGlassCard(palette = palette) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "All Networks (${SupportedWeb3Networks.all.size})",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = palette.primaryText
                                    )
                                    Text(
                                        text = "Tap a chain to open",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.secondaryText
                                    )
                                }
                                SupportedWeb3Networks.all.forEach { net ->
                                    val isCurrent = net.id == activeNetwork.id
                                    val liveBal = if (isCurrent && walletState.telemetry != null) {
                                        "${walletState.telemetry!!.balanceFormatted} ${net.symbol}"
                                    } else {
                                        "Tap to sync ${net.symbol}"
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isCurrent) palette.accent.copy(alpha = 0.14f) else palette.pillBg)
                                            .border(1.dp, if (isCurrent) palette.accent.copy(alpha = 0.55f) else palette.cardBorder, RoundedCornerShape(14.dp))
                                            .clickable {
                                                showAllNetworks = false
                                                onSelectNetwork(net.id)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.accent.copy(alpha = 0.18f))
                                                    .border(1.dp, palette.accent.copy(alpha = 0.4f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = net.symbol.take(4),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = palette.accent
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = net.name,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = palette.primaryText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (net.isTestnet) "Testnet • Chain ${net.chainId}" else "Mainnet • Chain ${net.chainId}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.secondaryText
                                                )
                                            }
                                        }
                                        Text(
                                            text = liveBal,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = if (isCurrent) palette.accent else palette.secondaryText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Main Balance Glass Card
                item(key = "wallet_main_balance_card") {
                    WalletGlassCard(palette = palette) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Total Balance",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = palette.secondaryText
                                    )
                                    if (activeAccount?.isWatchOnly == true) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "WATCH-ONLY",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (palette.isDark) BadgeAmberBg else Color(0xFFB45309)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onRefreshRpc,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("wallet_refresh_rpc")
                                ) {
                                    if (walletState.isLoadingRpc) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = palette.accent
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.Refresh,
                                            contentDescription = "Refresh live balance",
                                            tint = palette.secondaryText,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            // Large Bold Native Balance
                            val balanceText = walletState.telemetry?.let { "${it.balanceFormatted} ${it.symbol}" }
                                ?: if (walletState.isLoadingRpc) "Syncing RPC..." else "0.00 ${activeNetwork.symbol}"

                            Text(
                                text = balanceText,
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.8).sp
                                ),
                                color = palette.primaryText,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            // Truncated Wallet Address (0x1234...5678) with one-tap Copy icon directly below
                            if (activeAddress.isNotBlank()) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(palette.pillBg)
                                        .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                                        .clickable {
                                            clipboard.setText(AnnotatedString(activeAddress))
                                            onNotify("Copied ${Web3CryptoEngine.formatShortAddress(activeAddress)}")
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                        .testTag("wallet_copy_address_pill"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = Web3CryptoEngine.formatShortAddress(activeAddress),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = palette.primaryText
                                    )
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.DUPLICATE,
                                        tint = palette.accent,
                                        contentDescription = "Copy wallet address",
                                        size = 16.dp
                                    )
                                }
                            }

                            // Live Telemetry / RPC Error subline
                            if (walletState.rpcError != null) {
                                Text(
                                    text = "RPC: ${walletState.rpcError}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusDangerRed,
                                    textAlign = TextAlign.Center
                                )
                            } else if (walletState.telemetry != null) {
                                val t = walletState.telemetry
                                Text(
                                    text = "${t.networkBlockOrSlot} • Gas ${t.gasOrFeeHint} • Nonce ${t.txCountOrNonce}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = palette.secondaryText
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            // 3 Action Buttons: Send, Receive, + Add Token
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                WalletActionPillButton(
                                    label = "Send",
                                    palette = palette,
                                    isPrimary = true,
                                    modifier = Modifier.weight(1f).testTag("wallet_send_button"),
                                    icon = {
                                        Icon(
                                            Icons.Rounded.Send,
                                            contentDescription = null,
                                            tint = palette.onAccent,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    },
                                    onClick = {
                                        onClearSendTxState()
                                        sendModalInitialTokenId = tokenList.firstOrNull()?.id
                                        showSendModal = true
                                    }
                                )

                                WalletActionPillButton(
                                    label = "Receive",
                                    palette = palette,
                                    isPrimary = false,
                                    modifier = Modifier.weight(1f).testTag("wallet_receive_button"),
                                    icon = {
                                        SolarLineDuotoneIcon(
                                            kind = SolarIconKind.DOWNLOADS,
                                            tint = palette.accent,
                                            contentDescription = null,
                                            size = 17.dp
                                        )
                                    },
                                    onClick = { showReceiveModal = true }
                                )

                                WalletActionPillButton(
                                    label = "+ Token",
                                    palette = palette,
                                    isPrimary = false,
                                    modifier = Modifier.weight(1f).testTag("wallet_add_token_button"),
                                    icon = {
                                        Icon(
                                            Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        onClearErc20Lookup()
                                        showAddTokenModal = true
                                    }
                                )
                            }
                        }
                    }
                }

                // Vertical Scrollable Token List (Native coin + major & custom ERC-20 tokens)
                item(key = "wallet_tokens_header") {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tokens (${tokenList.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.primaryText
                        )
                        Text(
                            text = "Live RPC Balances",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusSecureGreen
                        )
                    }
                }

                item(key = "wallet_tokens_card") {
                    WalletGlassCard(palette = palette) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            tokenList.forEachIndexed { idx, token ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        color = palette.cardBorder,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                                TokenListRow(
                                    token = token,
                                    palette = palette,
                                    onTapToSend = {
                                        onClearSendTxState()
                                        sendModalInitialTokenId = token.id
                                        showSendModal = true
                                    },
                                    onDeleteCustom = if (token.isCustom && token.contractAddress != null) {
                                        { onRemoveCustomToken(token.contractAddress) }
                                    } else null
                                )
                            }
                        }
                    }
                }

                // On-Chain Transaction History / Explorer
                item(key = "wallet_txs") {
                    WalletGlassCard(palette = palette) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Activity & Explorer",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.primaryText
                                )
                                if (activeAddress.isNotBlank()) {
                                    TextButton(onClick = { onOpenInBrowser("${activeNetwork.explorerBaseUrl}$activeAddress") }) {
                                        Text("Open Explorer", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                            val txs = walletState.telemetry?.recentTransactions.orEmpty()
                            if (txs.isEmpty()) {
                                Text(
                                    text = if (activeNetwork.family == ChainFamily.EVM) {
                                        "Live account nonce: ${walletState.telemetry?.txCountOrNonce ?: 0}. Tap Open Explorer above for full indexed ERC-20 & native transaction history."
                                    } else {
                                        "No confirmed Solana signatures found on ${activeNetwork.name} for this address yet."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.secondaryText
                                )
                            } else {
                                txs.forEach { tx ->
                                    HorizontalDivider(color = palette.cardBorder)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tx.signatureOrHash.take(22) + "...",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                color = palette.primaryText
                                            )
                                            Text(
                                                text = tx.detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.secondaryText
                                            )
                                        }
                                        Text(
                                            text = tx.status,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (tx.status == "Confirmed") StatusSecureGreen else StatusDangerRed
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // DApp Browser Quick Launch + Vault Reset
                item(key = "wallet_dapps") {
                    WalletGlassCard(palette = palette) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "DApp Browser Quick Launch (EIP-1193)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.primaryText
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "Uniswap" to "https://app.uniswap.org",
                                    "PancakeSwap" to "https://pancakeswap.finance",
                                    "Aave" to "https://app.aave.com",
                                    "Etherscan" to "https://etherscan.io"
                                ).forEach { (label, url) ->
                                    OutlinedButton(
                                        onClick = { onOpenInBrowser(url) },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(label, color = palette.primaryText)
                                    }
                                }
                            }
                            HorizontalDivider(color = palette.cardBorder)
                            TextButton(onClick = { showWipeConfirm = true }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = StatusDangerRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reset Local Vault", color = StatusDangerRed, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }

    // Receive Modal (QR Code + Address + Copy)
    if (showReceiveModal && walletState.isUnlocked) {
        ReceiveWalletModal(
            palette = palette,
            network = activeNetwork,
            accountLabel = activeAccount?.label ?: "Account 1",
            address = activeAddress,
            onOpenExplorer = onOpenInBrowser,
            onNotify = onNotify,
            onDismiss = { showReceiveModal = false }
        )
    }

    // + Add Custom ERC-20 Token Modal
    if (showAddTokenModal && walletState.isUnlocked) {
        AddCustomTokenModal(
            palette = palette,
            network = activeNetwork,
            lookupState = walletState.erc20Lookup,
            onLookupMetadata = onLookupErc20Metadata,
            onClearLookup = onClearErc20Lookup,
            onSaveToken = onAddCustomToken,
            onDismiss = { showAddTokenModal = false }
        )
    }

    // Send Modal (Pick Asset, Recipient, Amount + Max, Gas Estimate, Sign & Broadcast)
    if (showSendModal && walletState.isUnlocked) {
        SendAssetModal(
            palette = palette,
            network = activeNetwork,
            tokens = tokenList,
            initialTokenId = sendModalInitialTokenId,
            isWatchOnly = activeAccount?.isWatchOnly == true,
            sendTxState = walletState.sendTxState,
            onEstimateGas = onEstimateSendGas,
            onConfirmSend = onConfirmSend,
            onOpenExplorerTx = onOpenInBrowser,
            onNotify = onNotify,
            onDismiss = {
                onClearSendTxState()
                showSendModal = false
            }
        )
    }

    if (showAddAccountDialog) {
        var label by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddAccountDialog = false },
            containerColor = palette.elevatedSurface,
            title = { Text("Derive New Account", color = palette.primaryText) },
            text = {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Account Name") },
                    singleLine = true,
                    colors = walletTextFieldColors(palette),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddAccount(label)
                    showAddAccountDialog = false
                }) { Text("Create", color = palette.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showAddAccountDialog = false }) {
                    Text("Cancel", color = palette.secondaryText)
                }
            }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            containerColor = palette.elevatedSurface,
            title = { Text("Wipe Encrypted Vault?", color = palette.primaryText) },
            text = {
                Text(
                    "This deletes encrypted local keys from this device. Make sure your recovery phrase is backed up.",
                    color = palette.secondaryText
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onResetVault()
                    showWipeConfirm = false
                }) { Text("Wipe Vault", color = StatusDangerRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) {
                    Text("Cancel", color = palette.secondaryText)
                }
            }
        )
    }
}

@Composable
private fun WalletGlassCard(
    palette: WalletGlassPalette,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(palette.cardSurface)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp))
    ) {
        content()
    }
}

@Composable
private fun WalletActionPillButton(
    label: String,
    palette: WalletGlassPalette,
    isPrimary: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isPrimary) palette.accent else palette.pillBg
    val borderColor = if (isPrimary) palette.accent else palette.cardBorder
    val textColor = if (isPrimary) palette.onAccent else palette.primaryText

    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
private fun TokenListRow(
    token: WalletTokenAsset,
    palette: WalletGlassPalette,
    onTapToSend: () -> Unit,
    onDeleteCustom: (() -> Unit)?
) {
    val avatarColor = remember(token.symbol) {
        when (token.symbol.uppercase()) {
            "ETH", "WETH", "SEPOLIAETH" -> Color(0xFF627EEA)
            "BNB", "WBNB" -> Color(0xFFF3BA2F)
            "USDT" -> Color(0xFF26A17B)
            "USDC" -> Color(0xFF2775CA)
            "POL", "WPOL" -> Color(0xFF8247E5)
            "ARB" -> Color(0xFF28A0F0)
            "SOL" -> Color(0xFF14F195)
            else -> Color(0xFF6366F1)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTapToSend)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(avatarColor.copy(alpha = if (palette.isDark) 0.22f else 0.16f))
                .border(1.dp, avatarColor.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = token.symbol.take(4).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp
                ),
                color = if (palette.isDark) avatarColor.copy(alpha = 0.95f) else avatarColor
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = token.symbol,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.primaryText,
                    maxLines = 1
                )
                if (token.isNative) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Native",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent
                    )
                } else if (token.isCustom) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Custom",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryText
                    )
                }
            }
            Text(
                text = token.name,
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = token.formattedBalance,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold
                ),
                color = palette.primaryText
            )
            Text(
                text = token.symbol,
                style = MaterialTheme.typography.labelSmall,
                color = palette.secondaryText
            )
        }

        if (onDeleteCustom != null) {
            IconButton(
                onClick = onDeleteCustom,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Remove custom token",
                    tint = palette.secondaryText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun WalletSetupCard(
    palette: WalletGlassPalette,
    authError: String?,
    onCreateWallet: (String, String) -> Unit,
    onImportMnemonic: (String, String, String) -> Unit,
    onImportPrivateKey: (String, String, String) -> Unit,
    onImportWatchAddress: (String, String, String) -> Unit
) {
    var mode by remember { mutableStateOf("CREATE") } // CREATE, MNEMONIC, PRIVKEY, WATCH
    var pin by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("Main Wallet") }
    var secretInput by remember { mutableStateOf("") }

    WalletGlassCard(palette = palette) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Set Up Encrypted Web3 Vault",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.primaryText
            )
            Text(
                text = "Uses exact BIP-39 & BIP-44 (m/44'/60'/0'/0/0) derivation matching MetaMask & Trust Wallet. Encrypted locally with Android Keystore AES-256-GCM.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryText
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    listOf(
                        "CREATE" to "Create New",
                        "MNEMONIC" to "Import Phrase",
                        "PRIVKEY" to "Private Key",
                        "WATCH" to "Watch Address"
                    )
                ) { (key, title) ->
                    FilterChip(
                        selected = mode == key,
                        onClick = { mode = key },
                        label = { Text(title) }
                    )
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Account Label") },
                singleLine = true,
                colors = walletTextFieldColors(palette),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(12) },
                label = { Text("Vault PIN (min 4 digits)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                colors = walletTextFieldColors(palette),
                modifier = Modifier.fillMaxWidth().testTag("wallet_pin_input")
            )

            if (mode != "CREATE") {
                OutlinedTextField(
                    value = secretInput,
                    onValueChange = { secretInput = it },
                    label = {
                        Text(
                            when (mode) {
                                "MNEMONIC" -> "12 or 24-word recovery phrase"
                                "PRIVKEY" -> "64-hex EVM private key"
                                else -> "Public 0x EVM or Base58 Solana address"
                            }
                        )
                    },
                    minLines = if (mode == "MNEMONIC") 3 else 1,
                    colors = walletTextFieldColors(palette),
                    modifier = Modifier.fillMaxWidth().testTag("wallet_secret_input")
                )
            }

            if (!authError.isNullOrBlank()) {
                Text(text = authError, style = MaterialTheme.typography.bodySmall, color = StatusDangerRed)
            }

            Button(
                onClick = {
                    when (mode) {
                        "CREATE" -> onCreateWallet(pin, label)
                        "MNEMONIC" -> onImportMnemonic(pin, secretInput, label)
                        "PRIVKEY" -> onImportPrivateKey(pin, secretInput, label)
                        else -> onImportWatchAddress(pin, secretInput, label)
                    }
                },
                enabled = pin.length >= 4 && (mode == "CREATE" || secretInput.isNotBlank()),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wallet_submit_setup"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                )
            ) {
                Text(
                    text = if (mode == "CREATE") "Create Encrypted Wallet" else "Import Into Vault",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun WalletUnlockCard(
    palette: WalletGlassPalette,
    authError: String?,
    onUnlock: (String) -> Unit,
    onRequestReset: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    WalletGlassCard(palette = palette) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = "Vault Locked",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.primaryText
            )
            Text(
                text = "Enter your PIN to decrypt local accounts and query live balances.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryText,
                textAlign = TextAlign.Center
            )
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter { c -> c.isDigit() }.take(12) },
                label = { Text("Enter Vault PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                colors = walletTextFieldColors(palette),
                modifier = Modifier.fillMaxWidth().testTag("wallet_unlock_pin_input")
            )
            if (!authError.isNullOrBlank()) {
                Text(text = authError, style = MaterialTheme.typography.bodySmall, color = StatusDangerRed)
            }
            Button(
                onClick = { onUnlock(pin) },
                enabled = pin.length >= 4,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wallet_unlock_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                )
            ) {
                Text("Unlock Wallet", fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onRequestReset) {
                Text("Reset Vault", color = StatusDangerRed)
            }
        }
    }
}
