package com.example.wallet

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

data class WalletAccount(
    val id: String,
    val label: String,
    val evmAddress: String,
    val solanaAddress: String,
    val isWatchOnly: Boolean = false,
    val derivationIndex: Int = 0
)

data class CustomErc20Token(
    val chainId: String,
    val contractAddress: String,
    val symbol: String,
    val name: String,
    val decimals: Int
)

data class UnlockedVaultData(
    val mnemonic: String?,
    val accounts: List<WalletAccount>,
    val activeAccountId: String,
    val privateKeysByAccountId: Map<String, String>,
    val schemaVersion: Int = CURRENT_VAULT_SCHEMA_VERSION
) {
    companion object {
        const val CURRENT_VAULT_SCHEMA_VERSION = 2 // v2 = Standard MetaMask/Trust Wallet BIP-44 m/44'/60'/0'/0/{index}
    }
}

/**
 * Android Keystore AES-256-GCM encrypted local vault for BeeSurf Web3 Wallet.
 * - Uses authentic BIP-39 + BIP-44 (m/44'/60'/0'/0/{index}) derivation matching MetaMask & Trust Wallet.
 * - Automatically upgrades legacy v1 vaults containing a seed phrase on unlock.
 * - Persists user-added custom ERC-20 tokens locally per EVM chain.
 * Never writes private keys or recovery phrases in plaintext and never logs secret material.
 */
class Web3KeyVault(private val context: Context) {

    private val keystoreAlias = "beesurf_web3_vault_aes_key"
    private val vaultFile = File(context.filesDir, "beesurf_web3_vault.enc")
    private val pinMetaFile = File(context.filesDir, "beesurf_web3_pin.meta")
    private val customTokensFile = File(context.filesDir, "beesurf_custom_tokens.json")
    private val secureRandom = SecureRandom()

    fun hasVault(): Boolean = vaultFile.exists() && pinMetaFile.exists()

    fun createNewVault(pin: String, initialLabel: String = "Account 1"): Pair<String, UnlockedVaultData> {
        require(pin.length >= 4) { "PIN must be at least 4 digits" }
        val mnemonic = Web3CryptoEngine.generateMnemonic12()
        val derived = Web3CryptoEngine.deriveAccountFromMnemonic(mnemonic, 0)
        val account = WalletAccount(
            id = "acc_0",
            label = initialLabel,
            evmAddress = derived.evmAddress,
            solanaAddress = derived.solanaAddress,
            isWatchOnly = false,
            derivationIndex = 0
        )
        val data = UnlockedVaultData(
            mnemonic = mnemonic,
            accounts = listOf(account),
            activeAccountId = account.id,
            privateKeysByAccountId = mapOf(account.id to derived.evmPrivateKeyHex),
            schemaVersion = UnlockedVaultData.CURRENT_VAULT_SCHEMA_VERSION
        )
        savePinVerifier(pin)
        persistEncryptedVault(data)
        return mnemonic to data
    }

    fun importVaultFromMnemonic(pin: String, mnemonic: String, label: String = "Main Wallet"): UnlockedVaultData {
        require(pin.length >= 4) { "PIN must be at least 4 digits" }
        val words = mnemonic.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        require(words.size == 12 || words.size == 24) { "Recovery phrase must be 12 or 24 words" }
        val cleanMnemonic = words.joinToString(" ").lowercase()
        val derived = Web3CryptoEngine.deriveAccountFromMnemonic(cleanMnemonic, 0)
        val account = WalletAccount(
            id = "acc_0",
            label = label,
            evmAddress = derived.evmAddress,
            solanaAddress = derived.solanaAddress,
            isWatchOnly = false,
            derivationIndex = 0
        )
        val data = UnlockedVaultData(
            mnemonic = cleanMnemonic,
            accounts = listOf(account),
            activeAccountId = account.id,
            privateKeysByAccountId = mapOf(account.id to derived.evmPrivateKeyHex),
            schemaVersion = UnlockedVaultData.CURRENT_VAULT_SCHEMA_VERSION
        )
        savePinVerifier(pin)
        persistEncryptedVault(data)
        return data
    }

