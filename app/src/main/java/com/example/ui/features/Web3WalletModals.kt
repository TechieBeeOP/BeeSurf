package com.example.ui.features

import androidx.compose.foundation.Canvas
import com.example.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusDangerRed
import com.example.ui.theme.StatusSecureGreen
import com.example.viewmodel.Erc20LookupUiState
import com.example.viewmodel.SendTxUiState
import com.example.wallet.ChainFamily
import com.example.wallet.QrCodeEncoder
import com.example.wallet.WalletTokenAsset
import com.example.wallet.Web3CryptoEngine
import com.example.wallet.Web3Network
import com.example.wallet.Web3RpcClient
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

/**
 * Adaptive Glassmorphism palette strictly honoring Light/White Mode and Dark Mode contrast specs:
 * - Light Mode: #F5F7FA bg, #FFFFFF@80% glass card with #E2E8F0 border, #0F172A primary text.
 * - Dark Mode: #0B0E14 bg, #161B26@80% glass card with #FFFFFF@10% border, #F8FAFC primary text.
 */
data class WalletGlassPalette(
    val isDark: Boolean,
    val background: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val cardBorder: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val pillBg: Color,
    val accent: Color,
    val onAccent: Color
) {
    companion object {
        fun forMode(isDark: Boolean, accent: Color): WalletGlassPalette {
            return if (isDark) {
                WalletGlassPalette(
                    isDark = true,
                    background = Color(0xFF040A1E),
                    cardSurface = Color(0xFF0D1D42).copy(alpha = 0.72f),
                    elevatedSurface = Color(0xFF0E1F47),
                    cardBorder = Color(0xFF7DD3FC).copy(alpha = 0.22f),
                    primaryText = Color(0xFFF8FAFC),
                    secondaryText = Color(0xFFA9CFFF).copy(alpha = 0.78f),
                    pillBg = Color(0xFF162B5A).copy(alpha = 0.78f),
                    accent = Color(0xFF2E7CFF),
                    onAccent = Color.White
                )
            } else {
                WalletGlassPalette(
                    isDark = false,
                    background = Color(0xFFEAF4FF),
                    cardSurface = Color(0xFFFFFFFF).copy(alpha = 0.78f),
                    elevatedSurface = Color(0xFFF7FBFF),
                    cardBorder = Color(0xFFFFFFFF).copy(alpha = 0.92f),
                    primaryText = Color(0xFF0A1E3D),
                    secondaryText = Color(0xFF5A7499),
                    pillBg = Color(0xFFFFFFFF).copy(alpha = 0.68f),
                    accent = Color(0xFF0A84FF),
                    onAccent = Color.White
                )
            }
        }
    }
}

@Composable
fun walletTextFieldColors(palette: WalletGlassPalette) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = palette.primaryText,
    unfocusedTextColor = palette.primaryText,
    focusedBorderColor = palette.accent,
    unfocusedBorderColor = palette.cardBorder,
    focusedLabelColor = palette.accent,
    unfocusedLabelColor = palette.secondaryText,
    cursorColor = palette.accent,
    focusedContainerColor = if (palette.isDark) Color(0xFF101520) else Color(0xFFF8FAFC),
    unfocusedContainerColor = if (palette.isDark) Color(0xFF101520) else Color(0xFFF8FAFC)
)

