package com.example.domain

import java.math.BigInteger
import java.util.Locale
import kotlin.random.Random

/**
 * Exact rational number p/q with q > 0 and gcd(|p|, q) = 1.
 * Prevents IEEE-754 rounding drift on periodic fractions (e.g. 2/3) and boundary thresholds (e.g. 166/167 vs 0.9940).
 */
data class Rational(val num: BigInteger, val den: BigInteger) : Comparable<Rational> {
    init {
        require(den > BigInteger.ZERO) { "Denominator must be positive" }
    }

    override fun compareTo(other: Rational): Int {
        return (num * other.den).compareTo(other.num * den)
    }

    fun toDouble(): Double = num.toDouble() / den.toDouble()

    fun toExactFractionText(): String = if (den == BigInteger.ONE) {
        num.toString()
    } else {
        "$num/$den"
    }

    fun toDecimalString(decimals: Int = 6): String {
        return String.format(Locale.US, "%.${decimals}f", toDouble())
    }

    companion object {
        val ZERO = Rational(BigInteger.ZERO, BigInteger.ONE)
        val ONE = Rational(BigInteger.ONE, BigInteger.ONE)
        val H_THRESHOLD = fromDecimalOrFraction("0.9998")!!
        val EPSILON_THRESHOLD = fromDecimalOrFraction("0.9940")!!

        fun of(numerator: Long, denominator: Long): Rational {
            require(denominator > 0L) { "Denominator must be positive" }
            return reduce(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator))
        }

        fun reduce(numerator: BigInteger, denominator: BigInteger): Rational {
            require(denominator != BigInteger.ZERO) { "Zero denominator" }
            val sign = if (denominator < BigInteger.ZERO) -1 else 1
            val n = if (sign < 0) numerator.negate() else numerator
            val d = if (sign < 0) denominator.negate() else denominator
            val g = n.abs().gcd(d)
            return Rational(n / g, d / g)
        }

        fun fromDecimalOrFraction(raw: String): Rational? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.contains('/')) {
                val parts = trimmed.split('/')
                if (parts.size != 2) return null
                val n = parts[0].trim().toBigIntegerOrNull() ?: return null
                val d = parts[1].trim().toBigIntegerOrNull() ?: return null
                if (d <= BigInteger.ZERO) return null
                return reduce(n, d)
            }
            // Parse exact decimal string including ".9940" or "0.9998"
            val decimalRegex = Regex("""^[+-]?(\d+(\.\d*)?|\.\d+)$""")
            if (!decimalRegex.matches(trimmed)) return null
            val negative = trimmed.startsWith('-')
            val unsigned = trimmed.removePrefix("-").removePrefix("+")
            val dotIdx = unsigned.indexOf('.')
            val rawNum: BigInteger
            val rawDen: BigInteger
            if (dotIdx == -1) {
                rawNum = unsigned.toBigIntegerOrNull() ?: return null
                rawDen = BigInteger.ONE
            } else {
                val intPart = unsigned.substring(0, dotIdx).ifEmpty { "0" }
                val fracPart = unsigned.substring(dotIdx + 1)
                val digits = intPart + fracPart
                rawNum = digits.toBigIntegerOrNull() ?: return null
                rawDen = BigInteger.TEN.pow(fracPart.length)
            }
            val signedNum = if (negative) rawNum.negate() else rawNum
            return reduce(signedNum, rawDen)
        }
    }
}

enum class TiePolicy(val code: String, val label: String) {
    LOWEST_INDEX("lowest_index", "Menor índice"),
    ALL_TIES("all_ties", "Todos los empates");

    companion object {
        fun fromCode(code: String): TiePolicy? = entries.firstOrNull { it.code == code }
    }
}

data class BinaryObservation(
    val index: Int,
    val label: String,
    val bits: String
)

data class PairwiseMetric(
    val i: Int,
    val j: Int,
    val labelI: String,
    val labelJ: String,
    val hammingDistance: Int,
    val bitLength: Int,
    val beta: Rational,
    val meetsThreshold: Boolean
)

data class DirectedChoice(
    val sourceIndex: Int,
    val sourceLabel: String,
    val targetIndices: List<Int>,
    val bestBeta: Rational?,
    val isIsolated: Boolean
)

data class MultiVectorAnalysis(
    val observations: List<BinaryObservation>,
    val bitLength: Int,
    val threshold: Rational,
    val tiePolicy: TiePolicy,
    val maxDiscrepanciesAtThreshold: Int,
    val maxDiscrepanciesAtH: Int,
    val maxDiscrepanciesAtEpsilon: Int,
    val pairs: List<PairwiseMetric>,
    val edges: List<PairwiseMetric>,
    val connectedComponents: List<List<Int>>,
    val directedChoices: List<DirectedChoice>,
    val vmComponents: List<List<Int>>
)

sealed class MultiVectorOutcome {
    data class Success(val analysis: MultiVectorAnalysis) : MultiVectorOutcome()
    data class Error(val code: String, val message: String) : MultiVectorOutcome()
}

