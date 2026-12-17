package com.example.domain

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

data class PhaseAnalysis(
    val trainA: List<Double>,
    val trainB: List<Double>,
    val wrappedTrainA: List<Double>,
    val windowT: Double,
    val tau: Double,
    val phaseShiftCycles: Double,
    val binCountM: Int,
    val binCapacityL: Int,
    val analyticDistance: Double,
    val symmetricCheckDiff: Double,
    val occupancyBinsA: List<Int>,
    val occupancyBinsWrappedA: List<Int>,
    val saturated: Boolean,
    val collapseMetricC: Double,
    val boundsPassed: Boolean
)

sealed class PhaseOutcome {
    data class Success(val analysis: PhaseAnalysis) : PhaseOutcome()
    data class Error(val code: String, val message: String) : PhaseOutcome()
}

data class PhasePreset(
    val id: String,
    val name: String,
    val description: String,
    val trainA: String,
    val trainB: String,
    val windowT: String,
    val tau: String,
    val phaseShift: String,
    val binsM: String,
    val capacityL: String
)

object PhaseEngine {
    const val MAX_EVENTS = 10_000

    val presets: List<PhasePreset> = listOf(
        PhasePreset(
            id = "analytic_ref",
            name = "Referencia analítica (1 evento)",
            description = "Un evento en A y uno en B verificando √(2·(1 − e^(−|Δt|/τ))).",
            trainA = "1.0",
            trainB = "2.5",
            windowT = "10.0",
            tau = "1.5",
            phaseShift = "0.0",
            binsM = "8",
            capacityL = "4"
        ),
        PhasePreset(
            id = "half_cycle",
            name = "Desfase medio ciclo (0.5)",
            description = "Desplaza los eventos medio período preservando exactamente el conteo total.",
            trainA = "0.5, 2.0, 4.2, 7.5, 9.1",
            trainB = "1.0, 2.5, 5.5, 7.8, 9.4",
            windowT = "10.0",
            tau = "1.0",
            phaseShift = "0.5",
            binsM = "10",
            capacityL = "3"
        ),
        PhasePreset(
            id = "saturation",
            name = "Saturación de ocupación",
            description = "Concentra eventos en un mismo bin para activar la alerta determinista de saturación.",
            trainA = "1.1, 1.2, 1.3, 1.4, 1.5, 6.2",
            trainB = "1.1, 2.5, 4.0, 6.2",
            windowT = "10.0",
            tau = "0.8",
            phaseShift = "0.0",
            binsM = "5",
            capacityL = "3"
        ),
        PhasePreset(
            id = "full_cycle_id",
            name = "Identidad ciclo completo (1.0)",
            description = "Rotación de fase 1.0 ciclo regresa el tren de eventos exactamente a su estado original.",
            trainA = "0.25, 3.5, 6.75, 9.5",
            trainB = "0.25, 3.5, 6.75, 9.5",
            windowT = "10.0",
            tau = "1.2",
            phaseShift = "1.0",
            binsM = "8",
            capacityL = "4"
        )
    )

