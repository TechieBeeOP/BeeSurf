package com.example.wallet

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.util.concurrent.TimeUnit

enum class ChainFamily { EVM, SOLANA }

data class Web3Network(
    val id: String,
    val name: String,
    val symbol: String,
    val family: ChainFamily,
    val chainId: Long,
    val chainIdHex: String,
    val defaultRpcUrl: String,
    val explorerBaseUrl: String,
    val explorerTxBaseUrl: String,
    val isTestnet: Boolean = false,
    val isCustom: Boolean = false
)

object SupportedWeb3Networks {
    val builtIn: List<Web3Network> = listOf(
        Web3Network(
            id = "eip155:1",
            name = "Ethereum Mainnet",
            symbol = "ETH",
            family = ChainFamily.EVM,
            chainId = 1L,
            chainIdHex = "0x1",
            defaultRpcUrl = "https://ethereum-rpc.publicnode.com",
            explorerBaseUrl = "https://etherscan.io/address/",
            explorerTxBaseUrl = "https://etherscan.io/tx/"
        ),
        Web3Network(
            id = "eip155:56",
            name = "BNB Smart Chain",
            symbol = "BNB",
            family = ChainFamily.EVM,
            chainId = 56L,
            chainIdHex = "0x38",
            defaultRpcUrl = "https://bsc-rpc.publicnode.com",
            explorerBaseUrl = "https://bscscan.com/address/",
            explorerTxBaseUrl = "https://bscscan.com/tx/"
        ),
        Web3Network(
            id = "eip155:137",
            name = "Polygon PoS",
            symbol = "POL",
            family = ChainFamily.EVM,
            chainId = 137L,
            chainIdHex = "0x89",
            defaultRpcUrl = "https://polygon-bor-rpc.publicnode.com",
            explorerBaseUrl = "https://polygonscan.com/address/",
            explorerTxBaseUrl = "https://polygonscan.com/tx/"
        ),
        Web3Network(
            id = "eip155:42161",
            name = "Arbitrum One",
            symbol = "ETH",
            family = ChainFamily.EVM,
            chainId = 42161L,
            chainIdHex = "0xa4b1",
            defaultRpcUrl = "https://arbitrum-one-rpc.publicnode.com",
            explorerBaseUrl = "https://arbiscan.io/address/",
            explorerTxBaseUrl = "https://arbiscan.io/tx/"
        ),
        Web3Network(
            id = "eip155:8453",
            name = "Base Mainnet",
            symbol = "ETH",
            family = ChainFamily.EVM,
            chainId = 8453L,
            chainIdHex = "0x2105",
            defaultRpcUrl = "https://base-rpc.publicnode.com",
            explorerBaseUrl = "https://basescan.org/address/",
            explorerTxBaseUrl = "https://basescan.org/tx/"
        ),
        Web3Network(
            id = "eip155:11155111",
            name = "Ethereum Sepolia",
            symbol = "SepoliaETH",
            family = ChainFamily.EVM,
            chainId = 11155111L,
            chainIdHex = "0xaa36a7",
            defaultRpcUrl = "https://ethereum-sepolia-rpc.publicnode.com",
            explorerBaseUrl = "https://sepolia.etherscan.io/address/",
            explorerTxBaseUrl = "https://sepolia.etherscan.io/tx/",
            isTestnet = true
        ),
        Web3Network(
            id = "solana:mainnet",
            name = "Solana Mainnet",
            symbol = "SOL",
            family = ChainFamily.SOLANA,
            chainId = 0L,
            chainIdHex = "solana-mainnet",
            defaultRpcUrl = "https://api.mainnet-beta.solana.com",
            explorerBaseUrl = "https://explorer.solana.com/address/",
            explorerTxBaseUrl = "https://explorer.solana.com/tx/"
        ),
        Web3Network(
            id = "solana:devnet",
            name = "Solana Devnet",
            symbol = "SOL",
            family = ChainFamily.SOLANA,
            chainId = 0L,
            chainIdHex = "solana-devnet",
            defaultRpcUrl = "https://api.devnet.solana.com",
            explorerBaseUrl = "https://explorer.solana.com/address/",
            explorerTxBaseUrl = "https://explorer.solana.com/tx/",
            isTestnet = true
        )
    )