data class WorkbookSheet(
    val name: String,
    val headers: List<String>,
    val rows: List<List<String>>
)

data class MultiVectorPreset(
    val id: String,
    val name: String,
    val description: String,
    val rawInput: String,
    val thresholdText: String,
    val tiePolicy: TiePolicy
)

object MultiVectorEngine {
    const val MAX_ROWS = 60
    const val MAX_BIT_LENGTH = 100_000
    const val MAX_COMPARISON_BUDGET = 20_000_000L
    const val MAX_RAW_TEXT_CHARS = 1_500_000
    private val VALID_LABEL_REGEX = Regex("""^[A-Za-z0-9._-]{1,32}$""")

    val presets: List<MultiVectorPreset> = listOf(
        MultiVectorPreset(
            id = "bridge",
            name = "Puente (CC=1, VM=2)",
            description = "Un nodo puente une dos pares estrechos: 1 componente conexo, 2 grupos VM.",
            rawInput = """
                A1: 1111110000
                A2: 1111100000
                P0: 1110000111
                B1: 0000001111
                B2: 0000011111
            """.trimIndent(),
            thresholdText = "0.5",
            tiePolicy = TiePolicy.LOWEST_INDEX
        ),
        MultiVectorPreset(
            id = "chain_tie",
            name = "Cadena con empate",
            description = "Compara cómo 'Menor índice' divide una cadena simétrica (VM=2) mientras 'Todos los empates' la une (VM=1).",
            rawInput = """
                D0: 10000000
                A1: 11110000
                B2: 11100000
                C3: 11000000
            """.trimIndent(),
            thresholdText = "0.75",
            tiePolicy = TiePolicy.LOWEST_INDEX
        ),
        MultiVectorPreset(
            id = "boundary_167",
            name = "Frontera m=167 (ε=0.9940)",
            description = "Primera longitud que separa H=0.9998 (0 errores) y ε=0.9940 (1 error: 166/167 ≥ 0.9940).",
            rawInput = buildString {
                val base = "1".repeat(167)
                val oneFlip = "0" + "1".repeat(166)
                val twoFlips = "00" + "1".repeat(165)
                appendLine("Ref167: $base")
                appendLine("Delta1: $oneFlip")
                appendLine("Delta2: $twoFlips")
            }.trimEnd(),
            thresholdText = "0.9940",
            tiePolicy = TiePolicy.LOWEST_INDEX
        ),
        MultiVectorPreset(
            id = "periodic_two_thirds",
            name = "Periódica 2/3 exacta",
            description = "Demuestra comparación racional exacta sin redondeo flotante en β = 2/3.",
            rawInput = """
                V0: 111
                V1: 110
                V2: 100
            """.trimIndent(),
            thresholdText = "2/3",
            tiePolicy = TiePolicy.ALL_TIES
        ),
        MultiVectorPreset(
            id = "duplicates_isolated",
            name = "Duplicados + Aislado (u=1)",
            description = "A umbral exacto u=1 solo enlazan duplicados idénticos; el nodo aislado no elige.",
            rawInput = """
                D1: 10101010
                D2: 10101010
                ISO: 10101011
            """.trimIndent(),
            thresholdText = "1",
            tiePolicy = TiePolicy.LOWEST_INDEX
        )
    )

    fun maxAllowedDiscrepancies(m: Int, threshold: Rational): Int {
        // d <= floor(m * (1 - t)) = floor(m * (den - num) / den)
        val num = BigInteger.valueOf(m.toLong()) * (threshold.den - threshold.num)
        return (num / threshold.den).toInt().coerceAtLeast(0)
    }

    fun analyze(
        rawInput: String,
        thresholdInput: String,
        tiePolicyCode: String
    ): MultiVectorOutcome {
        val policy = TiePolicy.fromCode(tiePolicyCode)
            ?: return MultiVectorOutcome.Error("ERR_INVALID_POLICY", "Política de empate no admitida: $tiePolicyCode")
        val threshold = Rational.fromDecimalOrFraction(thresholdInput)
            ?: return MultiVectorOutcome.Error("ERR_INVALID_THRESHOLD", "Umbral inválido: $thresholdInput")
        if (threshold < Rational.ZERO || threshold > Rational.ONE) {
            return MultiVectorOutcome.Error("ERR_THRESHOLD_RANGE", "El umbral debe estar en [0, 1].")
        }
        return analyze(rawInput, threshold, policy)
    }

