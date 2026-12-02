package com.example.wallet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class Web3CryptoEngineTest {

    @Test
    fun bip44MnemonicDerivationMatchesMetaMaskAndTrustWallet() {
        val testMnemonic = "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"

        // Standard BIP-44 m/44'/60'/0'/0/0
        val account0 = Web3CryptoEngine.deriveAccountFromMnemonic(testMnemonic, 0)
        assertEquals("0x9858EfFD232B4033E47d90003D41EC34EcaEda94", account0.evmAddress)

        // Standard BIP-44 m/44'/60'/0'/0/1
        val account1 = Web3CryptoEngine.deriveAccountFromMnemonic(testMnemonic, 1)
        assertEquals("0x6Fac4D18c912343BF86fa7049364Dd4E424Ab9C0", account1.evmAddress)
    }

    @Test
    fun privateKeyDerivationMatchesEthereumStandard() {
        val privHex = "0x4c0883a69102937d6231471b5dbb6204fe5129617082792ae468d01a3f362318"
        val derived = Web3CryptoEngine.deriveFromPrivateKeyHex(privHex)
        assertEquals("0x2c7536E3605D9C16a7a3D7b1898e529396a65c23", derived.evmAddress)
    }

    @Test
    fun eip155TransactionSigningProducesValidRlpHex() {
        val privHex = "4c0883a69102937d6231471b5dbb6204fe5129617082792ae468d01a3f362318"
        val signedHex = Web3CryptoEngine.signLegacyEip155Transaction(
            nonce = BigInteger.valueOf(9),
            gasPriceWei = BigInteger("20000000000"),
            gasLimit = BigInteger.valueOf(21000),
            toAddress = "0x3535353535353535353535353535353535353535",
            valueWei = BigInteger("1000000000000000000"),
            dataBytes = ByteArray(0),
            chainId = 1L,
            privateKeyHex = privHex
        )
        assertTrue(signedHex.startsWith("0xf8"))
        assertTrue(signedHex.length > 180)
    }

    @Test
    fun erc20AbiCalldataEncodesCorrectly() {
        val balData = Web3CryptoEngine.encodeErc20BalanceOfData("0x9858EfFD232B4033E47d90003D41EC34EcaEda94")
        assertEquals(
            "0x70a082310000000000000000000000009858effd232b4033e47d90003d41ec34ecaeda94",
            balData
        )

        val transferBytes = Web3CryptoEngine.encodeErc20TransferData(
            toAddress = "0x9858EfFD232B4033E47d90003D41EC34EcaEda94",
            amountRaw = BigInteger.valueOf(1_000_000L) // 1.000000 USDT
        )
        assertEquals(68, transferBytes.size)
        val hex = with(Web3CryptoEngine) { transferBytes.toHexString() }
        assertTrue(hex.startsWith("a9059cbb0000000000000000000000009858effd232b4033e47d90003d41ec34ecaeda94"))
        assertTrue(hex.endsWith("00000000000000000000000000000000000000000000000000000000000f4240"))
    }

    @Test
    fun qrCodeEncoderGeneratesValidMatrixForEvmAddress() {
        val address = "0x9858EfFD232B4033E47d90003D41EC34EcaEda94"
        val matrix = QrCodeEncoder.encode(address)
        // Version 3 QR code for 42-byte payload at ECC Level M is 29x29 modules
        assertTrue(matrix.size >= 29)
        // Verify top-left finder pattern outer dark border
        assertTrue(matrix.get(0, 0))
        assertTrue(matrix.get(6, 0))
        assertTrue(matrix.get(0, 6))
        assertTrue(matrix.get(3, 3))
    }
}