    fun importVaultFromPrivateKey(pin: String, privateKeyHex: String, label: String = "Imported Key"): UnlockedVaultData {
        require(pin.length >= 4) { "PIN must be at least 4 digits" }
        val derived = Web3CryptoEngine.deriveFromPrivateKeyHex(privateKeyHex)
        val account = WalletAccount(
            id = "acc_0",
            label = label,
            evmAddress = derived.evmAddress,
            solanaAddress = derived.solanaAddress,
            isWatchOnly = false,
            derivationIndex = 0
        )
        val data = UnlockedVaultData(
            mnemonic = null,
            accounts = listOf(account),
            activeAccountId = account.id,
            privateKeysByAccountId = mapOf(account.id to derived.evmPrivateKeyHex),
            schemaVersion = UnlockedVaultData.CURRENT_VAULT_SCHEMA_VERSION
        )
        savePinVerifier(pin)
        persistEncryptedVault(data)
        return data
    }

    fun importWatchOnlyVault(pin: String, address: String, label: String = "Watch Account"): UnlockedVaultData {
        require(pin.length >= 4) { "PIN must be at least 4 digits" }
        val clean = address.trim()
        val isEvm = Web3CryptoEngine.isValidEvmAddress(clean)
        val isSol = Web3CryptoEngine.isValidSolanaAddress(clean)
        require(isEvm || isSol) { "Enter a valid 0x Ethereum address or Base58 Solana address" }
        val account = WalletAccount(
            id = "acc_watch_0",
            label = label,
            evmAddress = if (isEvm) Web3CryptoEngine.toEip55Checksum(clean) else "",
            solanaAddress = if (isSol) clean else "",
            isWatchOnly = true,
            derivationIndex = 0
        )
        val data = UnlockedVaultData(
            mnemonic = null,
            accounts = listOf(account),
            activeAccountId = account.id,
            privateKeysByAccountId = emptyMap(),
            schemaVersion = UnlockedVaultData.CURRENT_VAULT_SCHEMA_VERSION
        )
        savePinVerifier(pin)
        persistEncryptedVault(data)
        return data
    }

    fun remainingLockoutSeconds(): Int {
        return try {
            if (!pinMetaFile.exists()) return 0
            val json = JSONObject(pinMetaFile.readText())
            val untilMs = json.optLong("lockedUntilMs", 0L)
            val diff = untilMs - System.currentTimeMillis()
            if (diff > 0L) ((diff + 999L) / 1000L).toInt() else 0
        } catch (_: Exception) {
            0
        }
    }

    fun unlock(pin: String): UnlockedVaultData? {
        if (!hasVault()) return null
        if (remainingLockoutSeconds() > 0) return null
        if (!verifyPin(pin)) {
            recordFailedPinAttempt()
            return null
        }
        resetFailedPinAttempts()
        val decrypted = decryptVault() ?: return null
        // Auto-upgrade legacy v1 vaults with a stored seed phrase to standard MetaMask/Trust Wallet BIP-44 path
        if (decrypted.schemaVersion < UnlockedVaultData.CURRENT_VAULT_SCHEMA_VERSION && !decrypted.mnemonic.isNullOrBlank()) {
            val upgradedKeys = decrypted.privateKeysByAccountId.toMutableMap()
            val upgradedAccounts = decrypted.accounts.map { acc ->
                if (acc.isWatchOnly) {
                    acc
                } else {
                    val derived = Web3CryptoEngine.deriveAccountFromMnemonic(decrypted.mnemonic, acc.derivationIndex)
                    upgradedKeys[acc.id] = derived.evmPrivateKeyHex
                    acc.copy(evmAddress = derived.evmAddress, solanaAddress = derived.solanaAddress)
                }
            }
            val upgraded = decrypted.copy(
                accounts = upgradedAccounts,
                privateKeysByAccountId = upgradedKeys,
                schemaVersion = UnlockedVaultData.CURRENT_VAULT_SCHEMA_VERSION
            )
            persistEncryptedVault(upgraded)
            return upgraded
        }
        return decrypted
    }

