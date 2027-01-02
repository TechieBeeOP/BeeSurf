package com.example.ui.features

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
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
    hiddenNetworkIds: Set<String> = emptySet(),
    hiddenTokenIds: Set<String> = emptySet(),
    onAddCustomNetwork: (name: String, rpcUrl: String, chainId: Long, symbol: String, explorerBaseUrl: String, isTestnet: Boolean) -> Unit = { _, _, _, _, _, _ -> },
    onRemoveNetwork: (String) -> Unit = {},
    onRestoreDefaultNetworks: () -> Unit = {},
    onHideToken: (String) -> Unit = {},
    onRestoreHiddenTokens: () -> Unit = {},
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
    var activeWalletTab by remember { mutableStateOf("tokens") } // tokens | networks | discover
    var showAllChains by remember { mutableStateOf(true) }
    var liveUsdPrices by remember {
        mutableStateOf(
            mapOf(
                "USDT" to 1.0,
                "USDC" to 1.0,
                "BUSD" to 1.0,
                "DAI" to 1.0,
                "FDUSD" to 1.0,
                "USDE" to 1.0
            )
        )
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val url = java.net.URL(
                    "https://api.coingecko.com/api/v3/simple/price?ids=" +
                        "ethereum,binancecoin,polygon-ecosystem-token,arbitrum,optimism,avalanche-2,tether,usd-coin,dai,wrapped-bitcoin,solana" +
                        "&vs_currencies=usd"
                )
                val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    requestMethod = "GET"
                }
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = org.json.JSONObject(body)
                    fun px(id: String): Double? = json.optJSONObject(id)?.optDouble("usd")?.takeIf { !it.isNaN() && it > 0.0 }
                    val updated = buildMap<String, Double> {
                        put("USDT", px("tether") ?: 1.0)
                        put("USDC", px("usd-coin") ?: 1.0)
                        put("DAI", px("dai") ?: 1.0)
                        put("BUSD", 1.0)
                        put("FDUSD", 1.0)
                        put("USDE", 1.0)
                        px("ethereum")?.let { put("ETH", it); put("WETH", it) }
                        px("binancecoin")?.let { put("BNB", it); put("WBNB", it) }
                        px("polygon-ecosystem-token")?.let { put("POL", it); put("MATIC", it) }
                        px("arbitrum")?.let { put("ARB", it) }
                        px("optimism")?.let { put("OP", it) }
                        px("avalanche-2")?.let { put("AVAX", it) }
                        px("wrapped-bitcoin")?.let { put("WBTC", it); put("BTC", it) }
                        px("solana")?.let { put("SOL", it) }
                    }
                    liveUsdPrices = liveUsdPrices + updated
                }
                conn.disconnect()
            }
        }
    }
    var showAddNetworkModal by remember { mutableStateOf(false) }

    val activeAccount = walletState.activeAccount
    val activeAddress = if (activeNetwork.family == ChainFamily.EVM) {
        activeAccount?.evmAddress.orEmpty()
    } else {
        activeAccount?.solanaAddress.orEmpty()
    }
    val activeNetworks = SupportedWeb3Networks.all
    val tokenList = remember(walletState.telemetry, activeNetwork, hiddenTokenIds) {
        val raw = walletState.telemetry?.tokens ?: listOf(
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
        raw.filterNot { it.id in hiddenTokenIds }
    }
    val cachedTokensByChain = remember { androidx.compose.runtime.mutableStateMapOf<String, List<WalletTokenAsset>>() }
    LaunchedEffect(activeNetwork.id, tokenList) {
        if (tokenList.isNotEmpty()) {
            cachedTokensByChain[activeNetwork.id] = tokenList
        }
    }
    LaunchedEffect(activeAccount?.id, showAllChains, activeNetworks.map { it.id }.joinToString(",")) {
        val acc = activeAccount ?: return@LaunchedEffect
        val client = com.example.wallet.Web3RpcClient()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            activeNetworks.forEach { net ->
                if (net.id != activeNetwork.id) {
                    val customForNet = walletState.customTokens.filter { it.chainId == net.id }
                    val res = client.fetchTelemetry(net, acc, "", customForNet)
                    res.onSuccess { tel ->
                        val fetched = tel.tokens.ifEmpty {
                            listOf(
                                WalletTokenAsset(
                                    id = "${net.id}:native",
                                    symbol = net.symbol,
                                    name = net.name,
                                    contractAddress = null,
                                    decimals = if (net.family == ChainFamily.EVM) 18 else 9,
                                    isNative = true,
                                    isCustom = false,
                                    rawBalance = tel.rawNativeBalance,
                                    formattedBalance = tel.balanceFormatted
                                )
                            )
                        }
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            cachedTokensByChain[net.id] = fetched
                        }
                    }
                }
            }
        }
    }

    val allChainsTokenEntries = remember(activeNetworks, tokenList, activeNetwork, hiddenTokenIds, cachedTokensByChain.toMap()) {
        buildList<Pair<String, WalletTokenAsset>> {
            activeNetworks.forEach { net ->
                val cachedForNet = cachedTokensByChain[net.id]
                if (net.id == activeNetwork.id) {
                    tokenList.forEach { add(net.id to it) }
                } else if (!cachedForNet.isNullOrEmpty()) {
                    cachedForNet.filterNot { it.id in hiddenTokenIds }.forEach { add(net.id to it) }
                } else {
                    val nativeId = "${net.id}:native"
                    if (nativeId !in hiddenTokenIds) {
                        add(
                            net.id to WalletTokenAsset(
                                id = nativeId,
                                symbol = net.symbol,
                                name = net.name,
                                contractAddress = null,
                                decimals = if (net.family == ChainFamily.EVM) 18 else 9,
                                isNative = true,
                                isCustom = false,
                                rawBalance = java.math.BigInteger.ZERO,
                                formattedBalance = "0.00"
                            )
                        )
                    }
                    com.example.wallet.DefaultErc20Tokens.forChain(net.id).forEach { spec ->
                        val tokId = "${net.id}:${spec.contractAddress.lowercase()}"
                        if (tokId !in hiddenTokenIds) {
                            add(
                                net.id to WalletTokenAsset(
                                    id = tokId,
                                    symbol = spec.symbol,
                                    name = "${spec.name} • ${net.name}",
                                    contractAddress = spec.contractAddress,
                                    decimals = spec.decimals,
                                    isNative = false,
                                    isCustom = false,
                                    rawBalance = java.math.BigInteger.ZERO,
                                    formattedBalance = "0.00"
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    // Group shared non-native tokens (USDT, USDC, WETH, etc.) across all chains in "All Tokens"
    // while keeping every chain's native coin (ETH, BNB, POL, SOL, etc.) as its own row.
    val groupedAllChainEntries = remember(allChainsTokenEntries) {
        val natives = mutableListOf<Pair<String, WalletTokenAsset>>()
        val grouped = linkedMapOf<String, MutableList<Pair<String, WalletTokenAsset>>>()
        allChainsTokenEntries.forEach { pair ->
            val asset = pair.second
            if (asset.isNative) {
                natives.add(pair)
            } else {
                val sym = asset.symbol.trim().uppercase()
                grouped.getOrPut(sym) { mutableListOf() }.add(pair)
            }
        }
        val combinedTokens = grouped.map { (sym, rows) ->
            if (rows.size == 1) {
                rows.first()
            } else {
                val totalAmt = rows.sumOf { (_, a) ->
                    a.formattedBalance.replace(",", "").removePrefix("<").trim().toDoubleOrNull() ?: 0.0
                }
                val totalRaw = rows.fold(java.math.BigInteger.ZERO) { acc, (_, a) -> acc + a.rawBalance }
                val chainLabels = rows.mapNotNull { (cid, _) ->
                    activeNetworks.firstOrNull { it.id == cid }?.symbol
                }.distinct().joinToString(" • ")
                val first = rows.first().second
                val formatted = if (totalAmt == 0.0) "0.00" else if (totalAmt < 0.0001) "<0.0001" else String.format(java.util.Locale.US, "%.4f", totalAmt).trimEnd('0').trimEnd('.')
                rows.first().first to first.copy(
                    id = "grouped:$sym",
                    name = first.name.substringBefore(" (").substringBefore(" •") + " ($chainLabels)",
                    rawBalance = totalRaw,
                    formattedBalance = formatted
                )
            }
        }
        natives + combinedTokens
    }

    // Atmospheric backdrop inspired by Aura Sky-Blue (Day) and Nova Deep Navy (Dark)
    val backdropBrush = remember(palette.isDark) {
        if (palette.isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF0A1D4D),
                    Color(0xFF050B1F),
                    Color(0xFF030716)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFCDE6FF),
                    Color(0xFFE7F3FF),
                    Color(0xFFF3F8FF)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropBrush)
    ) {
        // Soft ambient glow orbs for genuine luminous glass depth
        Box(
            modifier = Modifier
                .size(280.dp)
                .offset(x = (-70).dp, y = (-50).dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            (if (palette.isDark) Color(0xFF2E7CFF) else Color(0xFF56B4FF)).copy(alpha = if (palette.isDark) 0.28f else 0.34f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .size(260.dp)
                .align(Alignment.TopEnd)
                .offset(x = 80.dp, y = 110.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            (if (palette.isDark) Color(0xFF00D4FF) else Color(0xFF7DD3FC)).copy(alpha = if (palette.isDark) 0.18f else 0.30f),
                            Color.Transparent
                        )
                    )
                )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Clean Spacious Top Bar (no truncated double pills!)
            item(key = "wallet_top_bar") {
                Row(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(palette.cardSurface)
                                .border(1.dp, palette.cardBorder, CircleShape)
                                .testTag("wallet_back_button")
                        ) {
                            SolarLineDuotoneIcon(
                                kind = SolarIconKind.BACK,
                                tint = palette.primaryText,
                                contentDescription = stringResource(R.string.cd_navigate_back),
                                size = 19.dp
                            )
                        }

                        if (walletState.isUnlocked) {
                            Box {
                                Row(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(palette.cardSurface)
                                        .border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
                                        .clickable { showAccountMenu = true }
                                        .padding(start = 5.dp, end = 10.dp)
                                        .testTag("wallet_account_switcher"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_beesurf_wallet_bee),
                                        contentDescription = "BeeSurf Wallet",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                    )
                                    Text(
                                        text = activeAccount?.label ?: "Main Wallet",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp
                                        ),
                                        color = palette.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                                    HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.5f))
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
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_beesurf_wallet_bee),
                                    contentDescription = "BeeSurf Wallet",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                )
                                Column {
                                    Text(
                                        text = "BeeSurf Wallet",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = palette.primaryText
                                    )
                                    Text(
                                        text = "BIP-44 • AES-256 Encrypted",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.secondaryText
                                    )
                                }
                            }
                        }
                    }

                    if (walletState.isUnlocked) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = onRefreshRpc,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(palette.cardSurface)
                                    .border(1.dp, palette.cardBorder, CircleShape)
                                    .testTag("wallet_refresh_rpc")
                            ) {
                                if (walletState.isLoadingRpc) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(17.dp),
                                        strokeWidth = 2.dp,
                                        color = palette.accent
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Refresh live balance",
                                        tint = palette.primaryText,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = onLock,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(palette.cardSurface)
                                    .border(1.dp, palette.cardBorder, CircleShape)
                                    .testTag("wallet_lock_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = "Lock wallet",
                                    tint = palette.primaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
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
                // Recovery Phrase Backup Banner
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

                // HERO BALANCE SECTION — sits directly on the luminous backdrop (no boxy card!)
                item(key = "wallet_hero_balance") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Subtle Network Pill right above the balance
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(palette.cardSurface)
                                    .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
                                    .clickable { showNetworkMenu = true }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("wallet_network_selector"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CryptoLogoBadge(
                                    logoUrl = networkLogoUrl(activeNetwork.id),
                                    fallbackSymbol = activeNetwork.symbol,
                                    accentColor = if (activeNetwork.isTestnet) BadgeAmberBg else palette.accent,
                                    size = 18.dp
                                )
                                Text(
                                    text = if (showAllChains) "All Networks" else activeNetwork.name,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.primaryText
                                )
                                Icon(
                                    Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Select network",
                                    tint = palette.secondaryText,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showNetworkMenu,
                                onDismissRequest = { showNetworkMenu = false },
                                modifier = Modifier.background(palette.elevatedSurface)
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = "All Networks",
                                                color = palette.primaryText,
                                                fontWeight = if (showAllChains) FontWeight.Bold else FontWeight.Medium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (showAllChains) {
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
                                        showAllChains = true
                                    }
                                )
                                HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.45f))
                                activeNetworks.forEach { net ->
                                    val selected = !showAllChains && net.id == activeNetwork.id
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                CryptoLogoBadge(
                                                    logoUrl = networkLogoUrl(net.id),
                                                    fallbackSymbol = net.symbol,
                                                    accentColor = palette.accent,
                                                    size = 20.dp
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
                                            showAllChains = false
                                            onSelectNetwork(net.id)
                                        }
                                    )
                                }
                                HorizontalDivider(color = palette.cardBorder.copy(alpha = 0.45f))
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                            Text("Add Custom Network", color = palette.accent, fontWeight = FontWeight.SemiBold)
                                        }
                                    },
                                    onClick = {
                                        showNetworkMenu = false
                                        showAddNetworkModal = true
                                    }
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Total Balance",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.secondaryText
                            )
                            if (activeAccount?.isWatchOnly == true) {
                                Text(
                                    text = "• WATCH-ONLY",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (palette.isDark) BadgeAmberBg else Color(0xFFB45309)
                                )
                            }
                        }

                        val balanceEntries = if (showAllChains) allChainsTokenEntries.map { it.second } else tokenList
                        val totalUsd = balanceEntries.sumOf { asset ->
                            val cleanAmt = asset.formattedBalance
                                .replace(",", "")
                                .removePrefix("<")
                                .trim()
                                .toDoubleOrNull() ?: 0.0
                            val unitUsd = liveUsdPrices[asset.symbol.uppercase()] ?: 0.0
                            cleanAmt * unitUsd
                        }
                        val balanceText = if (walletState.isLoadingRpc && balanceEntries.all { (it.formattedBalance.replace(",", "").removePrefix("<").toDoubleOrNull() ?: 0.0) == 0.0 }) {
                            "Syncing..."
                        } else {
                            String.format(java.util.Locale.US, "%.2f USD", totalUsd)
                        }

                        Text(
                            text = balanceText,
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontSize = 40.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-1.0).sp
                            ),
                            color = palette.primaryText,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        // Copyable Address Pill
                        if (activeAddress.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(palette.cardSurface)
                                    .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                                    .clickable {
                                        clipboard.setText(AnnotatedString(activeAddress))
                                        onNotify("Copied ${Web3CryptoEngine.formatShortAddress(activeAddress)}")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("wallet_copy_address_pill"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = Web3CryptoEngine.formatShortAddress(activeAddress),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = palette.primaryText
                                )
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.DUPLICATE,
                                    tint = palette.accent,
                                    contentDescription = "Copy wallet address",
                                    size = 14.dp
                                )
                            }
                        }

                        // Subtle live telemetry or error line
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

                        Spacer(modifier = Modifier.height(6.dp))

                        // 4 Circular Glass Action Buttons matching Aura & Nova mockups
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            WalletCircleActionButton(
                                label = "Send",
                                palette = palette,
                                isPrimary = true,
                                modifier = Modifier.testTag("wallet_send_button"),
                                icon = {
                                    Icon(
                                        Icons.Rounded.Send,
                                        contentDescription = "Send",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    onClearSendTxState()
                                    sendModalInitialTokenId = tokenList.firstOrNull()?.id
                                    showSendModal = true
                                }
                            )

                            WalletCircleActionButton(
                                label = "Receive",
                                palette = palette,
                                isPrimary = false,
                                modifier = Modifier.testTag("wallet_receive_button"),
                                icon = {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.DOWNLOADS,
                                        tint = palette.primaryText,
                                        contentDescription = "Receive",
                                        size = 21.dp
                                    )
                                },
                                onClick = { showReceiveModal = true }
                            )

                            WalletCircleActionButton(
                                label = "Token",
                                palette = palette,
                                isPrimary = false,
                                modifier = Modifier.testTag("wallet_add_token_button"),
                                icon = {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = "Add Token",
                                        tint = palette.primaryText,
                                        modifier = Modifier.size(23.dp)
                                    )
                                },
                                onClick = {
                                    onClearErc20Lookup()
                                    showAddTokenModal = true
                                }
                            )

                            WalletCircleActionButton(
                                label = "Explorer",
                                palette = palette,
                                isPrimary = false,
                                modifier = Modifier.testTag("wallet_explorer_button"),
                                icon = {
                                    SolarLineDuotoneIcon(
                                        kind = SolarIconKind.OPEN_EXTERNAL,
                                        tint = palette.primaryText,
                                        contentDescription = "Explorer",
                                        size = 20.dp
                                    )
                                },
                                onClick = {
                                    if (activeAddress.isNotBlank()) {
                                        onOpenInBrowser("${activeNetwork.explorerBaseUrl}$activeAddress")
                                    } else {
                                        onNotify("No address available for this network")
                                    }
                                }
                            )
                        }
                    }
                }

                // Sleek Segmented Control: Tokens | Networks | DApps
                item(key = "wallet_view_tabs") {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.cardSurface)
                            .border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            "tokens" to "Tokens",
                            "networks" to "Networks",
                            "discover" to "DApps"
                        ).forEach { (tabKey, label) ->
                            val selected = activeWalletTab == tabKey
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) palette.accent else Color.Transparent)
                                    .clickable { activeWalletTab = tabKey }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) Color.White else palette.secondaryText
                                )
                            }
                        }
                    }
                }

                when (activeWalletTab) {
                    "tokens" -> {
                        // Compact Chain Quick-Filter Chips
                        item(key = "wallet_chain_chips") {
                            LazyRow(
                                modifier = Modifier
                                    .widthIn(max = 600.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item(key = "chain_chip_all") {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (showAllChains) palette.accent else palette.cardSurface)
                                            .border(
                                                width = 1.dp,
                                                color = if (showAllChains) palette.accent else palette.cardBorder,
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            .clickable { showAllChains = true }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = "All",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (showAllChains) Color.White else palette.primaryText
                                        )
                                    }
                                }
                                items(activeNetworks, key = { "chain_chip_${it.id}" }) { net ->
                                    val selected = !showAllChains && net.id == activeNetwork.id
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (selected) palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f) else palette.cardSurface)
                                            .border(
                                                width = 1.dp,
                                                color = if (selected) palette.accent.copy(alpha = 0.70f) else palette.cardBorder,
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            .clickable {
                                                showAllChains = false
                                                onSelectNetwork(net.id)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            CryptoLogoBadge(
                                                logoUrl = networkLogoUrl(net.id),
                                                fallbackSymbol = net.symbol,
                                                accentColor = if (net.isTestnet) BadgeAmberBg else palette.accent,
                                                size = 18.dp
                                            )
                                            Text(
                                                text = net.symbol,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (selected) palette.accent else palette.primaryText
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Clean Tokens Header + Glass Card
                        item(key = "wallet_tokens_card") {
                            WalletGlassCard(palette = palette) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        val displayedEntries = if (showAllChains) {
                                            groupedAllChainEntries
                                        } else {
                                            tokenList.map { activeNetwork.id to it }
                                        }
                                        Text(
                                            text = if (showAllChains) "All Tokens (${displayedEntries.size})" else "Tokens (${displayedEntries.size})",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = palette.primaryText
                                        )
                                        if (hiddenTokenIds.isNotEmpty()) {
                                            Text(
                                                text = "Restore (${hiddenTokenIds.size})",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = palette.accent,
                                                modifier = Modifier.clickable { onRestoreHiddenTokens() }
                                            )
                                        } else {
                                            Text(
                                                text = "Live RPC",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = palette.accent
                                            )
                                        }
                                    }

                                    val displayedEntries = if (showAllChains) {
                                        groupedAllChainEntries
                                    } else {
                                        tokenList.map { activeNetwork.id to it }
                                    }
                                    displayedEntries.forEachIndexed { idx, (entryNetId, token) ->
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                color = if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF0A1E3D).copy(alpha = 0.06f),
                                                modifier = Modifier.padding(horizontal = 18.dp)
                                            )
                                        }
                                        TokenListRow(
                                            token = token,
                                            networkId = entryNetId,
                                            unitUsdPrice = liveUsdPrices[token.symbol.uppercase()] ?: 0.0,
                                            palette = palette,
                                            onTapToSend = {
                                                if (entryNetId != activeNetwork.id) {
                                                    onSelectNetwork(entryNetId)
                                                }
                                                onClearSendTxState()
                                                sendModalInitialTokenId = token.id
                                                showSendModal = true
                                            },
                                            onDeleteCustom = {
                                                if (token.isCustom && token.contractAddress != null) {
                                                    onRemoveCustomToken(token.contractAddress)
                                                } else {
                                                    onHideToken(token.id)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Compact Activity Card
                        item(key = "wallet_txs") {
                            WalletGlassCard(palette = palette) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Activity",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = palette.primaryText
                                        )
                                        if (activeAddress.isNotBlank()) {
                                            Text(
                                                text = "Open Explorer",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = palette.accent,
                                                modifier = Modifier.clickable {
                                                    onOpenInBrowser("${activeNetwork.explorerBaseUrl}$activeAddress")
                                                }
                                            )
                                        }
                                    }
                                    val txs = walletState.telemetry?.recentTransactions.orEmpty()
                                    if (txs.isEmpty()) {
                                        Text(
                                            text = if (activeNetwork.family == ChainFamily.EVM) {
                                                "Live account nonce: ${walletState.telemetry?.txCountOrNonce ?: 0}. Tap Open Explorer for full transaction history."
                                            } else {
                                                "No confirmed Solana signatures found on ${activeNetwork.name} yet."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.secondaryText
                                        )
                                    } else {
                                        txs.forEach { tx ->
                                            HorizontalDivider(
                                                color = if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF0A1E3D).copy(alpha = 0.06f)
                                            )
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
                    }

                    "networks" -> {
                        item(key = "wallet_all_networks_overview") {
                            WalletGlassCard(palette = palette) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Networks (${activeNetworks.size})",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = palette.primaryText
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (hiddenNetworkIds.isNotEmpty()) {
                                                Text(
                                                    text = "Restore",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = palette.secondaryText,
                                                    modifier = Modifier.clickable { onRestoreDefaultNetworks() }
                                                )
                                            }
                                            Text(
                                                text = "+ Add",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = palette.accent,
                                                modifier = Modifier.clickable { showAddNetworkModal = true }
                                            )
                                        }
                                    }
                                    activeNetworks.forEachIndexed { idx, net ->
                                        val isCurrent = net.id == activeNetwork.id
                                        val liveBal = if (isCurrent && walletState.telemetry != null) {
                                            "${walletState.telemetry!!.balanceFormatted} ${net.symbol}"
                                        } else {
                                            "Switch"
                                        }
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                color = if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF0A1E3D).copy(alpha = 0.06f),
                                                modifier = Modifier.padding(horizontal = 18.dp)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onSelectNetwork(net.id)
                                                    activeWalletTab = "tokens"
                                                }
                                                .padding(horizontal = 18.dp, vertical = 13.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                CryptoLogoBadge(
                                                    logoUrl = networkLogoUrl(net.id),
                                                    fallbackSymbol = net.symbol,
                                                    accentColor = palette.accent,
                                                    size = 38.dp
                                                )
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
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = liveBal,
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontFamily = if (isCurrent) JetBrainsMono else MaterialTheme.typography.labelMedium.fontFamily,
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    color = if (isCurrent) palette.accent else palette.secondaryText
                                                )
                                                if (activeNetworks.size > 1) {
                                                    IconButton(
                                                        onClick = { onRemoveNetwork(net.id) },
                                                        modifier = Modifier.size(30.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Delete,
                                                            contentDescription = "Remove network",
                                                            tint = palette.secondaryText,
                                                            modifier = Modifier.size(16.dp)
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

                    "discover" -> {
                        item(key = "wallet_discover_dapps") {
                            WalletGlassCard(palette = palette) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Trending DApps",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = palette.primaryText
                                        )
                                        Text(
                                            text = "EIP-6963",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = palette.accent
                                        )
                                    }
                                    listOf(
                                        Triple("Uniswap", "Swap tokens with deep liquidity", "https://app.uniswap.org"),
                                        Triple("OpenSea", "Buy and sell NFTs", "https://opensea.io"),
                                        Triple("PancakeSwap", "BNB Smart Chain DEX", "https://pancakeswap.finance"),
                                        Triple("Lido", "Liquid staking for ETH", "https://stake.lido.fi"),
                                        Triple("Aave", "Lending & borrowing", "https://app.aave.com"),
                                        Triple("Galxe", "Web3 quests & testnets", "https://app.galxe.com")
                                    ).forEachIndexed { idx, (title, sub, url) ->
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                color = if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF0A1E3D).copy(alpha = 0.06f),
                                                modifier = Modifier.padding(horizontal = 18.dp)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenInBrowser(url) }
                                                .padding(horizontal = 18.dp, vertical = 13.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = palette.primaryText
                                                )
                                                Text(
                                                    text = sub,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.secondaryText
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.14f))
                                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                            ) {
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
                        }

                        item(key = "wallet_reset_section") {
                            TextButton(
                                onClick = { showWipeConfirm = true },
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = StatusDangerRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Reset Local Vault",
                                    color = StatusDangerRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddNetworkModal && walletState.isUnlocked) {
        AddCustomNetworkModal(
            palette = palette,
            onSaveNetwork = { name, rpcUrl, chainId, symbol, explorer, isTestnet ->
                showAllChains = false
                onAddCustomNetwork(name, rpcUrl, chainId, symbol, explorer, isTestnet)
            },
            onDismiss = { showAddNetworkModal = false }
        )
    }

    // Receive Modal (QR Code + Bee icon + Address + Copy)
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

    // Send Modal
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
            .clip(RoundedCornerShape(26.dp))
            .background(palette.cardSurface)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
    ) {
        content()
    }
}

@Composable
private fun WalletCircleActionButton(
    label: String,
    palette: WalletGlassPalette,
    isPrimary: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(
                    if (isPrimary) palette.accent else palette.cardSurface
                )
                .border(
                    width = 1.dp,
                    color = if (isPrimary) palette.accent else palette.cardBorder,
                    shape = CircleShape
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = palette.primaryText,
            maxLines = 1
        )
    }
}

@Composable
private fun TokenListRow(
    token: WalletTokenAsset,
    networkId: String,
    unitUsdPrice: Double,
    palette: WalletGlassPalette,
    onTapToSend: () -> Unit,
    onDeleteCustom: (() -> Unit)?
) {
    val cleanAmount = remember(token.formattedBalance) {
        token.formattedBalance
            .replace(",", "")
            .removePrefix("<")
            .trim()
            .toDoubleOrNull() ?: 0.0
    }
    val rowUsdText = remember(cleanAmount, unitUsdPrice) {
        val usdVal = cleanAmount * unitUsdPrice
        when {
            usdVal <= 0.0 -> "$0.00"
            usdVal < 0.01 -> "<$0.01"
            else -> String.format(java.util.Locale.US, "$%.2f", usdVal)
        }
    }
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
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CryptoLogoBadge(
            logoUrl = tokenLogoUrl(token, networkId),
            fallbackSymbol = token.symbol,
            accentColor = avatarColor,
            size = 42.dp
        )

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
                text = "${token.formattedBalance} ${token.symbol}",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold
                ),
                color = palette.primaryText
            )
            Text(
                text = rowUsdText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMono
                ),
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

private const val TW_ASSETS_BASE = "https://raw.githubusercontent.com/trustwallet/assets/master/blockchains"

private fun trustWalletChainSlug(networkId: String): String = when (networkId) {
    "eip155:1", "eip155:11155111" -> "ethereum"
    "eip155:56" -> "smartchain"
    "eip155:137" -> "polygon"
    "eip155:42161" -> "arbitrum"
    "eip155:8453" -> "base"
    "solana:mainnet", "solana:devnet" -> "solana"
    else -> "ethereum"
}

private fun networkLogoUrl(networkId: String): String {
    val slug = trustWalletChainSlug(networkId)
    return "$TW_ASSETS_BASE/$slug/info/logo.png"
}

private fun tokenLogoUrl(token: WalletTokenAsset, networkId: String): String {
    if (token.isNative) {
        return networkLogoUrl(networkId)
    }
    return when (token.symbol.uppercase()) {
        "ETH", "SEPOLIAETH" -> "$TW_ASSETS_BASE/ethereum/info/logo.png"
        "BNB" -> "$TW_ASSETS_BASE/smartchain/info/logo.png"
        "POL", "MATIC" -> "$TW_ASSETS_BASE/polygon/info/logo.png"
        "ARB" -> "$TW_ASSETS_BASE/arbitrum/info/logo.png"
        "SOL" -> "$TW_ASSETS_BASE/solana/info/logo.png"
        "USDT" -> "$TW_ASSETS_BASE/ethereum/assets/0xdAC17F958D2ee523a2206206994597C13D831ec7/logo.png"
        "USDC" -> "$TW_ASSETS_BASE/ethereum/assets/0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48/logo.png"
        "WETH" -> "$TW_ASSETS_BASE/ethereum/assets/0xC02aaA39b223FE8D0A0e5C4F27eAD9083C756Cc2/logo.png"
        "WBNB" -> "$TW_ASSETS_BASE/smartchain/assets/0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c/logo.png"
        "WPOL", "WMATIC" -> "$TW_ASSETS_BASE/polygon/assets/0x0d500B1d8E8eF31E21C99d1Db9A6444d3ADf1270/logo.png"
        "WBTC" -> "$TW_ASSETS_BASE/ethereum/assets/0x2260FAC5E5542a773Aa44fBCfeDf7C193bc2C599/logo.png"
        "DAI" -> "$TW_ASSETS_BASE/ethereum/assets/0x6B175474E89094C44Da98b954EedeAC495271d0F/logo.png"
        "LINK" -> "$TW_ASSETS_BASE/ethereum/assets/0x514910771AF9Ca656af840dff83E8264EcF986CA/logo.png"
        "UNI" -> "$TW_ASSETS_BASE/ethereum/assets/0x1f9840a85d5aF5bf1D1762F925BDADdC4201F984/logo.png"
        "AAVE" -> "$TW_ASSETS_BASE/ethereum/assets/0x7Fc66500c84A76Ad7e9c93437bFc5Ac33E2DDaE9/logo.png"
        "CAKE" -> "$TW_ASSETS_BASE/smartchain/assets/0x0E09FaBB73Bd3Ade0a17ECC321fD13a19e81cE82/logo.png"
        "LDO" -> "$TW_ASSETS_BASE/ethereum/assets/0x5A98FcBEA516Cf06857215779Fd812CA3beF1B32/logo.png"
        "SHIB" -> "$TW_ASSETS_BASE/ethereum/assets/0x95aD61b0a150d79219dCF64E1E6Cc01f0B64C4cE/logo.png"
        "PEPE" -> "$TW_ASSETS_BASE/ethereum/assets/0x6982508145454Ce325dDbE47a25d4ec3d2311933/logo.png"
        else -> {
            val contract = token.contractAddress?.takeIf { it.isNotBlank() }
            if (contract != null) {
                val slug = trustWalletChainSlug(networkId)
                "$TW_ASSETS_BASE/$slug/assets/$contract/logo.png"
            } else {
                networkLogoUrl(networkId)
            }
        }
    }
}

@Composable
private fun CryptoLogoBadge(
    logoUrl: String,
    fallbackSymbol: String,
    accentColor: Color,
    size: androidx.compose.ui.unit.Dp
) {
    val fallbackContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.20f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = fallbackSymbol.take(3).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (size.value * 0.28f).coerceIn(7f, 12f).sp
                ),
                color = accentColor,
                maxLines = 1
            )
        }
    }

    SubcomposeAsyncImage(
        model = logoUrl,
        contentDescription = fallbackSymbol,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.88f)),
        loading = { fallbackContent() },
        error = { fallbackContent() }
    )
}