@Composable
fun WalletQrCodeCanvas(
    content: String,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp
) {
    val matrix = remember(content) {
        runCatching { QrCodeEncoder.encode(content) }.getOrNull()
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(18.dp))
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        if (matrix == null) {
            Text(
                text = "QR unavailable",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF0F172A)
            )
        } else {
            Canvas(modifier = Modifier.size(size - 28.dp)) {
                val modules = matrix.size
                val cellSize = this.size.width / modules.toFloat()
                drawRect(color = Color.White, size = this.size)
                for (y in 0 until modules) {
                    for (x in 0 until modules) {
                        if (matrix.get(x, y)) {
                            drawRect(
                                color = Color(0xFF0A1E3D),
                                topLeft = Offset(x * cellSize, y * cellSize),
                                size = Size(cellSize + 0.5f, cellSize + 0.5f)
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(3.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_beesurf_wallet_bee),
                    contentDescription = "BeeSurf Wallet",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                )
            }
        }
    }
}

@Composable
fun ReceiveWalletModal(
    palette: WalletGlassPalette,
    network: Web3Network,
    accountLabel: String,
    address: String,
    onOpenExplorer: (String) -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(palette.elevatedSurface)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .padding(20.dp)
                .testTag("wallet_receive_modal"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Receive ${network.symbol}",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = palette.primaryText
                    )
                    Text(
                        text = "$accountLabel • ${network.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.secondaryText
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Receive", tint = palette.primaryText)
                }
            }

            if (address.isNotBlank()) {
                WalletQrCodeCanvas(content = address, size = 216.dp)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.pillBg)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(address))
                            onNotify("Wallet address copied")
                        }
                        .padding(12.dp)
                ) {
                    Text(
                        text = address,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMono,
                            lineHeight = 18.sp
                        ),
                        color = palette.primaryText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = "Only send ${network.name} (${network.symbol} or compatible tokens) to this address.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenExplorer("${network.explorerBaseUrl}$address")
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.OPEN_EXTERNAL,
                            tint = palette.accent,
                            contentDescription = null,
                            size = 16.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Explorer", color = palette.primaryText)
                    }
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(address))
                            onNotify("Wallet address copied")
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("wallet_receive_copy_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent
                        )
                    ) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.DUPLICATE,
                            tint = palette.onAccent,
                            contentDescription = null,
                            size = 16.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Address", fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                Text(
                    text = "This watch-only account does not have an address for ${network.name}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusDangerRed,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun AddCustomTokenModal(
    palette: WalletGlassPalette,
    network: Web3Network,
    lookupState: Erc20LookupUiState,
    onLookupMetadata: (String) -> Unit,
    onClearLookup: () -> Unit,
    onSaveToken: (contractAddress: String, symbol: String, name: String, decimals: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var contractInput by remember { mutableStateOf("") }
    var symbolInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var decimalsInput by remember { mutableStateOf("18") }

    LaunchedEffect(lookupState.metadata) {
        lookupState.metadata?.let { meta ->
            symbolInput = meta.symbol
            nameInput = meta.name
            decimalsInput = meta.decimals.toString()
        }
    }

    val isValidContract = Web3CryptoEngine.isValidEvmAddress(contractInput)
    val parsedDecimals = decimalsInput.toIntOrNull()?.coerceIn(0, 36)

    Dialog(
        onDismissRequest = {
            onClearLookup()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(palette.elevatedSurface)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .padding(20.dp)
                .verticalScroll(rememberScrollState())
                .testTag("wallet_add_token_modal"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Add Custom Token",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = palette.primaryText
                    )
                    Text(
                        text = "ERC-20 on ${network.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.secondaryText
                    )
                }
                IconButton(onClick = {
                    onClearLookup()
                    onDismiss()
                }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Add Token", tint = palette.primaryText)
                }
            }

            if (network.family != ChainFamily.EVM) {
                Text(
                    text = "Switch to an EVM network (Ethereum, BNB Smart Chain, Polygon, Arbitrum, or Base) to import ERC-20 tokens.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondaryText
                )
            } else {
                OutlinedTextField(
                    value = contractInput,
                    onValueChange = { contractInput = it.trim() },
                    label = { Text("Token Contract Address (0x...)") },
                    singleLine = true,
                    colors = walletTextFieldColors(palette),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                    modifier = Modifier.fillMaxWidth().testTag("wallet_add_token_contract_input")
                )

                OutlinedButton(
                    onClick = { onLookupMetadata(contractInput) },
                    enabled = isValidContract && !lookupState.isLoading,
                    modifier = Modifier.fillMaxWidth().height(46.dp).testTag("wallet_fetch_token_meta_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (lookupState.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Fetching symbol & decimals from RPC...", color = palette.primaryText)
                    } else {
                        Text("Auto-Fetch Metadata via Live RPC", color = palette.accent, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (!lookupState.error.isNullOrBlank()) {
                    Text(
                        text = lookupState.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusDangerRed
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = symbolInput,
                        onValueChange = { symbolInput = it.uppercase().take(16) },
                        label = { Text("Symbol") },
                        placeholder = { Text("e.g. LINK") },
                        singleLine = true,
                        colors = walletTextFieldColors(palette),
                        modifier = Modifier.weight(1f).testTag("wallet_add_token_symbol_input")
                    )
                    OutlinedTextField(
                        value = decimalsInput,
                        onValueChange = { decimalsInput = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Decimals") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = walletTextFieldColors(palette),
                        modifier = Modifier.width(110.dp).testTag("wallet_add_token_decimals_input")
                    )
                }

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(40) },
                    label = { Text("Token Name (Optional)") },
                    placeholder = { Text("e.g. Chainlink") },
                    singleLine = true,
                    colors = walletTextFieldColors(palette),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        onSaveToken(
                            contractInput,
                            symbolInput,
                            nameInput.ifBlank { symbolInput },
                            parsedDecimals ?: 18
                        )
                        onDismiss()
                    },
                    enabled = isValidContract && symbolInput.isNotBlank() && parsedDecimals != null,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wallet_save_token_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent
                    )
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Custom Token", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun SendAssetModal(
    palette: WalletGlassPalette,
    network: Web3Network,
    tokens: List<WalletTokenAsset>,
    initialTokenId: String?,
    isWatchOnly: Boolean,
    sendTxState: SendTxUiState,
    onEstimateGas: (token: WalletTokenAsset, toAddress: String, amountText: String) -> Unit,
    onConfirmSend: (token: WalletTokenAsset, toAddress: String, amountText: String) -> Unit,
    onOpenExplorerTx: (String) -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedTokenId by remember(initialTokenId, tokens) {
        mutableStateOf(
            initialTokenId?.takeIf { id -> tokens.any { it.id == id } }
                ?: tokens.firstOrNull()?.id.orEmpty()
        )
    }
    val selectedToken = tokens.firstOrNull { it.id == selectedTokenId } ?: tokens.firstOrNull()

    var recipientInput by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }

    // Fetch live gas estimate whenever asset or valid recipient changes
    LaunchedEffect(selectedToken?.id, recipientInput) {
        if (selectedToken != null && network.family == ChainFamily.EVM) {
            onEstimateGas(selectedToken, recipientInput, amountInput.ifBlank { "0" })
        }
    }

    val isValidRecipient = Web3CryptoEngine.isValidEvmAddress(recipientInput)
    val parsedRawAmount = selectedToken?.let { Web3RpcClient.parseUserAmountToRaw(amountInput, it.decimals) }
    val hasEnoughBalance = selectedToken != null && parsedRawAmount != null &&
        parsedRawAmount > BigInteger.ZERO && parsedRawAmount <= selectedToken.rawBalance

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 470.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(palette.elevatedSurface)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .padding(20.dp)
                .verticalScroll(rememberScrollState())
                .testTag("wallet_send_modal"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Send Assets",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = palette.primaryText
                    )
                    Text(
                        text = network.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.secondaryText
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Send", tint = palette.primaryText)
                }
            }

            if (sendTxState.txHash != null) {
                // Transaction Broadcast Confirmation Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(StatusSecureGreen.copy(alpha = 0.12f))
                        .border(1.dp, StatusSecureGreen.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(StatusSecureGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                    Text(
                        text = "Transaction Broadcast!",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.primaryText
                    )
                    Text(
                        text = sendTxState.txHash,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = palette.secondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(sendTxState.txHash))
                                onNotify("Transaction hash copied")
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Copy Hash", color = palette.primaryText)
                        }
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenExplorerTx("${network.explorerTxBaseUrl}${sendTxState.txHash}")
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            )
                        ) {
                            Text("View Explorer")
                        }
                    }
                }
            } else if (network.family != ChainFamily.EVM) {
                Text(
                    text = "Local signed transaction broadcast currently supports EVM networks (Ethereum, BNB Smart Chain, Polygon, Arbitrum, Base, Sepolia).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondaryText
                )
            } else if (isWatchOnly) {
                Text(
                    text = "This account is Watch-Only and has no private key stored locally. Import a recovery phrase or private key to sign and send transactions.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusDangerRed
                )
            } else if (selectedToken != null) {
                // Asset Picker
                Text(
                    text = "Select Asset",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.secondaryText
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tokens, key = { it.id }) { asset ->
                        val isSelected = asset.id == selectedToken.id
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) palette.accent.copy(alpha = 0.16f) else palette.pillBg)
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) palette.accent else palette.cardBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    selectedTokenId = asset.id
                                    amountInput = ""
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = asset.symbol,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (isSelected) palette.accent else palette.primaryText
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = asset.formattedBalance,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = palette.secondaryText
                            )
                        }
                    }
                }

                // Recipient Address
                OutlinedTextField(
                    value = recipientInput,
                    onValueChange = { recipientInput = it.trim() },
                    label = { Text("Recipient Address (0x...)") },
                    singleLine = true,
                    colors = walletTextFieldColors(palette),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                    isError = recipientInput.isNotEmpty() && !isValidRecipient,
                    modifier = Modifier.fillMaxWidth().testTag("wallet_send_recipient_input")
                )

                // Amount + Max Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { next ->
                            if (next.isEmpty() || next.matches(Regex("^\\d*\\.?\\d*$"))) {
                                amountInput = next
                            }
                        },
                        label = { Text("Amount (${selectedToken.symbol})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = walletTextFieldColors(palette),
                        modifier = Modifier.weight(1f).testTag("wallet_send_amount_input")
                    )
                    TextButton(
                        onClick = {
                            val maxRaw = if (selectedToken.isNative) {
                                val feeReserve = sendTxState.gasEstimate?.estimatedFeeWei ?: BigInteger.ZERO
                                selectedToken.rawBalance.subtract(feeReserve).max(BigInteger.ZERO)
                            } else {
                                selectedToken.rawBalance
                            }
                            if (maxRaw > BigInteger.ZERO) {
                                val bd = BigDecimal(maxRaw)
                                    .divide(BigDecimal.TEN.pow(selectedToken.decimals), selectedToken.decimals.coerceAtMost(8), RoundingMode.DOWN)
                                    .stripTrailingZeros()
                                amountInput = bd.toPlainString()
                            } else {
                                amountInput = "0"
                            }
                        },
                        modifier = Modifier
                            .height(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accent.copy(alpha = 0.14f))
                            .testTag("wallet_send_max_button")
                    ) {
                        Text("MAX", fontWeight = FontWeight.Bold, color = palette.accent)
                    }
                }

                Text(
                    text = "Available: ${selectedToken.formattedBalance} ${selectedToken.symbol}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = palette.secondaryText
                )

                // Live Gas Estimate Banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.pillBg)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Estimated Network Fee",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.secondaryText
                        )
                        val gasText = when {
                            sendTxState.isEstimatingGas -> "Estimating via RPC..."
                            sendTxState.gasEstimate != null ->
                                "${sendTxState.gasEstimate.estimatedFeeFormatted} (${sendTxState.gasEstimate.gasPriceGweiFormatted})"
                            else -> "Tap Estimate or enter address"
                        }
                        Text(
                            text = gasText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.primaryText
                        )
                    }
                    TextButton(
                        onClick = { onEstimateGas(selectedToken, recipientInput, amountInput.ifBlank { "0" }) },
                        enabled = !sendTxState.isEstimatingGas
                    ) {
                        Text("Refresh Gas", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (!sendTxState.error.isNullOrBlank()) {
                    Text(
                        text = sendTxState.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusDangerRed
                    )
                }

                var showPinConfirm by remember { mutableStateOf(false) }
                var confirmPinInput by remember { mutableStateOf("") }
                var confirmPinError by remember { mutableStateOf<String?>(null) }
                val sendCtx = androidx.compose.ui.platform.LocalContext.current

                if (showPinConfirm) {
                    AlertDialog(
                        onDismissRequest = {
                            showPinConfirm = false
                            confirmPinInput = ""
                            confirmPinError = null
                        },
                        containerColor = palette.cardSurface,
                        titleContentColor = palette.primaryText,
                        textContentColor = palette.secondaryText,
                        title = { Text("Confirm Transaction PIN", fontWeight = FontWeight.Bold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Enter your wallet PIN to send $amountInput ${selectedToken.symbol}.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                OutlinedTextField(
                                    value = confirmPinInput,
                                    onValueChange = {
                                        if (it.length <= 12) {
                                            confirmPinInput = it
                                            confirmPinError = null
                                        }
                                    },
                                    label = { Text("Wallet PIN") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (!confirmPinError.isNullOrBlank()) {
                                    Text(confirmPinError!!, color = StatusDangerRed, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val err = com.example.wallet.Web3KeyVault(sendCtx).verifyPinForAction(confirmPinInput)
                                    if (err == null) {
                                        showPinConfirm = false
                                        confirmPinInput = ""
                                        confirmPinError = null
                                        onConfirmSend(selectedToken, recipientInput, amountInput)
                                    } else {
                                        confirmPinError = err
                                    }
                                },
                                enabled = confirmPinInput.length >= 4,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Text("Confirm & Send")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                showPinConfirm = false
                                confirmPinInput = ""
                                confirmPinError = null
                            }) {
                                Text("Cancel", color = palette.secondaryText)
                            }
                        }
                    )
                }

                Button(
                    onClick = {
                        confirmPinInput = ""
                        confirmPinError = null
                        showPinConfirm = true
                    },
                    enabled = isValidRecipient && hasEnoughBalance && !sendTxState.isSending,
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("wallet_send_confirm_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent
                    )
                ) {
                    if (sendTxState.isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = palette.onAccent
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Signing & Broadcasting...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign & Send ${selectedToken.symbol}", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun AddCustomNetworkModal(
    palette: WalletGlassPalette,
    onSaveNetwork: (
        name: String,
        rpcUrl: String,
        chainId: Long,
        symbol: String,
        explorerBaseUrl: String,
        isTestnet: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var nameInput by remember { mutableStateOf("") }
    var rpcInput by remember { mutableStateOf("https://") }
    var chainIdInput by remember { mutableStateOf("") }
    var symbolInput by remember { mutableStateOf("") }
    var explorerInput by remember { mutableStateOf("") }
    var isTestnet by remember { mutableStateOf(false) }

    val parsedChainId = chainIdInput.toLongOrNull() ?: 0L
    val isValidRpc = com.example.wallet.SupportedWeb3Networks.isValidRpcUrl(rpcInput)
    val canSave = nameInput.isNotBlank() && isValidRpc && parsedChainId > 0L && symbolInput.isNotBlank()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(palette.elevatedSurface)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .padding(20.dp)
                .verticalScroll(rememberScrollState())
                .testTag("wallet_add_network_modal"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Add Custom Network",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = palette.primaryText
                    )
                    Text(
                        text = "Any EVM Mainnet or Testnet (HTTPS RPC)",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.secondaryText
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = palette.primaryText)
                }
            }

            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it.take(40) },
                label = { Text("Network Name") },
                placeholder = { Text("e.g. Optimism Mainnet") },
                singleLine = true,
                colors = walletTextFieldColors(palette),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = rpcInput,
                onValueChange = { rpcInput = it.trim() },
                label = { Text("RPC URL (https://...)") },
                isError = rpcInput.isNotBlank() && !isValidRpc,
                singleLine = true,
                colors = walletTextFieldColors(palette),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = chainIdInput,
                    onValueChange = { chainIdInput = it.filter { c -> c.isDigit() }.take(12) },
                    label = { Text("Chain ID") },
                    placeholder = { Text("e.g. 10") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = walletTextFieldColors(palette),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = symbolInput,
                    onValueChange = { symbolInput = it.uppercase().take(12) },
                    label = { Text("Symbol") },
                    placeholder = { Text("ETH") },
                    singleLine = true,
                    colors = walletTextFieldColors(palette),
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = explorerInput,
                onValueChange = { explorerInput = it.trim() },
                label = { Text("Explorer URL (Optional)") },
                placeholder = { Text("https://optimistic.etherscan.io/address/") },
                singleLine = true,
                colors = walletTextFieldColors(palette),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isTestnet = !isTestnet }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Mark as Testnet", color = palette.primaryText, style = MaterialTheme.typography.bodyMedium)
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isTestnet) palette.accent else palette.pillBg)
                        .border(1.dp, if (isTestnet) palette.accent else palette.cardBorder, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isTestnet) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Button(
                onClick = {
                    onSaveNetwork(nameInput, rpcInput, parsedChainId, symbolInput, explorerInput, isTestnet)
                    onDismiss()
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                )
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Network", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