    fun addDerivedAccount(current: UnlockedVaultData, label: String): UnlockedVaultData {
        val nextIdx = (current.accounts.maxOfOrNull { it.derivationIndex } ?: 0) + 1
        val derived = if (!current.mnemonic.isNullOrBlank()) {
            Web3CryptoEngine.deriveAccountFromMnemonic(current.mnemonic, nextIdx)
        } else {
            val freshMnemonic = Web3CryptoEngine.generateMnemonic12()
            Web3CryptoEngine.deriveAccountFromMnemonic(freshMnemonic, nextIdx)
        }
        val newAcc = WalletAccount(
            id = "acc_$nextIdx",
            label = label.ifBlank { "Account ${current.accounts.size + 1}" },
            evmAddress = derived.evmAddress,
            solanaAddress = derived.solanaAddress,
            isWatchOnly = false,
            derivationIndex = nextIdx
        )
        val updated = current.copy(
            accounts = current.accounts + newAcc,
            activeAccountId = newAcc.id,
            privateKeysByAccountId = current.privateKeysByAccountId + (newAcc.id to derived.evmPrivateKeyHex)
        )
        persistEncryptedVault(updated)
        return updated
    }

    fun selectAccount(current: UnlockedVaultData, accountId: String): UnlockedVaultData {
        val updated = current.copy(activeAccountId = accountId)
        persistEncryptedVault(updated)
        return updated
    }

    fun deleteVault() {
        vaultFile.delete()
        pinMetaFile.delete()
    }

    // --- Local Custom ERC-20 Token Store ---

