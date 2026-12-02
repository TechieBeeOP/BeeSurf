package com.example.wallet

/**
 * Compact pure-Kotlin ISO/IEC 18004 QR Code encoder (Byte mode, ECC Level M, Versions 1..6)
 * producing scannable square boolean matrices for Ethereum (42-char) & Solana (44-char) wallet addresses
 * without adding third-party barcode dependencies.
 */
object QrCodeEncoder {

    data class QrMatrix(
        val size: Int,
        val modules: BooleanArray
    ) {
        fun get(x: Int, y: Int): Boolean = modules[y * size + x]
    }

    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val dataCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val numBlocks: Int,
        val alignmentPositions: IntArray
    )

    // ISO/IEC 18004 Table 9 — ECC Level M specs for Versions 1..6 (handles up to 106 bytes)
    private val specsM = listOf(
        VersionSpec(1, 26, 16, 10, 1, intArrayOf()),
        VersionSpec(2, 44, 28, 16, 1, intArrayOf(6, 18)),
        VersionSpec(3, 70, 44, 26, 1, intArrayOf(6, 22)),
        VersionSpec(4, 100, 64, 18, 2, intArrayOf(6, 26)),
        VersionSpec(5, 134, 86, 24, 2, intArrayOf(6, 30)),
        VersionSpec(6, 172, 108, 16, 4, intArrayOf(6, 34))
    )

    fun encode(text: String): QrMatrix {
        val dataBytes = text.toByteArray(Charsets.UTF_8)
        val spec = specsM.firstOrNull { (dataBytes.size + 2) <= it.dataCodewords }
            ?: specsM.last()

        val size = spec.version * 4 + 17
        val dataCodewords = buildDataCodewords(dataBytes, spec.dataCodewords)
        val finalCodewords = interleaveBlocks(dataCodewords, spec)

        val isFunction = BooleanArray(size * size)
        val modules = BooleanArray(size * size)

        drawFunctionPatterns(size, spec.alignmentPositions, modules, isFunction)
        placeDataBits(size, finalCodewords, modules, isFunction)

        // Mask pattern 0: (row + col) % 2 == 0 (clean and reliable for alphanumeric/hex payloads)
        val maskPattern = 0
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (!isFunction[y * size + x] && ((y + x) % 2 == 0)) {
                    modules[y * size + x] = !modules[y * size + x]
                }
            }
        }
        drawFormatBits(size, eccFormatBits = 0b00, maskPattern = maskPattern, modules = modules)

        return QrMatrix(size = size, modules = modules)
    }

    private fun buildDataCodewords(payload: ByteArray, capacityBytes: Int): ByteArray {
        val bits = ArrayList<Int>(capacityBytes * 8)
        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                bits.add((value ushr i) and 1)
            }
        }
        // Byte mode indicator = 0100
        appendBits(0b0100, 4)
        // Character count (8 bits for versions 1..9)
        val clampedLen = payload.size.coerceAtMost(capacityBytes - 2)
        appendBits(clampedLen, 8)
        for (i in 0 until clampedLen) {
            appendBits(payload[i].toInt() and 0xFF, 8)
        }
        // Terminator up to 4 zeros
        val maxBits = capacityBytes * 8
        val termLen = minOf(4, maxBits - bits.size)
        appendBits(0, termLen)
        // Pad to byte boundary
        while (bits.size % 8 != 0) bits.add(0)
        // Pad bytes 0xEC, 0x11 alternating
        var padToggle = true
        while (bits.size < maxBits) {
            appendBits(if (padToggle) 0xEC else 0x11, 8)
            padToggle = !padToggle
        }
        return ByteArray(capacityBytes) { idx ->
            var b = 0
            for (bit in 0 until 8) {
                b = (b shl 1) or bits[idx * 8 + bit]
            }
            b.toByte()
        }
    }

    private fun interleaveBlocks(data: ByteArray, spec: VersionSpec): ByteArray {
        val blockSize = spec.dataCodewords / spec.numBlocks
        val dataBlocks = Array(spec.numBlocks) { i ->
            data.copyOfRange(i * blockSize, (i + 1) * blockSize)
        }
        val generator = reedSolomonGenerator(spec.ecCodewordsPerBlock)
        val ecBlocks = Array(spec.numBlocks) { i ->
            reedSolomonRemainder(dataBlocks[i], generator)
        }

        val out = ByteArray(spec.totalCodewords)
        var pos = 0
        for (i in 0 until blockSize) {
            for (b in 0 until spec.numBlocks) {
                out[pos++] = dataBlocks[b][i]
            }
        }
        for (i in 0 until spec.ecCodewordsPerBlock) {
            for (b in 0 until spec.numBlocks) {
                out[pos++] = ecBlocks[b][i]
            }
        }
        return out
    }

    private fun reedSolomonGenerator(degree: Int): ByteArray {
        var poly = ByteArray(degree)
        poly[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in poly.indices) {
                poly[j] = gfMultiply(poly[j].toInt() and 0xFF, root).toByte()
                if (j + 1 < poly.size) {
                    poly[j] = ((poly[j].toInt() and 0xFF) xor (poly[j + 1].toInt() and 0xFF)).toByte()
                }
            }
            root = gfMultiply(root, 0x02)
        }
        return poly
    }

    private fun reedSolomonRemainder(data: ByteArray, generator: ByteArray): ByteArray {
        val result = ByteArray(generator.size)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor (result[0].toInt() and 0xFF)
            System.arraycopy(result, 1, result, 0, result.size - 1)
            result[result.size - 1] = 0
            for (i in generator.indices) {
                result[i] = ((result[i].toInt() and 0xFF) xor gfMultiply(generator[i].toInt() and 0xFF, factor)).toByte()
            }
        }
        return result
    }

    private fun gfMultiply(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z
    }

    private fun drawFunctionPatterns(
        size: Int,
        alignPos: IntArray,
        modules: BooleanArray,
        isFunction: BooleanArray
    ) {
        fun setFunc(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                modules[y * size + x] = dark
                isFunction[y * size + x] = true
            }
        }

        // Timing patterns
        for (i in 0 until size) {
            setFunc(6, i, i % 2 == 0)
            setFunc(i, 6, i % 2 == 0)
        }

        // Finder patterns + separators (top-left, top-right, bottom-left)
        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    val x = cx + dx
                    val y = cy + dy
                    if (x in 0 until size && y in 0 until size) {
                        setFunc(x, y, dist != 2 && dist != 4)
                    }
                }
            }
        }
        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)

        // Alignment patterns
        for (i in alignPos.indices) {
            for (j in alignPos.indices) {
                val isCorner = (i == 0 && j == 0) ||
                    (i == 0 && j == alignPos.lastIndex) ||
                    (i == alignPos.lastIndex && j == 0)
                if (isCorner) continue
                val cx = alignPos[i]
                val cy = alignPos[j]
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        setFunc(cx + dx, cy + dy, dist != 1)
                    }
                }
            }
        }

        // Reserve format info areas + dark module
        for (i in 0..8) {
            if (i != 6) {
                setFunc(8, i, false)
                setFunc(i, 8, false)
            }
        }
        for (i in 0..7) {
            setFunc(size - 1 - i, 8, false)
            setFunc(8, size - 1 - i, false)
        }
        setFunc(8, size - 8, true) // Dark module
    }

    private fun placeDataBits(
        size: Int,
        codewords: ByteArray,
        modules: BooleanArray,
        isFunction: BooleanArray
    ) {
        var bitIndex = 0
        val totalBits = codewords.size * 8
        var right = size - 1
        var upward = true

        while (right >= 1) {
            if (right == 6) right-- // Skip vertical timing column
            for (step in 0 until size) {
                val y = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val x = right - dx
                    if (!isFunction[y * size + x]) {
                        val dark = if (bitIndex < totalBits) {
                            ((codewords[bitIndex ushr 3].toInt() ushr (7 - (bitIndex and 7))) and 1) != 0
                        } else {
                            false
                        }
                        modules[y * size + x] = dark
                        bitIndex++
                    }
                }
            }
            right -= 2
            upward = !upward
        }
    }

    private fun drawFormatBits(
        size: Int,
        eccFormatBits: Int,
        maskPattern: Int,
        modules: BooleanArray
    ) {
        val data = (eccFormatBits shl 3) or maskPattern
        var rem = data
        repeat(10) {
            rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        fun bit(i: Int): Boolean = ((bits ushr i) and 1) != 0

        for (i in 0..5) modules[i * size + 8] = bit(i)
        modules[7 * size + 8] = bit(6)
        modules[8 * size + 8] = bit(7)
        modules[8 * size + 7] = bit(8)
        for (i in 9..14) modules[8 * size + (14 - i)] = bit(i)

        for (i in 0..7) modules[8 * size + (size - 1 - i)] = bit(i)
        for (i in 8..14) modules[(size - 15 + i) * size + 8] = bit(i)
        modules[(size - 8) * size + 8] = true
    }
}