    fun analyze(
        rawInput: String,
        threshold: Rational,
        tiePolicy: TiePolicy
    ): MultiVectorOutcome {
        if (rawInput.length > MAX_RAW_TEXT_CHARS) {
            return MultiVectorOutcome.Error(
                "ERR_TEXT_LIMIT",
                "Texto de entrada excesivo (${rawInput.length} > $MAX_RAW_TEXT_CHARS caracteres)."
            )
        }
        if (threshold < Rational.ZERO || threshold > Rational.ONE) {
            return MultiVectorOutcome.Error("ERR_THRESHOLD_RANGE", "El umbral debe estar en [0, 1].")
        }

        val normalizedLines = rawInput
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (normalizedLines.isEmpty()) {
            return MultiVectorOutcome.Error("ERR_EMPTY_INPUT", "Entrada vacía: proporcione al menos 2 vectores binarios.")
        }
        if (normalizedLines.size < 2) {
            return MultiVectorOutcome.Error("ERR_SINGLE_VECTOR", "Se requieren al menos 2 vectores para comparar pares.")
        }
        if (normalizedLines.size > MAX_ROWS) {
            return MultiVectorOutcome.Error(
                "ERR_ROW_LIMIT",
                "Se excedió el límite de $MAX_ROWS filas (${normalizedLines.size})."
            )
        }

        val observations = ArrayList<BinaryObservation>(normalizedLines.size)
        var expectedLen = -1

        for ((idx, line) in normalizedLines.withIndex()) {
            val label: String
            val bitsRaw: String
            val colonIdx = line.indexOf(':')
            if (colonIdx >= 0) {
                label = line.substring(0, colonIdx).trim()
                bitsRaw = line.substring(colonIdx + 1).trim()
                if (!VALID_LABEL_REGEX.matches(label)) {
                    return MultiVectorOutcome.Error(
                        "ERR_INVALID_LABEL",
                        "Etiqueta no admitida en fila ${idx + 1}: '$label'. Use solo [A-Za-z0-9._-]."
                    )
                }
            } else {
                val tokens = line.split(Regex("\\s+"))
                if (tokens.size == 1) {
                    label = "V${idx + 1}"
                    bitsRaw = tokens[0]
                } else if (tokens.size == 2 && tokens[1].all { it == '0' || it == '1' }) {
                    label = tokens[0]
                    bitsRaw = tokens[1]
                    if (!VALID_LABEL_REGEX.matches(label)) {
                        return MultiVectorOutcome.Error(
                            "ERR_INVALID_LABEL",
                            "Etiqueta no admitida en fila ${idx + 1}: '$label'."
                        )
                    }
                } else {
                    // Check if spaces inside raw bits or malformed label
                    val compact = line.replace(" ", "")
                    if (compact.all { it == '0' || it == '1' }) {
                        label = "V${idx + 1}"
                        bitsRaw = compact
                    } else {
                        return MultiVectorOutcome.Error(
                            "ERR_INVALID_LABEL",
                            "Formato o etiqueta no admitida en fila ${idx + 1}."
                        )
                    }
                }
            }

            val bits = bitsRaw.replace(" ", "")
            if (bits.isEmpty()) {
                return MultiVectorOutcome.Error("ERR_NON_BINARY", "Vector vacío en fila ${idx + 1}.")
            }
            if (bits.length > MAX_BIT_LENGTH) {
                return MultiVectorOutcome.Error(
                    "ERR_LENGTH_LIMIT",
                    "Longitud de vector (${bits.length}) excede el máximo de $MAX_BIT_LENGTH bits."
                )
            }
            if (!bits.all { it == '0' || it == '1' }) {
                return MultiVectorOutcome.Error(
                    "ERR_NON_BINARY",
                    "Caracteres no binarios detectados en fila ${idx + 1} ('$label')."
                )
            }
            if (expectedLen == -1) {
                expectedLen = bits.length
            } else if (bits.length != expectedLen) {
                return MultiVectorOutcome.Error(
                    "ERR_UNEQUAL_LENGTH",
                    "Longitudes desiguales: fila ${idx + 1} tiene ${bits.length} bits, se esperaban $expectedLen."
                )
            }

            observations.add(BinaryObservation(index = idx, label = label, bits = bits))
        }

        val n = observations.size
        val m = expectedLen
        val pairCount = n.toLong() * (n - 1).toLong() / 2L
        val comparisonOps = pairCount * m.toLong()
        if (comparisonOps > MAX_COMPARISON_BUDGET) {
            return MultiVectorOutcome.Error(
                "ERR_BUDGET_EXCEEDED",
                "Presupuesto de comparaciones excedido ($comparisonOps > $MAX_COMPARISON_BUDGET operaciones)."
            )
        }

        val pairs = ArrayList<PairwiseMetric>(pairCount.toInt())
        val edges = ArrayList<PairwiseMetric>()
        val ccAdj = Array(n) { mutableListOf<Int>() }
        val betaMatrix = Array(n) { arrayOfNulls<Rational>(n) }

        for (i in 0 until n) {
            val bitsI = observations[i].bits
            for (j in i + 1 until n) {
                val bitsJ = observations[j].bits
                var dist = 0
                for (k in 0 until m) {
                    if (bitsI[k] != bitsJ[k]) dist++
                }
                val beta = Rational.of((m - dist).toLong(), m.toLong())
                val meets = beta >= threshold
                betaMatrix[i][j] = beta
                betaMatrix[j][i] = beta
                val metric = PairwiseMetric(
                    i = i,
                    j = j,
                    labelI = observations[i].label,
                    labelJ = observations[j].label,
                    hammingDistance = dist,
                    bitLength = m,
                    beta = beta,
                    meetsThreshold = meets
                )
                pairs.add(metric)
                if (meets) {
                    edges.add(metric)
                    ccAdj[i].add(j)
                    ccAdj[j].add(i)
                }
            }
        }

        val ccComponents = bfsComponents(n, ccAdj)

        // Compute directed greedy nearest-neighbor choices (VM)
        val directedChoices = ArrayList<DirectedChoice>(n)
        val vmAdj = Array(n) { mutableSetOf<Int>() }

        for (i in 0 until n) {
            var bestBeta: Rational? = null
            val candidates = mutableListOf<Int>()
            for (j in 0 until n) {
                if (i == j) continue
                val b = betaMatrix[i][j] ?: continue
                if (b < threshold) continue
                if (bestBeta == null || b > bestBeta) {
                    bestBeta = b
                    candidates.clear()
                    candidates.add(j)
                } else if (b == bestBeta) {
                    candidates.add(j)
                }
            }

            val chosen = when {
                candidates.isEmpty() -> emptyList()
                tiePolicy == TiePolicy.LOWEST_INDEX -> listOf(candidates.min())
                else -> candidates.sorted()
            }

            directedChoices.add(
                DirectedChoice(
                    sourceIndex = i,
                    sourceLabel = observations[i].label,
                    targetIndices = chosen,
                    bestBeta = bestBeta,
                    isIsolated = chosen.isEmpty()
                )
            )

            for (target in chosen) {
                vmAdj[i].add(target)
                vmAdj[target].add(i)
            }
        }

        val vmComponents = bfsComponents(n, Array(n) { idx -> vmAdj[idx].toMutableList() })

        return MultiVectorOutcome.Success(
            MultiVectorAnalysis(
                observations = observations,
                bitLength = m,
                threshold = threshold,
                tiePolicy = tiePolicy,
                maxDiscrepanciesAtThreshold = maxAllowedDiscrepancies(m, threshold),
                maxDiscrepanciesAtH = maxAllowedDiscrepancies(m, Rational.H_THRESHOLD),
                maxDiscrepanciesAtEpsilon = maxAllowedDiscrepancies(m, Rational.EPSILON_THRESHOLD),
                pairs = pairs,
                edges = edges,
                connectedComponents = ccComponents,
                directedChoices = directedChoices,
                vmComponents = vmComponents
            )
        )
    }

