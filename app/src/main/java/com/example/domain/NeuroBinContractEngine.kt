package com.example.domain

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.CRC32

data class CantorIntervalInfo(
    val depthN: Int,
    val totalIntervals: BigInteger,
    val intervalDenominator: BigInteger,
    val selectedPathBits: String,
    val normalizedLeft: Double,
    val normalizedRight: Double
)

data class NeuroBinFrame(
    val bitLengthM: Int,
    val depthN: Int,
    val prefixRightAligned: ULong,
    val timestampUs: ULong,
    val payloadHex: String,
    val sha256Hex: String,
    val crc32Hex: String,
    val frameBytesCount: Int,
    val cantorInfo: CantorIntervalInfo
)

sealed class ContractValidationResult {
    data class Valid(val frame: NeuroBinFrame) : ContractValidationResult()
    data class Rejected(val errorCode: String, val reason: String) : ContractValidationResult()
}

data class ContractPreset(
    val id: String,
    val name: String,
    val m: Int,
    val n: Int,
    val vectorHex: String,
    val prefixHex: String,
    val timestampHex: String,
    val note: String
)

object NeuroBinContractEngine {
    const val ERR_BIT_LENGTH_RANGE = "ERR_BIT_LENGTH_RANGE"
    const val ERR_SEMANTIC_DEPTH = "ERR_SEMANTIC_DEPTH"
    const val ERR_SEMANTIC_PREFIX_MISMATCH = "ERR_SEMANTIC_PREFIX_MISMATCH"
    const val ERR_SEMANTIC_DIRTY_PADDING = "ERR_SEMANTIC_DIRTY_PADDING"

    val presets: List<ContractPreset> = listOf(
        ContractPreset(
            id = "b3a8",
            name = "#03 B3A8 (n=13 → 0x1675)",
            m = 13,
            n = 13,
            vectorHex = "B3A8",
            prefixHex = "0000000000001675",
            timestampHex = "00000000000F4240",
            note = "Prefijo de 13 bits alineado a derecha con padding limpio (3 bits LSB = 0)."
        ),
        ContractPreset(
            id = "zero_depth",
            name = "#02 Profundidad cero (n=0)",
            m = 16,
            n = 0,
            vectorHex = "AA55",
            prefixHex = "0000000000000000",
            timestampHex = "0000000000000001",
            note = "Vector no vacío con profundidad semántica n=0 y prefijo 0."
        ),
        ContractPreset(
            id = "uint64_high",
            name = "#05 Uint64 alto (n=64)",
            m = 64,
            n = 64,
            vectorHex = "FFFFFFFFFFFFFFFF",
            prefixHex = "FFFFFFFFFFFFFFFF",
            timestampHex = "8000000000000001",
            note = "Verifica aritmética sin signo de 64 bits en prefijo y marca temporal."
        ),
        ContractPreset(
            id = "dirty_padding",
            name = "#09 Padding sucio (Rechazo)",
            m = 13,
            n = 13,
            vectorHex = "B3A9",
            prefixHex = "0000000000001675",
            timestampHex = "00000000000F4240",
            note = "Último bit de relleno en 1 para m=13 dispara ERR_SEMANTIC_DIRTY_PADDING."
        )
    )