    @Volatile
    private var customNetworks: List<Web3Network> = emptyList()

    @Volatile
    private var hiddenNetworkIds: Set<String> = emptySet()

    val all: List<Web3Network>
        get() = (builtIn + customNetworks).filterNot { it.id in hiddenNetworkIds }.ifEmpty { listOf(builtIn.first()) }

    val allIncludingHidden: List<Web3Network>
        get() = builtIn + customNetworks

    fun getCustomNetworks(): List<Web3Network> = customNetworks
    fun getHiddenNetworkIds(): Set<String> = hiddenNetworkIds

    fun syncState(custom: List<Web3Network>, hiddenIds: Set<String>) {
        customNetworks = custom
        hiddenNetworkIds = hiddenIds
    }

    fun isValidRpcUrl(url: String): Boolean {
        val trimmed = url.trim().lowercase()
        if (trimmed.startsWith("https://")) return true
        return trimmed.startsWith("http://localhost") || trimmed.startsWith("http://127.0.0.1")
    }

    fun serializeCustomNetworks(list: List<Web3Network>): String {
        val arr = JSONArray()
        list.forEach { n ->
            arr.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("name", n.name)
                    put("symbol", n.symbol)
                    put("chainId", n.chainId)
                    put("defaultRpcUrl", n.defaultRpcUrl)
                    put("explorerBaseUrl", n.explorerBaseUrl)
                    put("explorerTxBaseUrl", n.explorerTxBaseUrl)
                    put("isTestnet", n.isTestnet)
                }
            )
        }
        return arr.toString()
    }

    fun parseCustomNetworks(jsonStr: String): List<Web3Network> {
        return try {
            val arr = JSONArray(jsonStr)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val cid = o.optLong("chainId", 0L)
                    if (cid <= 0L) continue
                    val rpc = o.optString("defaultRpcUrl").trim()
                    if (!isValidRpcUrl(rpc)) continue
                    val exp = o.optString("explorerBaseUrl").trim()
                    val expTx = o.optString("explorerTxBaseUrl").trim().ifBlank { exp }
                    add(
                        Web3Network(
                            id = o.optString("id").ifBlank { "eip155:$cid" },
                            name = o.optString("name").ifBlank { "Chain $cid" },
                            symbol = o.optString("symbol").ifBlank { "ETH" },
                            family = ChainFamily.EVM,
                            chainId = cid,
                            chainIdHex = "0x${cid.toString(16)}",
                            defaultRpcUrl = rpc,
                            explorerBaseUrl = exp,
                            explorerTxBaseUrl = expTx,
                            isTestnet = o.optBoolean("isTestnet", false),
                            isCustom = true
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun byId(id: String): Web3Network =
        allIncludingHidden.firstOrNull { it.id == id } ?: all.first()
}

data class DefaultErc20Spec(
    val contractAddress: String,
    val symbol: String,
    val name: String,
    val decimals: Int
)

/**
 * Verified canonical ERC-20 token contracts pre-populated per EVM chain for live RPC balanceOf() checks.
 */
object DefaultErc20Tokens {
    fun forChain(chainId: String): List<DefaultErc20Spec> = when (chainId) {
        "eip155:1" -> listOf(
            DefaultErc20Spec("0xdAC17F958D2ee523a2206206994597C13D831ec7", "USDT", "Tether USD", 6),
            DefaultErc20Spec("0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48", "USDC", "USD Coin", 6),
            DefaultErc20Spec("0xC02aaA39b223FE8D0A0e5C4F27eAD9083C756Cc2", "WETH", "Wrapped Ether", 18)
        )
        "eip155:56" -> listOf(
            DefaultErc20Spec("0x55d398326f99059fF775485246999027B3197955", "USDT", "Tether USD (BSC)", 18),
            DefaultErc20Spec("0x8AC76a51cc950d9822D68b83fE1Ad97B32Cd580d", "USDC", "USD Coin (BSC)", 18),
            DefaultErc20Spec("0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", "WBNB", "Wrapped BNB", 18)
        )
        "eip155:137" -> listOf(
            DefaultErc20Spec("0xc2132D05D31c914a87C6611C10748AEb04B58e8F", "USDT", "Tether USD (PoS)", 6),
            DefaultErc20Spec("0x3c499c542cEF5E3811e1192ce70d8cC03d5c3359", "USDC", "USD Coin", 6),
            DefaultErc20Spec("0x0d500B1d8E8eF31E21C99d1Db9A6444d3ADf1270", "WPOL", "Wrapped POL", 18)
        )
        "eip155:42161" -> listOf(
            DefaultErc20Spec("0xFd086bC7CD5C481DCC9C85ebE478A1C0b69FCbb9", "USDT", "Tether USD", 6),
            DefaultErc20Spec("0xaf88d065e77c8cC2239327C5EDb3A432268e5831", "USDC", "USD Coin", 6),
            DefaultErc20Spec("0x912CE59144191C1204E64559FE8253a0e49E6548", "ARB", "Arbitrum", 18)
        )
        "eip155:8453" -> listOf(
            DefaultErc20Spec("0x833589fCD6eDb6E08f4c7C32D4f71b54bdA02913", "USDC", "USD Coin", 6),
            DefaultErc20Spec("0x4200000000000000000000000000000000000006", "WETH", "Wrapped Ether", 18)
        )
        "eip155:11155111" -> listOf(
            DefaultErc20Spec("0x1c7D4B196Cb0C7B01d743Fbc6116a902379C7238", "USDC", "USDC (Sepolia)", 6)
        )
        else -> emptyList()
    }
}

data class WalletTokenAsset(
    val id: String,
    val symbol: String,
    val name: String,
    val contractAddress: String?, // null for native gas coin
    val decimals: Int,
    val isNative: Boolean,
    val isCustom: Boolean,
    val rawBalance: BigInteger,
    val formattedBalance: String
)

data class Erc20TokenMetadata(
    val contractAddress: String,
    val symbol: String,
    val name: String,
    val decimals: Int
)

data class GasEstimateResult(
    val gasLimit: BigInteger,
    val gasPriceWei: BigInteger,
    val estimatedFeeWei: BigInteger,
    val estimatedFeeFormatted: String,
    val gasPriceGweiFormatted: String
)

data class OnChainTransactionItem(
    val signatureOrHash: String,
    val status: String,
    val timestampSeconds: Long?,
    val detail: String
)

data class LiveWalletTelemetry(
    val balanceFormatted: String,
    val rawNativeBalance: BigInteger,
    val symbol: String,
    val networkBlockOrSlot: String,
    val gasOrFeeHint: String,
    val gasPriceWei: BigInteger,
    val txCountOrNonce: Long,
    val tokens: List<WalletTokenAsset>,
    val recentTransactions: List<OnChainTransactionItem>,
    val rpcEndpointUsed: String,
    val fetchedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Live JSON-RPC client querying real EVM and Solana nodes via OkHttp.
 * Strictly returns live on-chain native balances, ERC-20 balanceOf() values, metadata, gas estimates,
 * and broadcasts locally-signed EIP-155 raw transactions via eth_sendRawTransaction.
 */
class Web3RpcClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchTelemetry(
        network: Web3Network,
        account: WalletAccount,
        customRpcUrl: String = "",
        customTokensForChain: List<CustomErc20Token> = emptyList()
    ): Result<LiveWalletTelemetry> = withContext(Dispatchers.IO) {
        val rpcUrl = resolveRpcUrl(network, customRpcUrl)
        try {
            when (network.family) {
                ChainFamily.EVM -> fetchEvmTelemetry(rpcUrl, network, account.evmAddress, customTokensForChain)
                ChainFamily.SOLANA -> fetchSolanaTelemetry(rpcUrl, network, account.solanaAddress)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun fetchEvmTelemetry(
        rpcUrl: String,
        network: Web3Network,
        address: String,
        customTokensForChain: List<CustomErc20Token>
    ): Result<LiveWalletTelemetry> = coroutineScope {
        if (address.isBlank()) {
            return@coroutineScope Result.failure(IllegalStateException("Active watch account has no EVM address"))
        }

        val balanceDeferred = async { postRpc(rpcUrl, "eth_getBalance", JSONArray().put(address).put("latest")).optString("result", "0x0") }
        val nonceDeferred = async { postRpc(rpcUrl, "eth_getTransactionCount", JSONArray().put(address).put("latest")).optString("result", "0x0") }
        val blockDeferred = async { postRpc(rpcUrl, "eth_blockNumber", JSONArray()).optString("result", "0x0") }
        val gasDeferred = async { postRpc(rpcUrl, "eth_gasPrice", JSONArray()).optString("result", "0x0") }

        val wei = parseHexBigInt(balanceDeferred.await())
        val nonce = parseHexBigInt(nonceDeferred.await()).toLong()
        val blockNum = parseHexBigInt(blockDeferred.await())
        val gasPriceWei = parseHexBigInt(gasDeferred.await())

        val nativeFormatted = formatTokenAmount(wei, 18, maxFractionDigits = 6)
        val gwei = BigDecimal(gasPriceWei).divide(BigDecimal("1000000000"), 2, RoundingMode.HALF_UP)

        val nativeAsset = WalletTokenAsset(
            id = "${network.id}:native",
            symbol = network.symbol,
            name = network.name,
            contractAddress = null,
            decimals = 18,
            isNative = true,
            isCustom = false,
            rawBalance = wei,
            formattedBalance = nativeFormatted
        )

        // Merge pre-populated major ERC-20 tokens + user custom tokens without duplicate contracts
        val defaultSpecs = DefaultErc20Tokens.forChain(network.id)
        val seenContracts = HashSet<String>()
        data class QueryTokenSpec(
            val contractAddress: String,
            val symbol: String,
            val name: String,
            val decimals: Int,
            val isCustom: Boolean
        )
        val allErc20Specs = buildList {
            defaultSpecs.forEach { d ->
                if (seenContracts.add(d.contractAddress.lowercase())) {
                    add(QueryTokenSpec(d.contractAddress, d.symbol, d.name, d.decimals, isCustom = false))
                }
            }
            customTokensForChain.forEach { c ->
                if (seenContracts.add(c.contractAddress.lowercase())) {
                    add(QueryTokenSpec(c.contractAddress, c.symbol, c.name, c.decimals, isCustom = true))
                }
            }
        }

        val balanceOfCallData = Web3CryptoEngine.encodeErc20BalanceOfData(address)
        val erc20Assets = allErc20Specs.map { spec ->
            async {
                val rawBal = runCatching {
                    val callObj = JSONObject().apply {
                        put("to", spec.contractAddress)
                        put("data", balanceOfCallData)
                    }
                    val resp = postRpc(rpcUrl, "eth_call", JSONArray().put(callObj).put("latest"))
                    parseHexBigInt(resp.optString("result", "0x0"))
                }.getOrDefault(BigInteger.ZERO)

                WalletTokenAsset(
                    id = "${network.id}:${spec.contractAddress.lowercase()}",
                    symbol = spec.symbol,
                    name = spec.name,
                    contractAddress = spec.contractAddress,
                    decimals = spec.decimals,
                    isNative = false,
                    isCustom = spec.isCustom,
                    rawBalance = rawBal,
                    formattedBalance = formatTokenAmount(rawBal, spec.decimals, maxFractionDigits = 6)
                )
            }
        }.awaitAll()

        Result.success(
            LiveWalletTelemetry(
                balanceFormatted = nativeFormatted,
                rawNativeBalance = wei,
                symbol = network.symbol,
                networkBlockOrSlot = "Block #$blockNum",
                gasOrFeeHint = "${gwei.stripTrailingZeros().toPlainString()} Gwei",
                gasPriceWei = gasPriceWei,
                txCountOrNonce = nonce,
                tokens = listOf(nativeAsset) + erc20Assets,
                recentTransactions = emptyList(),
                rpcEndpointUsed = rpcUrl
            )
        )
    }

    /**
     * Queries live ERC-20 symbol(), name(), and decimals() on-chain via eth_call.
     */
    suspend fun fetchErc20Metadata(
        network: Web3Network,
        contractAddress: String,
        customRpcUrl: String = ""
    ): Result<Erc20TokenMetadata> = withContext(Dispatchers.IO) {
        if (network.family != ChainFamily.EVM) {
            return@withContext Result.failure(IllegalArgumentException("Custom ERC-20 tokens are only supported on EVM networks"))
        }
        val cleanAddr = contractAddress.trim()
        if (!Web3CryptoEngine.isValidEvmAddress(cleanAddr)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid 0x contract address"))
        }
        val checksummed = Web3CryptoEngine.toEip55Checksum(cleanAddr)
        val rpcUrl = resolveRpcUrl(network, customRpcUrl)

        try {
            val symbolHex = callReadOnly(rpcUrl, checksummed, "0x95d89b41") // symbol()
            val nameHex = runCatching { callReadOnly(rpcUrl, checksummed, "0x06fdde03") }.getOrDefault("") // name()
            val decimalsHex = callReadOnly(rpcUrl, checksummed, "0x313ce567") // decimals()

            val symbol = decodeAbiString(symbolHex).trim()
            val name = decodeAbiString(nameHex).trim().ifBlank { symbol }
            val decimals = parseHexBigInt(decimalsHex).toInt().coerceIn(0, 36)

            if (symbol.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Contract did not return a standard ERC-20 symbol(). You can enter details manually.")
                )
            }
            Result.success(
                Erc20TokenMetadata(
                    contractAddress = checksummed,
                    symbol = symbol.take(16),
                    name = name.take(40),
                    decimals = decimals
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Estimates live gas limit and network fee for a native coin or ERC-20 token transfer.
     */
    suspend fun estimateGasAndFee(
        network: Web3Network,
        fromAddress: String,
        toAddress: String,
        token: WalletTokenAsset,
        amountRaw: BigInteger,
        customRpcUrl: String = ""
    ): Result<GasEstimateResult> = withContext(Dispatchers.IO) {
        if (network.family != ChainFamily.EVM) {
            return@withContext Result.failure(IllegalArgumentException("EVM send only supports EVM networks"))
        }
        val rpcUrl = resolveRpcUrl(network, customRpcUrl)
        try {
            val gasPriceHex = postRpc(rpcUrl, "eth_gasPrice", JSONArray()).optString("result", "0x0")
            val gasPriceWei = parseHexBigInt(gasPriceHex).max(BigInteger.valueOf(1_000_000_000L))

            val fallbackGas = if (token.isNative) BigInteger.valueOf(21_000L) else BigInteger.valueOf(65_000L)
            val estimatedGas = if (Web3CryptoEngine.isValidEvmAddress(toAddress) && amountRaw >= BigInteger.ZERO) {
                runCatching {
                    val txObj = JSONObject().apply {
                        put("from", fromAddress)
                        if (token.isNative) {
                            put("to", Web3CryptoEngine.toEip55Checksum(toAddress))
                            put("value", "0x${amountRaw.toString(16)}")
                        } else {
                            val dataBytes = Web3CryptoEngine.encodeErc20TransferData(toAddress, amountRaw)
                            put("to", token.contractAddress)
                            put("value", "0x0")
                            put("data", "0x" + with(Web3CryptoEngine) { dataBytes.toHexString() })
                        }
                    }
                    val resp = postRpc(rpcUrl, "eth_estimateGas", JSONArray().put(txObj))
                    val rawEst = parseHexBigInt(resp.optString("result", "0x0"))
                    // Add 15% safety headroom for ERC-20 transfers so transactions do not run out of gas
                    val buffered = if (token.isNative) rawEst else rawEst.multiply(BigInteger.valueOf(115)).divide(BigInteger.valueOf(100))
                    buffered.max(fallbackGas)
                }.getOrDefault(fallbackGas)
            } else {
                fallbackGas
            }

            val feeWei = estimatedGas.multiply(gasPriceWei)
            val feeFormatted = formatTokenAmount(feeWei, 18, maxFractionDigits = 6)
            val gwei = BigDecimal(gasPriceWei).divide(BigDecimal("1000000000"), 2, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString()

            Result.success(
                GasEstimateResult(
                    gasLimit = estimatedGas,
                    gasPriceWei = gasPriceWei,
                    estimatedFeeWei = feeWei,
                    estimatedFeeFormatted = "$feeFormatted ${network.symbol}",
                    gasPriceGweiFormatted = "$gwei Gwei"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches live pending nonce & gas parameters, signs an EIP-155 legacy transaction locally,
     * and broadcasts it via eth_sendRawTransaction. Returns the live on-chain transaction hash.
     */
    suspend fun sendSignedEvmTransaction(
        network: Web3Network,
        fromAddress: String,
        privateKeyHex: String,
        toAddress: String,
        token: WalletTokenAsset,
        amountRaw: BigInteger,
        gasEstimateOverride: GasEstimateResult? = null,
        customRpcUrl: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        if (network.family != ChainFamily.EVM) {
            return@withContext Result.failure(IllegalArgumentException("Transaction broadcast currently supports EVM networks"))
        }
        if (!Web3CryptoEngine.isValidEvmAddress(toAddress)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid recipient 0x address"))
        }
        if (amountRaw <= BigInteger.ZERO) {
            return@withContext Result.failure(IllegalArgumentException("Amount must be greater than zero"))
        }
        val rpcUrl = resolveRpcUrl(network, customRpcUrl)
        try {
            val nonceHex = postRpc(rpcUrl, "eth_getTransactionCount", JSONArray().put(fromAddress).put("pending"))
                .optString("result", "0x0")
            val nonce = parseHexBigInt(nonceHex)

            val gasInfo = gasEstimateOverride ?: estimateGasAndFee(
                network = network,
                fromAddress = fromAddress,
                toAddress = toAddress,
                token = token,
                amountRaw = amountRaw,
                customRpcUrl = customRpcUrl
            ).getOrThrow()

            val targetTo: String
            val valueWei: BigInteger
            val dataBytes: ByteArray

            if (token.isNative) {
                targetTo = Web3CryptoEngine.toEip55Checksum(toAddress)
                valueWei = amountRaw
                dataBytes = ByteArray(0)
            } else {
                targetTo = token.contractAddress
                    ?: return@withContext Result.failure(IllegalStateException("Missing ERC-20 contract address"))
                valueWei = BigInteger.ZERO
                dataBytes = Web3CryptoEngine.encodeErc20TransferData(toAddress, amountRaw)
            }

            val signedRawHex = Web3CryptoEngine.signLegacyEip155Transaction(
                nonce = nonce,
                gasPriceWei = gasInfo.gasPriceWei,
                gasLimit = gasInfo.gasLimit,
                toAddress = targetTo,
                valueWei = valueWei,
                dataBytes = dataBytes,
                chainId = network.chainId,
                privateKeyHex = privateKeyHex
            )

            val broadcastResp = postRpc(rpcUrl, "eth_sendRawTransaction", JSONArray().put(signedRawHex))
            val txHash = broadcastResp.optString("result", "")
            if (txHash.isBlank()) {
                return@withContext Result.failure(IllegalStateException("RPC node did not return a transaction hash"))
            }
            Result.success(txHash)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetchSolanaTelemetry(
        rpcUrl: String,
        network: Web3Network,
        address: String
    ): Result<LiveWalletTelemetry> {
        if (address.isBlank()) {
            return Result.failure(IllegalStateException("Active watch account has no Solana address"))
        }
        val balResp = postRpc(rpcUrl, "getBalance", JSONArray().put(address))
        val resultObj = balResp.optJSONObject("result")
        val lamports = resultObj?.optLong("value", 0L) ?: 0L
        val slot = resultObj?.optJSONObject("context")?.optLong("slot", 0L) ?: 0L

        val lamportsBig = BigInteger.valueOf(lamports)
        val sol = formatTokenAmount(lamportsBig, 9, maxFractionDigits = 6)

        val sigResp = postRpc(
            rpcUrl,
            "getSignaturesForAddress",
            JSONArray().put(address).put(JSONObject().put("limit", 8))
        )
        val sigArr = sigResp.optJSONArray("result")
        val txs = buildList {
            if (sigArr != null) {
                for (i in 0 until sigArr.length()) {
                    val item = sigArr.optJSONObject(i) ?: continue
                    val sig = item.optString("signature")
                    val err = item.opt("err")
                    val status = if (err == null || err == JSONObject.NULL) "Confirmed" else "Failed"
                    val blockTime = if (item.isNull("blockTime")) null else item.optLong("blockTime")
                    add(
                        OnChainTransactionItem(
                            signatureOrHash = sig,
                            status = status,
                            timestampSeconds = blockTime,
                            detail = "Slot #${item.optLong("slot", 0L)}"
                        )
                    )
                }
            }
        }

        val nativeSol = WalletTokenAsset(
            id = "${network.id}:native",
            symbol = network.symbol,
            name = network.name,
            contractAddress = null,
            decimals = 9,
            isNative = true,
            isCustom = false,
            rawBalance = lamportsBig,
            formattedBalance = sol
        )

        return Result.success(
            LiveWalletTelemetry(
                balanceFormatted = sol,
                rawNativeBalance = lamportsBig,
                symbol = network.symbol,
                networkBlockOrSlot = "Slot #$slot",
                gasOrFeeHint = "~0.000005 SOL",
                gasPriceWei = BigInteger.ZERO,
                txCountOrNonce = txs.size.toLong(),
                tokens = listOf(nativeSol),
                recentTransactions = txs,
                rpcEndpointUsed = rpcUrl
            )
        )
    }

    private fun resolveRpcUrl(network: Web3Network, customRpcUrl: String): String {
        return customRpcUrl.trim().takeIf { it.startsWith("https://") } ?: network.defaultRpcUrl
    }

    private fun callReadOnly(rpcUrl: String, toContract: String, dataHex: String): String {
        val callObj = JSONObject().apply {
            put("to", toContract)
            put("data", dataHex)
        }
        return postRpc(rpcUrl, "eth_call", JSONArray().put(callObj).put("latest")).optString("result", "0x")
    }

    private fun postRpc(rpcUrl: String, method: String, params: JSONArray): JSONObject {
        val bodyObj = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", method)
            put("params", params)
        }
        val request = Request.Builder()
            .url(rpcUrl)
            .post(bodyObj.toString().toRequestBody(jsonMedia))
            .build()
        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("RPC HTTP ${response.code}")
            }
            val parsed = JSONObject(raw)
            if (parsed.has("error") && !parsed.isNull("error")) {
                val errMsg = parsed.optJSONObject("error")?.optString("message") ?: "RPC error"
                throw IllegalStateException(errMsg)
            }
            return parsed
        }
    }

    companion object {
        fun parseHexBigInt(hex: String): BigInteger {
            val clean = hex.trim().removePrefix("0x").removePrefix("0X").ifBlank { "0" }
            return runCatching { BigInteger(clean, 16) }.getOrDefault(BigInteger.ZERO)
        }

        fun formatTokenAmount(raw: BigInteger, decimals: Int, maxFractionDigits: Int = 6): String {
            if (raw <= BigInteger.ZERO) return "0.00"
            val scale = decimals.coerceIn(0, 36)
            val divisor = BigDecimal.TEN.pow(scale)
            val value = BigDecimal(raw).divide(divisor, maxFractionDigits.coerceAtMost(scale.coerceAtLeast(2)), RoundingMode.DOWN)
            val plain = value.stripTrailingZeros().toPlainString()
            return if (plain == "0") "<0.000001" else plain
        }

        fun parseUserAmountToRaw(amountText: String, decimals: Int): BigInteger? {
            val clean = amountText.trim()
            if (clean.isEmpty()) return null
            return try {
                val bd = BigDecimal(clean)
                if (bd < BigDecimal.ZERO) return null
                val multiplier = BigDecimal.TEN.pow(decimals.coerceIn(0, 36))
                bd.multiply(multiplier).setScale(0, RoundingMode.DOWN).toBigIntegerExact()
            } catch (_: Exception) {
                null
            }
        }

        /**
         * Decodes both ABI-encoded dynamic string and fixed bytes32 return payloads from ERC-20 contracts.
         */
        fun decodeAbiString(hex: String): String {
            val clean = hex.trim().removePrefix("0x").removePrefix("0X")
            if (clean.length < 64) return ""
            return try {
                val bytes = Web3CryptoEngine.hexToBytes(clean)
                if (bytes.size >= 64) {
                    val offset = BigInteger(1, bytes.copyOfRange(0, 32)).toInt()
                    if (offset in 32..(bytes.size - 32)) {
                        val len = BigInteger(1, bytes.copyOfRange(offset, offset + 32)).toInt()
                        if (len in 1..256 && offset + 32 + len <= bytes.size) {
                            return String(bytes, offset + 32, len, Charsets.UTF_8).replace("\u0000", "")
                        }
                    }
                }
                // Fallback: bytes32 null-terminated ASCII string (e.g. MKR / legacy tokens)
                val end = bytes.indexOfFirst { it == 0.toByte() }.let { if (it == -1) bytes.size else it }
                String(bytes, 0, end, Charsets.UTF_8).filter { it.code in 32..126 }
            } catch (_: Exception) {
                ""
            }
        }
    }
}