    private fun bfsComponents(n: Int, adj: Array<MutableList<Int>>): List<List<Int>> {
        val visited = BooleanArray(n)
        val components = mutableListOf<List<Int>>()
        val queue = ArrayDeque<Int>()
        for (start in 0 until n) {
            if (visited[start]) continue
            val comp = mutableListOf<Int>()
            visited[start] = true
            queue.addLast(start)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                comp.add(cur)
                for (nxt in adj[cur]) {
                    if (!visited[nxt]) {
                        visited[nxt] = true
                        queue.addLast(nxt)
                    }
                }
            }
            comp.sort()
            components.add(comp)
        }
        return components
    }

    /**
     * Serializable snapshot guaranteed NOT to contain raw binary vectors or bit prefixes.
     */
    fun buildSafeSnapshot(analysis: MultiVectorAnalysis): String = buildString {
        appendLine("{")
        appendLine("  \"rows\": ${analysis.observations.size},")
        appendLine("  \"bit_length_m\": ${analysis.bitLength},")
        appendLine("  \"threshold\": \"${analysis.threshold.toExactFractionText()}\",")
        appendLine("  \"tie_policy\": \"${analysis.tiePolicy.code}\",")
        appendLine("  \"limits\": { \"d_u\": ${analysis.maxDiscrepanciesAtThreshold}, \"d_H\": ${analysis.maxDiscrepanciesAtH}, \"d_eps\": ${analysis.maxDiscrepanciesAtEpsilon} },")
        appendLine("  \"edges_count\": ${analysis.edges.size},")
        appendLine("  \"cc_count\": ${analysis.connectedComponents.size},")
        appendLine("  \"vm_count\": ${analysis.vmComponents.size},")
        appendLine("  \"labels\": [${analysis.observations.joinToString(", ") { "\"${it.label}\"" }}],")
        appendLine("  \"vectors_redacted\": true")
        append("}")
    }

    /**
     * Six-sheet workbook representation: fractions stored strictly as text, zero formulas, zero raw vector cells.
     */
    fun buildSixSheetWorkbook(analysis: MultiVectorAnalysis): List<WorkbookSheet> {
        val summarySheet = WorkbookSheet(
            name = "Resumen",
            headers = listOf("Metrica", "Valor"),
            rows = listOf(
                listOf("Observaciones", analysis.observations.size.toString()),
                listOf("Longitud_m", analysis.bitLength.toString()),
                listOf("Umbral_u", analysis.threshold.toExactFractionText()),
                listOf("Politica_empate", analysis.tiePolicy.code),
                listOf("Aristas", analysis.edges.size.toString()),
                listOf("Componentes_CC", analysis.connectedComponents.size.toString()),
                listOf("Grupos_VM", analysis.vmComponents.size.toString())
            )
        )
        val pairsSheet = WorkbookSheet(
            name = "Pares",
            headers = listOf("Nodo_I", "Nodo_J", "Hamming_d", "Beta_exacta", "Cumple_umbral"),
            rows = analysis.pairs.map { p ->
                listOf(
                    p.labelI,
                    p.labelJ,
                    p.hammingDistance.toString(),
                    p.beta.toExactFractionText(),
                    if (p.meetsThreshold) "SI" else "NO"
                )
            }
        )
        val edgesSheet = WorkbookSheet(
            name = "Aristas",
            headers = listOf("Nodo_I", "Nodo_J", "Beta_exacta"),
            rows = analysis.edges.map { e ->
                listOf(e.labelI, e.labelJ, e.beta.toExactFractionText())
            }
        )
        val ccSheet = WorkbookSheet(
            name = "Grupos_CC",
            headers = listOf("Grupo_CC", "Miembros"),
            rows = analysis.connectedComponents.mapIndexed { idx, members ->
                listOf("CC_${idx + 1}", members.joinToString(",") { analysis.observations[it].label })
            }
        )
        val vmSheet = WorkbookSheet(
            name = "Grupos_VM",
            headers = listOf("Grupo_VM", "Miembros"),
            rows = analysis.vmComponents.mapIndexed { idx, members ->
                listOf("VM_${idx + 1}", members.joinToString(",") { analysis.observations[it].label })
            }
        )
        val assignmentsSheet = WorkbookSheet(
            name = "Asignaciones",
            headers = listOf("Origen", "Destinos", "Mejor_Beta", "Aislado"),
            rows = analysis.directedChoices.map { c ->
                listOf(
                    c.sourceLabel,
                    c.targetIndices.joinToString(",") { analysis.observations[it].label }.ifEmpty { "NINGUNO" },
                    c.bestBeta?.toExactFractionText() ?: "N/A",
                    if (c.isIsolated) "SI" else "NO"
                )
            }
        )
        return listOf(summarySheet, pairsSheet, edgesSheet, ccSheet, vmSheet, assignmentsSheet)
    }

    fun formatWorkbookAsText(analysis: MultiVectorAnalysis): String = buildString {
        val sheets = buildSixSheetWorkbook(analysis)
        sheets.forEach { sheet ->
            appendLine("=== HOJA: ${sheet.name} ===")
            appendLine(sheet.headers.joinToString("\t"))
            sheet.rows.forEach { row -> appendLine(row.joinToString("\t")) }
            appendLine()
        }
    }

    /**
     * Executes all 29 deterministic Multi-Vector verification checks, including 120 synthetic contrast sets
     * cross-verified against an independent BFS & exact BigInteger cross-product reference.
     */
    fun runVerificationSuite(): SuiteExecutionSummary {
        val t0 = System.nanoTime()
        val checks = mutableListOf<VerificationCheckResult>()

        fun check(id: String, title: String, block: () -> Pair<Boolean, String>) {
            val (ok, detail) = try {
                block()
            } catch (e: Exception) {
                false to "Excepción: ${e.message}"
            }
            checks.add(VerificationCheckResult(id, title, ok, detail))
        }

        val bridgeInput = """
            A1: 1111110000
            A2: 1111100000
            P0: 1110000111
            B1: 0000001111
            B2: 0000011111
        """.trimIndent()

        check("MV-01", "Puente: CC=1, VM=2") {
            val res = analyze(bridgeInput, Rational.of(1, 2), TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val ok = res.analysis.connectedComponents.size == 1 && res.analysis.vmComponents.size == 2
            ok to "CC=${res.analysis.connectedComponents.size}, VM=${res.analysis.vmComponents.size}"
        }

        check("MV-02", "Puente: aristas y fracciones exactas") {
            val res = analyze(bridgeInput, Rational.of(1, 2), TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val a1a2 = res.analysis.pairs.first { it.labelI == "A1" && it.labelJ == "A2" }
            val a2p0 = res.analysis.pairs.first { it.labelI == "A2" && it.labelJ == "P0" }
            val ok = a1a2.beta.toExactFractionText() == "9/10" && a2p0.beta.toExactFractionText() == "1/2" && res.analysis.edges.size >= 4
            ok to "β(A1,A2)=${a1a2.beta.toExactFractionText()}, β(A2,P0)=${a2p0.beta.toExactFractionText()}"
        }

        val chainInput = """
            D0: 10000000
            A1: 11110000
            B2: 11100000
            C3: 11000000
        """.trimIndent()

        check("MV-03", "Cadena: menor índice divide; todos los empates conectan") {
            val low = analyze(chainInput, Rational.of(3, 4), TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val all = analyze(chainInput, Rational.of(3, 4), TiePolicy.ALL_TIES) as MultiVectorOutcome.Success
            val ok = low.analysis.vmComponents.size == 2 && all.analysis.vmComponents.size == 1
            ok to "lowest_index VM=${low.analysis.vmComponents.size}, all_ties VM=${all.analysis.vmComponents.size}"
        }

        check("MV-04", "Elecciones dirigidas y política de empate explícitas") {
            val all = analyze(chainInput, Rational.of(3, 4), TiePolicy.ALL_TIES) as MultiVectorOutcome.Success
            val b2Choice = all.analysis.directedChoices[2]
            val c3Choice = all.analysis.directedChoices[3]
            val ok = b2Choice.targetIndices == listOf(1, 3) &&
                c3Choice.targetIndices == listOf(0, 2) &&
                all.analysis.tiePolicy == TiePolicy.ALL_TIES
            ok to "B2->${b2Choice.targetIndices}, C3->${c3Choice.targetIndices} bajo ${all.analysis.tiePolicy.code}"
        }

        check("MV-05", "Menor índice depende del orden") {
            val normal = analyze("X: 110\nY: 100\nZ: 000", Rational.of(2, 3), TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val reversed = analyze("Z: 000\nY: 100\nX: 110", Rational.of(2, 3), TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val yNormalTarget = normal.analysis.observations[normal.analysis.directedChoices[1].targetIndices.first()].label
            val yRevTarget = reversed.analysis.observations[reversed.analysis.directedChoices[1].targetIndices.first()].label
            val ok = yNormalTarget == "X" && yRevTarget == "Z"
            ok to "Y->$yNormalTarget vs orden invertido Y->$yRevTarget"
        }

        check("MV-06", "Aislados no eligen por debajo del umbral") {
            val res = analyze("A: 1111\nB: 0000", Rational.of(1, 2), TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val ok = res.analysis.directedChoices.all { it.isIsolated && it.targetIndices.isEmpty() }
            ok to "Aislados=${res.analysis.directedChoices.count { it.isIsolated }}/2"
        }

        check("MV-07", "Dos observaciones idénticas, no autocoincidencias") {
            val res = analyze("A: 1010\nB: 1010", Rational.ONE, TiePolicy.ALL_TIES) as MultiVectorOutcome.Success
            val noSelf = res.analysis.directedChoices[0].targetIndices == listOf(1) &&
                res.analysis.directedChoices[1].targetIndices == listOf(0)
            noSelf to "A->B y B->A sin bucles propios"
        }

        check("MV-08", "Duplicados más aislado a u=1") {
            val res = analyze("D1: 1010\nD2: 1010\nISO: 1011", Rational.ONE, TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val ok = res.analysis.connectedComponents.size == 2 && res.analysis.directedChoices[2].isIsolated
            ok to "CC=${res.analysis.connectedComponents.size}, ISO aislado=${res.analysis.directedChoices[2].isIsolated}"
        }

        check("MV-09", "Umbral cero incluye beta cero") {
            val res = analyze("A: 1111\nB: 0000", Rational.ZERO, TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val ok = res.analysis.edges.size == 1 && res.analysis.edges[0].beta == Rational.ZERO
            ok to "β=0 aceptada con u=0"
        }

        check("MV-10", "Igualdad exacta de umbral es inclusiva") {
            val res = analyze("A: 1110\nB: 1100", Rational.of(3, 4), TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val ok = res.analysis.edges.size == 1 && res.analysis.edges[0].beta == Rational.of(3, 4)
            ok to "β=3/4 == u=3/4 enlazada"
        }

        check("MV-11", "Frontera m=167, d=1, u=.9940") {
            val v1 = "1".repeat(167)
            val v2 = "0" + "1".repeat(166)
            val resEps = analyze("V1:$v1\nV2:$v2", ".9940", "lowest_index") as MultiVectorOutcome.Success
            val resH = analyze("V1:$v1\nV2:$v2", "0.9998", "lowest_index") as MultiVectorOutcome.Success
            val ok = resEps.analysis.edges.size == 1 && resH.analysis.edges.isEmpty() &&
                resEps.analysis.maxDiscrepanciesAtEpsilon == 1 && resEps.analysis.maxDiscrepanciesAtH == 0
            ok to "166/167 >= 497/500 (enlace en ε, rechazo en H)"
        }

        check("MV-12", "Frontera periódica 2/3 no redondeada") {
            val resExact = analyze("A:111\nB:110", "2/3", "lowest_index") as MultiVectorOutcome.Success
            val resAbove = analyze("A:111\nB:110", "0.6666667", "lowest_index") as MultiVectorOutcome.Success
            val ok = resExact.analysis.edges.size == 1 && resAbove.analysis.edges.isEmpty()
            ok to "2/3 == 2/3 (sí), 2/3 < 0.6666667 (no)"
        }

        check("MV-13", "Parsing CRLF, blancos y espacios") {
            val res = analyze("\r\n  A : 101 0 \r\n\r\n  B : 1010  \r\n", "1", "lowest_index")
            val ok = res is MultiVectorOutcome.Success && res.analysis.bitLength == 4 && res.analysis.edges.size == 1
            ok to "CRLF y espacios normalizados correctamente"
        }

        check("MV-14", "Rechazo: vacío") {
            val res = analyze("   \r\n  ", "0.5", "lowest_index")
            (res is MultiVectorOutcome.Error && res.code == "ERR_EMPTY_INPUT") to (res as? MultiVectorOutcome.Error)?.code.orEmpty()
        }

        check("MV-15", "Rechazo: un solo vector") {
            val res = analyze("A: 1010", "0.5", "lowest_index")
            (res is MultiVectorOutcome.Error && res.code == "ERR_SINGLE_VECTOR") to (res as? MultiVectorOutcome.Error)?.code.orEmpty()
        }

        check("MV-16", "Rechazo: longitudes desiguales") {
            val res = analyze("A: 1010\nB: 101", "0.5", "lowest_index")
            (res is MultiVectorOutcome.Error && res.code == "ERR_UNEQUAL_LENGTH") to (res as? MultiVectorOutcome.Error)?.code.orEmpty()
        }

        check("MV-17", "Rechazo: caracteres no binarios") {
            val res = analyze("A: 1020\nB: 1010", "0.5", "lowest_index")
            (res is MultiVectorOutcome.Error && res.code == "ERR_NON_BINARY") to (res as? MultiVectorOutcome.Error)?.code.orEmpty()
        }

        check("MV-18", "Rechazo: etiquetas no admitidas") {
            val res = analyze("=CMD(): 1010\nB: 1010", "0.5", "lowest_index")
            (res is MultiVectorOutcome.Error && res.code == "ERR_INVALID_LABEL") to (res as? MultiVectorOutcome.Error)?.code.orEmpty()
        }

        check("MV-19", "Rechazo de más de 60 filas") {
            val rows61 = (1..61).joinToString("\n") { "V$it: 10" }
            val res = analyze(rows61, "0.5", "lowest_index")
            (res is MultiVectorOutcome.Error && res.code == "ERR_ROW_LIMIT") to (res as? MultiVectorOutcome.Error)?.code.orEmpty()
        }

        check("MV-20", "Rechazo de longitud mayor que 100000") {
            val tooLong = "1".repeat(100_001)
            val res = analyze("A:$tooLong\nB:$tooLong", "0.5", "lowest_index")
            (res is MultiVectorOutcome.Error && res.code == "ERR_LENGTH_LIMIT") to (res as? MultiVectorOutcome.Error)?.code.orEmpty()
        }

        check("MV-21", "Rechazo del presupuesto de comparaciones") {
            // 30 rows -> 435 pairs * 50,000 bits = 21,750,000 > 20,000,000 (text ~1.5M, so use 30 rows x 48,000 = 1,440,000 chars -> 435 * 48,000 = 20,880,000)
            val bitStr = "1".repeat(48_000)
            val big = (1..30).joinToString("\n") { bitStr }
            val res = analyze(big, "0.5", "lowest_index")
            (res is MultiVectorOutcome.Error && res.code == "ERR_BUDGET_EXCEEDED") to (res as? MultiVectorOutcome.Error)?.code.orEmpty()
        }

        check("MV-22", "Rechazo de texto excesivo") {
            val huge = "0".repeat(MAX_RAW_TEXT_CHARS + 5)
            val res = analyze(huge, "0.5", "lowest_index")
            (res is MultiVectorOutcome.Error && res.code == "ERR_TEXT_LIMIT") to (res as? MultiVectorOutcome.Error)?.code.orEmpty()
        }

        check("MV-23", "Rechazo de umbrales inválidos y política inválida") {
            val r1 = analyze("A:10\nB:10", "1.2", "lowest_index")
            val r2 = analyze("A:10\nB:10", "abc", "lowest_index")
            val r3 = analyze("A:10\nB:10", "0.5", "random_policy")
            val ok = r1 is MultiVectorOutcome.Error && r2 is MultiVectorOutcome.Error && r3 is MultiVectorOutcome.Error
            ok to "Umbrales fuera de [0,1], NaN y políticas inválidas rechazados"
        }

        check("MV-24", "Caso máximo de filas con m=1") {
            val rows60 = (1..60).joinToString("\n") { "R$it: ${it % 2}" }
            val res = analyze(rows60, "1", "lowest_index")
            val ok = res is MultiVectorOutcome.Success && res.analysis.observations.size == 60 && res.analysis.connectedComponents.size == 2
            ok to "60 filas con m=1 -> 2 componentes exactos"
        }

        check("MV-25", "120 conjuntos sintéticos contra BFS y comparación exacta independiente") {
            val rng = Random(20261216)
            var matched = 0
            for (trial in 0 until 120) {
                val rows = rng.nextInt(3, 10)
                val m = rng.nextInt(4, 24)
                val vectors = List(rows) {
                    CharArray(m) { if (rng.nextBoolean()) '1' else '0' }.concatToString()
                }
                val uNum = rng.nextInt(0, m + 1)
                val uDen = m
                val threshold = Rational.of(uNum.toLong(), uDen.toLong())
                val policy = if (trial % 2 == 0) TiePolicy.LOWEST_INDEX else TiePolicy.ALL_TIES
                val input = vectors.mapIndexed { i, b -> "S$i: $b" }.joinToString("\n")
                val res = analyze(input, threshold, policy) as MultiVectorOutcome.Success

                // Independent reference BFS + exact integer cross-product
                val adj = Array(rows) { mutableListOf<Int>() }
                var refEdges = 0
                for (i in 0 until rows) {
                    for (j in i + 1 until rows) {
                        var matches = 0
                        for (k in 0 until m) if (vectors[i][k] == vectors[j][k]) matches++
                        if (matches.toLong() * uDen.toLong() >= uNum.toLong() * m.toLong()) {
                            adj[i].add(j)
                            adj[j].add(i)
                            refEdges++
                        }
                    }
                }
                val seen = BooleanArray(rows)
                var refCc = 0
                for (s in 0 until rows) {
                    if (!seen[s]) {
                        refCc++
                        val q = ArrayDeque<Int>()
                        q.addLast(s)
                        seen[s] = true
                        while (q.isNotEmpty()) {
                            val c = q.removeFirst()
                            for (nx in adj[c]) if (!seen[nx]) {
                                seen[nx] = true
                                q.addLast(nx)
                            }
                        }
                    }
                }
                if (res.analysis.edges.size == refEdges && res.analysis.connectedComponents.size == refCc) {
                    matched++
                }
            }
            (matched == 120) to "$matched/120 conjuntos sintéticos idénticos a referencia BFS"
        }

        check("MV-26", "Snapshot serializable sin vectores completos ni prefijos") {
            val sample = "Alpha: 101100110111\nBeta: 101100110110"
            val res = analyze(sample, "0.5", "lowest_index") as MultiVectorOutcome.Success
            val snap = buildSafeSnapshot(res.analysis)
            val ok = !snap.contains("101100110111") && !snap.contains("101100") && snap.contains("\"vectors_redacted\": true")
            ok to "Snapshot libre de vectores y prefijos"
        }

        check("MV-27", "Libro estructurado con seis hojas") {
            val res = analyze(bridgeInput, Rational.of(1, 2), TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val sheets = buildSixSheetWorkbook(res.analysis)
            (sheets.size == 6) to "Hojas: ${sheets.joinToString(", ") { it.name }}"
        }

        check("MV-28", "Libro: pares completos, fracciones como texto y sin fórmulas") {
            val res = analyze(bridgeInput, Rational.of(1, 2), TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val sheets = buildSixSheetWorkbook(res.analysis)
            val pairsSheet = sheets.first { it.name == "Pares" }
            val noFormulas = sheets.all { s -> s.rows.all { r -> r.all { cell -> !cell.startsWith("=") } } }
            val ok = pairsSheet.rows.size == 10 && noFormulas && pairsSheet.rows.any { it[3] == "9/10" }
            ok to "${pairsSheet.rows.size} pares, fracciones literales, 0 fórmulas"
        }

        check("MV-29", "Libro: grupos y asignaciones consistentes, sin celdas de vectores") {
            val res = analyze(bridgeInput, Rational.of(1, 2), TiePolicy.LOWEST_INDEX) as MultiVectorOutcome.Success
            val sheets = buildSixSheetWorkbook(res.analysis)
            val noVectors = sheets.all { s ->
                s.rows.all { r -> r.none { cell -> cell.length >= 8 && cell.all { ch -> ch == '0' || ch == '1' } } }
            }
            val ccSheet = sheets.first { it.name == "Grupos_CC" }
            val vmSheet = sheets.first { it.name == "Grupos_VM" }
            val ok = noVectors && ccSheet.rows.size == 1 && vmSheet.rows.size == 2
            ok to "CC=${ccSheet.rows.size}, VM=${vmSheet.rows.size}, sin celdas de vectores"
        }

        val elapsed = (System.nanoTime() - t0) / 1_000_000L
        return SuiteExecutionSummary(
            suiteName = "Multi-Vector",
            passedCount = checks.count { it.passed },
            totalCount = checks.size,
            durationMs = elapsed.coerceAtLeast(1L),
            note = "Incluye contraste de 120 conjuntos sintéticos contra BFS y producto cruzado exacto.",
            checks = checks
        )
    }
}