    fun parseHexBytes(hex: String): ByteArray? {
        val clean = hex.trim().removePrefix("0x").removePrefix("0X").replace(" ", "")
        if (clean.isEmpty() || clean.length % 2 != 0) return null
        if (!clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun parseHexULong(hex: String): ULong? {
        val clean = hex.trim().removePrefix("0x").removePrefix("0X").replace(" ", "")
        if (clean.isEmpty() || clean.length > 16) return null
        return clean.toULongOrNull(16)
    }

    /**
     * Extracts the first n bits (MSB-first) of payload and returns them right-aligned in a ULong.
     */
    fun extractRightAlignedPrefix(payload: ByteArray, n: Int): ULong {
        if (n == 0) return 0UL
        var acc = 0UL
        for (bitIdx in 0 until n) {
            val byteIdx = bitIdx / 8
            val bitInByte = 7 - (bitIdx % 8)
            val bit = ((payload[byteIdx].toInt() ushr bitInByte) and 1).toULong()
            acc = (acc shl 1) or bit
        }
        return acc
    }

    fun computeCantorInfo(depthN: Int, prefix: ULong): CantorIntervalInfo {
        val safeN = depthN.coerceIn(0, 64)
        val totalIntervals = BigInteger.TWO.pow(safeN)
        val denominator = BigInteger.valueOf(3).pow(safeN)
        val pathBits = if (safeN == 0) "" else prefix.toString(2).padStart(safeN, '0').takeLast(safeN)
        var left = 0.0
        var width = 1.0
        for (ch in pathBits.take(24)) {
            width /= 3.0
            if (ch == '1') {
                left += 2.0 * width
            }
        }
        return CantorIntervalInfo(
            depthN = safeN,
            totalIntervals = totalIntervals,
            intervalDenominator = denominator,
            selectedPathBits = pathBits,
            normalizedLeft = left,
            normalizedRight = left + width
        )
    }

    fun validateAndEncode(
        m: Int,
        n: Int,
        payload: ByteArray,
        prefixRightAligned: ULong,
        timestampUs: ULong
    ): ContractValidationResult {
        if (m < 1 || m > 65535) {
            return ContractValidationResult.Rejected(
                ERR_BIT_LENGTH_RANGE,
                "m=$m fuera del rango contractual [1, 65535]."
            )
        }
        val expectedBytes = (m + 7) / 8
        if (payload.size != expectedBytes) {
            return ContractValidationResult.Rejected(
                ERR_BIT_LENGTH_RANGE,
                "Longitud de payload (${payload.size} B) no coincide con ceil($m/8)=$expectedBytes B."
            )
        }
        val maxDepth = minOf(64, m)
        if (n < 0 || n > maxDepth) {
            return ContractValidationResult.Rejected(
                ERR_SEMANTIC_DEPTH,
                "Profundidad n=$n fuera de [0, min(64, $m)=$maxDepth]."
            )
        }

        // Check dirty trailing padding bits in final byte
        val unusedTrailingBits = (8 - (m % 8)) % 8
        if (unusedTrailingBits > 0) {
            val mask = (1 shl unusedTrailingBits) - 1
            val lastByte = payload.last().toInt() and 0xFF
            if ((lastByte and mask) != 0) {
                return ContractValidationResult.Rejected(
                    ERR_SEMANTIC_DIRTY_PADDING,
                    "Bits de relleno sucios en el último byte (0x%02X, máscara 0x%02X).".format(lastByte, mask)
                )
            }
        }

        // Check prefix stays within n bits
        if (n == 0 && prefixRightAligned != 0UL) {
            return ContractValidationResult.Rejected(
                ERR_SEMANTIC_PREFIX_MISMATCH,
                "Con n=0 el prefijo debe ser 0x0."
            )
        }
        if (n in 1..63) {
            val maxPrefix = (1UL shl n) - 1UL
            if (prefixRightAligned > maxPrefix) {
                return ContractValidationResult.Rejected(
                    ERR_SEMANTIC_PREFIX_MISMATCH,
                    "Prefijo 0x%016X excede los $n bits permitidos (¿alineado a izquierda?).".format(prefixRightAligned.toLong())
                )
            }
        }

        val expectedPrefix = extractRightAlignedPrefix(payload, n)
        if (prefixRightAligned != expectedPrefix) {
            return ContractValidationResult.Rejected(
                ERR_SEMANTIC_PREFIX_MISMATCH,
                "Prefijo 0x%016X no coincide con los primeros $n bits alineados a derecha (0x%016X)."
                    .format(prefixRightAligned.toLong(), expectedPrefix.toLong())
            )
        }

        // Serialize canonical NEUROBIN-TP frame:
        // Magic "NBTP" (4B) | ver=1 (1B) | m (uint16 BE) | n (uint8) | prefix (uint64 BE) | timestamp_us (uint64 BE) | payload
        val headerSize = 4 + 1 + 2 + 1 + 8 + 8
        val frameWithoutCrc = ByteBuffer.allocate(headerSize + payload.size).order(ByteOrder.BIG_ENDIAN).apply {
            put('N'.code.toByte())
            put('B'.code.toByte())
            put('T'.code.toByte())
            put('P'.code.toByte())
            put(1.toByte())
            putShort(m.toShort())
            put(n.toByte())
            putLong(prefixRightAligned.toLong())
            putLong(timestampUs.toLong())
            put(payload)
        }.array()

        val crc = CRC32().apply { update(frameWithoutCrc) }.value
        val sha256 = MessageDigest.getInstance("SHA-256").digest(frameWithoutCrc)
            .joinToString("") { "%02x".format(it) }
        val payloadHex = payload.joinToString("") { "%02x".format(it) }

        return ContractValidationResult.Valid(
            NeuroBinFrame(
                bitLengthM = m,
                depthN = n,
                prefixRightAligned = prefixRightAligned,
                timestampUs = timestampUs,
                payloadHex = payloadHex,
                sha256Hex = sha256,
                crc32Hex = "0x%08X".format(crc),
                frameBytesCount = frameWithoutCrc.size + 4,
                cantorInfo = computeCantorInfo(n, prefixRightAligned)
            )
        )
    }

    /**
     * Runs the 9 checks of the corrected original NEUROBIN-TP contract (ser01b).
     */
    fun runOriginalContractSuite(): SuiteExecutionSummary {
        val t0 = System.nanoTime()
        val checks = mutableListOf<VerificationCheckResult>()

        fun add(id: String, title: String, ok: Boolean, detail: String) {
            checks.add(VerificationCheckResult(id, title, ok, detail))
        }

        // #01 Deterministic regression S.1
        val s1a = validateAndEncode(16, 8, byteArrayOf(0xB3.toByte(), 0xA8.toByte()), 0xB3UL, 1_000_000UL)
        val s1b = validateAndEncode(16, 8, byteArrayOf(0xB3.toByte(), 0xA8.toByte()), 0xB3UL, 1_000_000UL)
        val ok01 = s1a is ContractValidationResult.Valid && s1b is ContractValidationResult.Valid &&
            s1a.frame.sha256Hex == s1b.frame.sha256Hex && s1a.frame.crc32Hex == s1b.frame.crc32Hex
        add(
            "#01",
            "Regresión S.1 (SHA-256 y CRC32 deterministas)",
            ok01,
            if (s1a is ContractValidationResult.Valid) "SHA-256=${s1a.frame.sha256Hex.take(16)}…, CRC=${s1a.frame.crc32Hex}" else "Fallo"
        )

        // #02 Profundidad cero con vector no vacío
        val r02 = validateAndEncode(16, 0, byteArrayOf(0xAA.toByte(), 0x55.toByte()), 0UL, 1UL)
        val ok02 = r02 is ContractValidationResult.Valid && r02.frame.payloadHex == "aa55" && r02.frame.prefixRightAligned == 0UL
        add("#02", "Profundidad cero con vector no vacío", ok02, "m=16, n=0, prefijo=0, vector=aa55")

        // #03 B3A8: prefijo 1675 alineado a derecha
        val b3a8Bytes = parseHexBytes("B3A8")!!
        val extracted13 = extractRightAlignedPrefix(b3a8Bytes, 13)
        val r03 = validateAndEncode(13, 13, b3a8Bytes, 0x1675UL, 1_000_000UL)
        val ok03 = r03 is ContractValidationResult.Valid && extracted13 == 0x1675UL
        add("#03", "B3A8: prefijo 1675 alineado a derecha", ok03, "prefix=0x%016X".format(extracted13.toLong()))

        // #04 Sensibilidad a profundidad: n=1 -> 1; n=4 -> B
        val p1 = extractRightAlignedPrefix(b3a8Bytes, 1)
        val p4 = extractRightAlignedPrefix(b3a8Bytes, 4)
        val ok04 = p1 == 1UL && p4 == 0xBUL
        add("#04", "Sensibilidad a profundidad (n=1→1; n=4→B)", ok04, "n=1 -> ${p1.toString(16).uppercase()}; n=4 -> ${p4.toString(16).uppercase()}")

        // #05 Uint64 alto con n=64
        val ff8 = ByteArray(8) { 0xFF.toByte() }
        val r05 = validateAndEncode(64, 64, ff8, 0xFFFFFFFFFFFFFFFFUL, 0x8000000000000001UL)
        val ok05 = r05 is ContractValidationResult.Valid &&
            r05.frame.prefixRightAligned == 0xFFFFFFFFFFFFFFFFUL &&
            r05.frame.timestampUs == 0x8000000000000001UL
        add("#05", "Uint64 alto con n=64", ok05, "prefix=FFFFFFFFFFFFFFFF, timestamp_us=8000000000000001")

        // #06 Rechazo m=0
        val r06 = validateAndEncode(0, 0, ByteArray(0), 0UL, 0UL)
        val ok06 = r06 is ContractValidationResult.Rejected && r06.errorCode == ERR_BIT_LENGTH_RANGE
        add("#06", "Rechazo m=0", ok06, (r06 as? ContractValidationResult.Rejected)?.errorCode ?: "ERROR")

        // #07 Rechazo n > m
        val r07 = validateAndEncode(8, 9, byteArrayOf(0xF0.toByte()), 0UL, 0UL)
        val ok07 = r07 is ContractValidationResult.Rejected && r07.errorCode == ERR_SEMANTIC_DEPTH
        add("#07", "Rechazo n > m", ok07, (r07 as? ContractValidationResult.Rejected)?.errorCode ?: "ERROR")

        // #08 Rechazo alineación izquierda
        val leftAligned = 0x1675UL shl (64 - 13)
        val r08 = validateAndEncode(13, 13, b3a8Bytes, leftAligned, 0UL)
        val ok08 = r08 is ContractValidationResult.Rejected && r08.errorCode == ERR_SEMANTIC_PREFIX_MISMATCH
        add("#08", "Rechazo alineación izquierda", ok08, (r08 as? ContractValidationResult.Rejected)?.errorCode ?: "ERROR")

        // #09 Rechazo padding sucio
        val dirtyBytes = parseHexBytes("B3A9")!!
        val r09 = validateAndEncode(13, 13, dirtyBytes, 0x1675UL, 0UL)
        val ok09 = r09 is ContractValidationResult.Rejected && r09.errorCode == ERR_SEMANTIC_DIRTY_PADDING
        add("#09", "Rechazo padding sucio", ok09, (r09 as? ContractValidationResult.Rejected)?.errorCode ?: "ERROR")

        val elapsed = (System.nanoTime() - t0) / 1_000_000L
        return SuiteExecutionSummary(
            suiteName = "Contrato NEUROBIN-TP",
            passedCount = checks.count { it.passed },
            totalCount = checks.size,
            durationMs = elapsed.coerceAtLeast(1L),
            note = "Reglas: m ∈ [1,65535] | n ∈ [0,min(64,m)] | prefijo alineado a derecha.",
            checks = checks
        )
    }

    /**
     * Runs the 12-case audit corpus verifying edge conditions and error taxonomy.
     */
    fun runAuditCorpusSuite(): SuiteExecutionSummary {
        val t0 = System.nanoTime()
        data class CorpusCase(
            val id: String,
            val expectedError: String?,
            val result: ContractValidationResult
        )

        val cases = listOf(
            CorpusCase("n0_valido", null, validateAndEncode(16, 0, parseHexBytes("AA55")!!, 0UL, 10UL)),
            CorpusCase("m0_invalido", ERR_BIT_LENGTH_RANGE, validateAndEncode(0, 0, ByteArray(0), 0UL, 10UL)),
            CorpusCase("depth_supera_m", ERR_SEMANTIC_DEPTH, validateAndEncode(12, 13, parseHexBytes("FFF0")!!, 0UL, 10UL)),
            CorpusCase("prefijo_incoherente_vector", ERR_SEMANTIC_PREFIX_MISMATCH, validateAndEncode(16, 8, parseHexBytes("AA55")!!, 0x55UL, 10UL)),
            CorpusCase("prefijo_fuera_n_bits", ERR_SEMANTIC_PREFIX_MISMATCH, validateAndEncode(16, 4, parseHexBytes("A000")!!, 0x1AUL, 10UL)),
            CorpusCase("padding13_valido_corregido", null, validateAndEncode(13, 13, parseHexBytes("B3A8")!!, 0x1675UL, 10UL)),
            CorpusCase("uint64_alto_coherente", null, validateAndEncode(64, 64, parseHexBytes("FFFFFFFFFFFFFFFF")!!, 0xFFFFFFFFFFFFFFFFUL, 0x8000000000000001UL)),
            CorpusCase("m_maximo_65535_valido", null, run {
                val bytes = ByteArray(8192) { 0xFF.toByte() }
                bytes[8191] = 0xFE.toByte() // 1 trailing zero bit for 65535
                validateAndEncode(65535, 64, bytes, 0xFFFFFFFFFFFFFFFFUL, 99UL)
            }),
            CorpusCase("m_supera_65535_invalido", ERR_BIT_LENGTH_RANGE, validateAndEncode(65536, 8, ByteArray(8192), 0UL, 99UL)),
            CorpusCase("n_supera_64_invalido", ERR_SEMANTIC_DEPTH, validateAndEncode(128, 65, ByteArray(16), 0UL, 99UL)),
            CorpusCase("padding_sucio_m1", ERR_SEMANTIC_DIRTY_PADDING, validateAndEncode(1, 1, byteArrayOf(0x81.toByte()), 1UL, 99UL)),
            CorpusCase("n0_prefijo_no_cero_invalido", ERR_SEMANTIC_PREFIX_MISMATCH, validateAndEncode(8, 0, byteArrayOf(0xFF.toByte()), 1UL, 99UL))
        )

        val checks = cases.map { c ->
            val observed = (c.result as? ContractValidationResult.Rejected)?.errorCode
            val ok = observed == c.expectedError
            VerificationCheckResult(
                id = c.id,
                title = c.id,
                passed = ok,
                detail = if (observed == null) "Válido (esperado: ${c.expectedError ?: "OK"})" else "Error $observed (esperado: ${c.expectedError ?: "OK"})"
            )
        }
        val elapsed = (System.nanoTime() - t0) / 1_000_000L
        return SuiteExecutionSummary(
            suiteName = "Corpus de Auditoría",
            passedCount = checks.count { it.passed },
            totalCount = checks.size,
            durationMs = elapsed.coerceAtLeast(1L),
            note = "12 casos fronterizos y semánticos del protocolo NEUROBIN-TP.",
            checks = checks
        )
    }
}