    fun loadAllCustomTokens(): List<CustomErc20Token> {
        if (!customTokensFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(customTokensFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val chainId = obj.optString("chainId")
                    val addr = obj.optString("contractAddress")
                    val sym = obj.optString("symbol")
                    val name = obj.optString("name", sym)
                    val dec = obj.optInt("decimals", 18).coerceIn(0, 36)
                    if (chainId.isNotBlank() && Web3CryptoEngine.isValidEvmAddress(addr) && sym.isNotBlank()) {
                        add(CustomErc20Token(chainId, Web3CryptoEngine.toEip55Checksum(addr), sym, name, dec))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addCustomToken(token: CustomErc20Token): List<CustomErc20Token> {
        require(Web3CryptoEngine.isValidEvmAddress(token.contractAddress)) { "Invalid ERC-20 contract address" }
        val checksummed = token.copy(contractAddress = Web3CryptoEngine.toEip55Checksum(token.contractAddress))
        val existing = loadAllCustomTokens().filterNot {
            it.chainId == checksummed.chainId && it.contractAddress.equals(checksummed.contractAddress, ignoreCase = true)
        }
        val updated = existing + checksummed
        persistCustomTokens(updated)
        return updated
    }

    fun removeCustomToken(chainId: String, contractAddress: String): List<CustomErc20Token> {
        val updated = loadAllCustomTokens().filterNot {
            it.chainId == chainId && it.contractAddress.equals(contractAddress, ignoreCase = true)
        }
        persistCustomTokens(updated)
        return updated
    }

    private fun persistCustomTokens(tokens: List<CustomErc20Token>) {
        val arr = JSONArray()
        tokens.forEach { t ->
            arr.put(JSONObject().apply {
                put("chainId", t.chainId)
                put("contractAddress", t.contractAddress)
                put("symbol", t.symbol)
                put("name", t.name)
                put("decimals", t.decimals)
            })
        }
        customTokensFile.writeText(arr.toString())
    }

    private fun savePinVerifier(pin: String) {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val hash = hashPin(pin, salt)
        val json = JSONObject().apply {
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("hash", Base64.encodeToString(hash, Base64.NO_WRAP))
        }
        pinMetaFile.writeText(json.toString())
    }

    fun verifyPinForAction(pin: String): String? {
        val lockLeft = getLockoutRemainingSeconds()
        if (lockLeft > 0) return "Too many failed attempts. Wait ${lockLeft}s."
        return if (verifyPin(pin)) {
            resetFailedPinAttempts()
            null
        } else {
            recordFailedPinAttempt()
            val afterLock = getLockoutRemainingSeconds()
            if (afterLock > 0) "Too many failed attempts. Locked for ${afterLock}s."
            else "Incorrect PIN"
        }
    }

    private fun verifyPin(pin: String): Boolean {
        return try {
            val json = JSONObject(pinMetaFile.readText())
            val salt = Base64.decode(json.getString("salt"), Base64.NO_WRAP)
            val expected = Base64.decode(json.getString("hash"), Base64.NO_WRAP)
            val actual = hashPin(pin, salt)
            MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    private fun recordFailedPinAttempt() {
        runCatching {
            val json = JSONObject(pinMetaFile.readText())
            val failed = json.optInt("failedAttempts", 0) + 1
            if (failed >= 5) {
                json.put("failedAttempts", 0)
                json.put("lockedUntilMs", System.currentTimeMillis() + 60_000L)
            } else {
                json.put("failedAttempts", failed)
            }
            pinMetaFile.writeText(json.toString())
        }
    }

    private fun resetFailedPinAttempts() {
        runCatching {
            val json = JSONObject(pinMetaFile.readText())
            if (json.has("failedAttempts") || json.has("lockedUntilMs")) {
                json.remove("failedAttempts")
                json.remove("lockedUntilMs")
                pinMetaFile.writeText(json.toString())
            }
        }
    }

    private fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 65_536, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun getOrCreateKeystoreSecretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(keystoreAlias, null) as? SecretKey
        if (existing != null) return existing
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keystoreAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun persistEncryptedVault(data: UnlockedVaultData) {
        val json = JSONObject().apply {
            put("schemaVersion", data.schemaVersion)
            put("mnemonic", data.mnemonic ?: JSONObject.NULL)
            put("activeAccountId", data.activeAccountId)
            put("accounts", JSONArray().apply {
                data.accounts.forEach { acc ->
                    put(JSONObject().apply {
                        put("id", acc.id)
                        put("label", acc.label)
                        put("evmAddress", acc.evmAddress)
                        put("solanaAddress", acc.solanaAddress)
                        put("isWatchOnly", acc.isWatchOnly)
                        put("derivationIndex", acc.derivationIndex)
                    })
                }
            })
            put("keys", JSONObject().apply {
                data.privateKeysByAccountId.forEach { (id, hex) -> put(id, hex) }
            })
        }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreSecretKey())
        val ciphertext = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        val envelope = JSONObject().apply {
            put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            put("ct", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
        }
        vaultFile.writeText(envelope.toString())
    }

    private fun decryptVault(): UnlockedVaultData? {
        return try {
            val envelope = JSONObject(vaultFile.readText())
            val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
            val ct = Base64.decode(envelope.getString("ct"), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreSecretKey(), GCMParameterSpec(128, iv))
            val plain = String(cipher.doFinal(ct), Charsets.UTF_8)
            val root = JSONObject(plain)
            val schemaVersion = root.optInt("schemaVersion", 1)
            val mnemonic = if (root.isNull("mnemonic")) null else root.optString("mnemonic")
            val activeId = root.optString("activeAccountId")
            val accountsArr = root.getJSONArray("accounts")
            val accounts = buildList {
                for (i in 0 until accountsArr.length()) {
                    val obj = accountsArr.getJSONObject(i)
                    add(
                        WalletAccount(
                            id = obj.getString("id"),
                            label = obj.getString("label"),
                            evmAddress = obj.optString("evmAddress"),
                            solanaAddress = obj.optString("solanaAddress"),
                            isWatchOnly = obj.optBoolean("isWatchOnly", false),
                            derivationIndex = obj.optInt("derivationIndex", i)
                        )
                    )
                }
            }
            val keysObj = root.optJSONObject("keys")
            val keysMap = mutableMapOf<String, String>()
            keysObj?.keys()?.forEach { k -> keysMap[k] = keysObj.getString(k) }

            UnlockedVaultData(
                mnemonic = mnemonic,
                accounts = accounts,
                activeAccountId = activeId.ifBlank { accounts.firstOrNull()?.id.orEmpty() },
                privateKeysByAccountId = keysMap,
                schemaVersion = schemaVersion
            )
        } catch (_: Exception) {
            null
        }
    }
}