    fun parseTrain(raw: String, windowT: Double): Result<List<Double>> {
        if (!windowT.isFinite() || windowT <= 0.0) {
            return Result.failure(IllegalArgumentException("ERR_INVALID_T"))
        }
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return Result.success(emptyList())
        val tokens = trimmed.split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }
        if (tokens.size > MAX_EVENTS) {
            return Result.failure(IllegalArgumentException("ERR_EVENT_CAP"))
        }
        val values = ArrayList<Double>(tokens.size)
        for (tok in tokens) {
            val v = tok.toDoubleOrNull()
                ?: return Result.failure(IllegalArgumentException("ERR_NONNUMERIC"))
            if (!v.isFinite()) return Result.failure(IllegalArgumentException("ERR_NONNUMERIC"))
            if (v < 0.0) return Result.failure(IllegalArgumentException("ERR_NEGATIVE_TIME"))
            if (v >= windowT) return Result.failure(IllegalArgumentException("ERR_T_BOUNDARY"))
            values.add(v)
        }
        values.sort()
        return Result.success(values)
    }

    fun kernelInnerProduct(a: List<Double>, b: List<Double>, tau: Double): Double {
        var sum = 0.0
        for (ta in a) {
            for (tb in b) {
                sum += exp(-abs(ta - tb) / tau)
            }
        }
        return sum
    }

    fun vanRossumDistance(a: List<Double>, b: List<Double>, tau: Double): Double {
        require(tau.isFinite() && tau > 0.0) { "ERR_INVALID_TAU" }
        val kaa = kernelInnerProduct(a, a, tau)
        val kbb = kernelInnerProduct(b, b, tau)
        val kab = kernelInnerProduct(a, b, tau)
        val sq = max(0.0, kaa + kbb - 2.0 * kab)
        return sqrt(sq)
    }

    fun wrapPhase(train: List<Double>, windowT: Double, cycles: Double): List<Double> {
        val shift = cycles * windowT
        return train.map { t ->
            var wrapped = (t + shift) % windowT
            if (wrapped < 0.0) wrapped += windowT
            // Guard tiny floating rounding up to T
            if (wrapped >= windowT) wrapped = 0.0
            wrapped
        }.sorted()
    }

    fun computeOccupancyBins(train: List<Double>, windowT: Double, m: Int): List<Int> {
        val bins = IntArray(m)
        for (t in train) {
            val rawBin = floor((t / windowT) * m).toInt()
            val clamped = rawBin.coerceIn(0, m - 1)
            bins[clamped]++
        }
        return bins.toList()
    }

    fun evaluateCollapseBounds(
        binsOriginal: List<Int>,
        binsShifted: List<Int>,
        maxAllowedCollapseC: Double
    ): Pair<Double, Boolean> {
        require(binsOriginal.size == binsShifted.size) { "ERR_DIMENSION_MISMATCH" }
        if (binsOriginal.isEmpty()) return 0.0 to true
        val diff = binsOriginal.indices.sumOf { abs(binsOriginal[it] - binsShifted[it]) }.toDouble()
        val total = max(1, binsOriginal.sum()).toDouble()
        val c = diff / (2.0 * total)
        return c to (c <= maxAllowedCollapseC + 1e-12)
    }

    fun analyze(
        rawTrainA: String,
        rawTrainB: String,
        windowTStr: String,
        tauStr: String,
        phaseShiftStr: String,
        binsMStr: String,
        capacityLStr: String,
        maxCollapseC: Double = 0.35
    ): PhaseOutcome {
        val windowT = windowTStr.trim().toDoubleOrNull()
        if (windowT == null || !windowT.isFinite() || windowT <= 0.0) {
            return PhaseOutcome.Error("ERR_INVALID_T", "La ventana T debe ser un número positivo.")
        }
        val tau = tauStr.trim().toDoubleOrNull()
        if (tau == null || !tau.isFinite() || tau <= 0.0) {
            return PhaseOutcome.Error("ERR_INVALID_TAU", "La constante de decaimiento τ debe ser > 0.")
        }
        val phaseShift = phaseShiftStr.trim().toDoubleOrNull()
        if (phaseShift == null || !phaseShift.isFinite()) {
            return PhaseOutcome.Error("ERR_INVALID_PHASE", "El desfase de ciclos debe ser numérico.")
        }
        val mDouble = binsMStr.trim().toDoubleOrNull()
        if (mDouble == null || !mDouble.isFinite() || mDouble < 1.0 || mDouble != floor(mDouble)) {
            return PhaseOutcome.Error("ERR_FRACTIONAL_M", "El número de bins m debe ser un entero ≥ 1 (se rechazan fracciones).")
        }
        val m = mDouble.toInt().coerceAtMost(512)
        val lDouble = capacityLStr.trim().toDoubleOrNull()
        if (lDouble == null || !lDouble.isFinite() || lDouble < 1.0 || lDouble != floor(lDouble)) {
            return PhaseOutcome.Error("ERR_INVALID_L", "La capacidad L por bin debe ser un entero ≥ 1.")
        }
        val capacityL = lDouble.toInt()

        val parsedA = parseTrain(rawTrainA, windowT).getOrElse { err ->
            return PhaseOutcome.Error(err.message ?: "ERR_PARSE_A", mapParseError("Tren A", err.message))
        }
        val parsedB = parseTrain(rawTrainB, windowT).getOrElse { err ->
            return PhaseOutcome.Error(err.message ?: "ERR_PARSE_B", mapParseError("Tren B", err.message))
        }

        val dAB = vanRossumDistance(parsedA, parsedB, tau)
        val dBA = vanRossumDistance(parsedB, parsedA, tau)
        val wrappedA = wrapPhase(parsedA, windowT, phaseShift)
        val binsA = computeOccupancyBins(parsedA, windowT, m)
        val binsWrapped = computeOccupancyBins(wrappedA, windowT, m)
        val saturated = binsA.any { it > capacityL } || binsWrapped.any { it > capacityL }
        val (collapseC, boundsOk) = evaluateCollapseBounds(binsA, binsWrapped, maxCollapseC)

        return PhaseOutcome.Success(
            PhaseAnalysis(
                trainA = parsedA,
                trainB = parsedB,
                wrappedTrainA = wrappedA,
                windowT = windowT,
                tau = tau,
                phaseShiftCycles = phaseShift,
                binCountM = m,
                binCapacityL = capacityL,
                analyticDistance = dAB,
                symmetricCheckDiff = abs(dAB - dBA),
                occupancyBinsA = binsA,
                occupancyBinsWrappedA = binsWrapped,
                saturated = saturated,
                collapseMetricC = collapseC,
                boundsPassed = boundsOk
            )
        )
    }

    private fun mapParseError(label: String, code: String?): String = when (code) {
        "ERR_NEGATIVE_TIME" -> "$label contiene tiempos negativos (deben estar en [0, T))."
        "ERR_T_BOUNDARY" -> "$label contiene eventos ≥ T (la frontera T es exclusiva)."
        "ERR_NONNUMERIC" -> "$label contiene tokens no numéricos."
        "ERR_EVENT_CAP" -> "$label excede el límite máximo de $MAX_EVENTS eventos."
        else -> "Error al analizar $label."
    }

    /**
     * Runs all 24 deterministic Phase Lab tests matching the evidence manifest.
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

        check("PH-01", "one-event analytic reference") {
            val d = vanRossumDistance(listOf(1.0), listOf(2.5), 1.5)
            val ref = sqrt(2.0 * (1.0 - exp(-1.5 / 1.5)))
            (abs(d - ref) < 1e-12) to "d=%.9f, ref=%.9f".format(d, ref)
        }
        check("PH-02", "empty trains") {
            val d = vanRossumDistance(emptyList(), emptyList(), 1.0)
            (d == 0.0) to "d=$d"
        }
        check("PH-03", "single event versus empty") {
            val d = vanRossumDistance(listOf(3.0), emptyList(), 1.0)
            (abs(d - 1.0) < 1e-12) to "d=$d"
        }
        check("PH-04", "identical repeated events") {
            val d = vanRossumDistance(listOf(2.0, 2.0, 5.0), listOf(2.0, 2.0, 5.0), 0.7)
            (d < 1e-12) to "d=$d"
        }
        check("PH-05", "metric symmetry") {
            val a = listOf(0.5, 2.1, 6.4)
            val b = listOf(1.2, 4.9, 8.0, 9.1)
            val diff = abs(vanRossumDistance(a, b, 1.3) - vanRossumDistance(b, a, 1.3))
            (diff < 1e-12) to "|d(A,B)-d(B,A)|=$diff"
        }
        check("PH-06", "parsing sorting and repeated events") {
            val parsed = parseTrain("4.0, 1.0 4.0, 2.5", 10.0).getOrThrow()
            (parsed == listOf(1.0, 2.5, 4.0, 4.0)) to parsed.toString()
        }
        check("PH-07", "empty input allowed") {
            val parsed = parseTrain("   ", 10.0).getOrThrow()
            parsed.isEmpty() to "count=${parsed.size}"
        }
        check("PH-08", "exclude T boundary") {
            val res = parseTrain("0.0, 10.0", 10.0)
            (res.isFailure && res.exceptionOrNull()?.message == "ERR_T_BOUNDARY") to "Rechaza t == T"
        }
        check("PH-09", "reject negative") {
            val res = parseTrain("-0.01, 2.0", 10.0)
            (res.isFailure && res.exceptionOrNull()?.message == "ERR_NEGATIVE_TIME") to "Rechaza t < 0"
        }
        check("PH-10", "reject nonnumeric") {
            val res = parseTrain("1.0, xyz, 2.0", 10.0)
            (res.isFailure && res.exceptionOrNull()?.message == "ERR_NONNUMERIC") to "Rechaza token no numérico"
        }
        check("PH-11", "cap event count") {
            val over = (0..MAX_EVENTS).joinToString(",") { "1.0" }
            val res = parseTrain(over, 10.0)
            (res.isFailure && res.exceptionOrNull()?.message == "ERR_EVENT_CAP") to "Tope $MAX_EVENTS aplicado"
        }
        check("PH-12", "invalid tau") {
            val res = analyze("1.0", "2.0", "10.0", "0.0", "0.0", "4", "4")
            (res is PhaseOutcome.Error && res.code == "ERR_INVALID_TAU") to "Rechaza τ ≤ 0"
        }
        check("PH-13", "phase half cycle") {
            val w = wrapPhase(listOf(1.0, 6.0), 10.0, 0.5)
            val ok = abs(w[0] - 1.0) < 1e-9 && abs(w[1] - 6.0) < 1e-9
            ok to "1.0->6.0, 6.0->1.0"
        }
        check("PH-14", "phase wrap preserves count") {
            val orig = listOf(0.0, 2.5, 2.5, 9.99)
            val w = wrapPhase(orig, 10.0, 0.37)
            (w.size == orig.size) to "count=${w.size}"
        }
        check("PH-15", "full cycle identity") {
            val orig = listOf(0.5, 3.25, 8.75)
            val w = wrapPhase(orig, 10.0, 1.0)
            val ok = orig.indices.all { abs(orig[it] - w[it]) < 1e-12 }
            ok to "Rotación 1.0 ciclo invariante"
        }
        check("PH-16", "zero cycle identity") {
            val orig = listOf(0.5, 3.25, 8.75)
            val w = wrapPhase(orig, 10.0, 0.0)
            (w == orig) to "Rotación 0.0 ciclo idéntica"
        }
        check("PH-17", "occupancy boundary bin") {
            val bins = computeOccupancyBins(listOf(0.0, 9.999999), 10.0, 5)
            (bins == listOf(1, 0, 0, 0, 1)) to "bins=$bins"
        }
        check("PH-18", "reject fractional m") {
            val res = analyze("1.0", "2.0", "10.0", "1.0", "0.0", "4.5", "3")
            (res is PhaseOutcome.Error && res.code == "ERR_FRACTIONAL_M") to "Rechaza m=4.5"
        }
        check("PH-19", "count collapse fails strict bounds") {
            val (_, passed) = evaluateCollapseBounds(listOf(4, 0, 0, 0), listOf(0, 0, 4, 0), maxAllowedCollapseC = 0.2)
            (!passed) to "Colapso C=1.0 falla cota estricta 0.2"
        }
        check("PH-20", "broad bounds accept collapse") {
            val (_, passed) = evaluateCollapseBounds(listOf(4, 0, 0, 0), listOf(0, 0, 4, 0), maxAllowedCollapseC = 1.0)
            passed to "Cota amplia 1.0 acepta C=1.0"
        }
        check("PH-21", "identity passes with C=0") {
            val (c, passed) = evaluateCollapseBounds(listOf(2, 1, 3, 0), listOf(2, 1, 3, 0), maxAllowedCollapseC = 0.0)
            (c == 0.0 && passed) to "C=$c, passed=$passed"
        }
        check("PH-22", "saturation signalled") {
            val res = analyze("1.1, 1.2, 1.3, 1.4", "2.0", "10.0", "1.0", "0.0", "5", "2") as PhaseOutcome.Success
            res.analysis.saturated to "Saturación detectada (> L=2)"
        }
        check("PH-23", "invalid L rejected") {
            val res = analyze("1.0", "2.0", "10.0", "1.0", "0.0", "5", "0")
            (res is PhaseOutcome.Error && res.code == "ERR_INVALID_L") to "Rechaza L ≤ 0"
        }
        check("PH-24", "dimension mismatch rejected") {
            val threw = try {
                evaluateCollapseBounds(listOf(1, 2), listOf(1, 2, 3), 0.5)
                false
            } catch (e: IllegalArgumentException) {
                e.message == "ERR_DIMENSION_MISMATCH"
            }
            threw to "Rechaza vectores de bins con distinta dimensión"
        }

        val elapsed = (System.nanoTime() - t0) / 1_000_000L
        return SuiteExecutionSummary(
            suiteName = "Fase",
            passedCount = checks.count { it.passed },
            totalCount = checks.size,
            durationMs = elapsed.coerceAtLeast(1L),
            note = "24 pruebas analíticas de fase, simetría, envoltura y ocupación.",
            checks = checks
        )
    }
}
