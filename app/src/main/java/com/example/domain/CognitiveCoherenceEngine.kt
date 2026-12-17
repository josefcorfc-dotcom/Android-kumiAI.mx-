package com.example.domain

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

data class ExactReductionResult(
    val id: String,
    val title: String,
    val unit: String,
    val beforeText: String,
    val afterText: String,
    val isStrictUpperBoundAfter: Boolean,
    val exactFraction: Rational,
    val approx40SigFigs: String,
    val roundedOneDecimal: String,
    val authorStatedPercent: String?,
    val absoluteDiffText: String,
    val extraMetrics: List<Pair<String, String>>,
    val note: String?,
    val verifiedFlagLabel: String
) {
    val hasRoundingDiscrepancy: Boolean
        get() = authorStatedPercent != null && authorStatedPercent != roundedOneDecimal
}

data class UnverifiedAuthorClaim(
    val id: String,
    val title: String,
    val declaredSummary: String,
    val missingRequirement: String
)

data class CoherenceCalculatorInput(
    val complexityBefore: String = "14.8",
    val complexityAfter: String = "8.5",
    val debtDaysBefore: String = "5",
    val debtDaysAfter: String = "1.6",
    val hoursPerDay: String = "8",
    val ppuBeforeMs: String = "1120",
    val ppuAfterMs: String = "315",
    val slaTargetMs: String = "400",
    val ttftBeforeMs: String = "450",
    val ttftAfterMs: String = "360",
    val errorBeforePct: String = "1.4",
    val errorAfterUpperPct: String = "0.01"
)

data class CoherenceAuditSnapshot(
    val input: CoherenceCalculatorInput,
    val metrics: List<ExactReductionResult>,
    val parseError: String? = null
)

object CognitiveCoherenceEngine {
    const val DOCUMENT_VERSION = "2.6"
    const val CUTOFF_DATE = "2026-12-16"
    const val PROVENANCE =
        "Valores aportados por José Francisco Cantoriano Leyva en su descripción del ciclo cognitivo. No se aportaron en este intercambio las mediciones originales."
    const val SCOPE =
        "Revisión aritmética de cifras declaradas; no medición de un sistema, auditoría operativa, certificación ni prueba de aprendizaje."
    const val ARITHMETIC_SPEC =
        "Fracciones racionales exactas; expansión decimal periódica aproximada a 40 cifras significativas cuando corresponde; redondeo al decimal con ROUND_HALF_UP."
    const val LEARNING_STATUS =
        "INPUT/CORE/OUTPUT y escenario declarados; no regla de aprendizaje implementada ni mejora cognitiva demostrada."

    val unverifiedClaims: List<UnverifiedAuthorClaim> = listOf(
        UnverifiedAuthorClaim(
            id = "security_drift",
            title = "Deriva de seguridad (security_drift)",
            declaredSummary = "Línea base 0.8 · Umbral 0.2 · Declarado después: 0.0",
            missingRequirement = "Definición y mapeo de confianza: no aportados"
        ),
        UnverifiedAuthorClaim(
            id = "confidence_w",
            title = "Confianza W (confidence_w)",
            declaredSummary = "Cota inferior inclusiva declarada: ≥ 0.99",
            missingRequirement = "Calibración probabilística: no aportada"
        ),
        UnverifiedAuthorClaim(
            id = "key_rotation_ms",
            title = "Rotación de llaves (key_rotation_ms)",
            declaredSummary = "Cota superior exclusiva declarada: < 500 ms",
            missingRequirement = "Condiciones de inicio, fin y completitud: no aportadas"
        ),
        UnverifiedAuthorClaim(
            id = "test_coverage_percent",
            title = "Cobertura de pruebas (test_coverage)",
            declaredSummary = "Cota inferior exclusiva declarada: > 92%",
            missingRequirement = "Tipo de cobertura y reporte: no aportados"
        ),
        UnverifiedAuthorClaim(
            id = "availability_percent",
            title = "Disponibilidad declarada",
            declaredSummary = "Valor declarado: 99.98%",
            missingRequirement = "Ventana de medición y SLI: no aportados"
        ),
        UnverifiedAuthorClaim(
            id = "hsm_fips_140_3_level_3",
            title = "HSM FIPS 140-3 Nivel 3",
            declaredSummary = "Nivel criptográfico declarado",
            missingRequirement = "Certificado, módulo, versión y configuración: no aportados"
        ),
        UnverifiedAuthorClaim(
            id = "legally_binding_process",
            title = "Proceso legalmente vinculante",
            declaredSummary = "Carácter vinculante declarado",
            missingRequirement = "Instrumento legal o contractual: no aportado"
        )
    )

    val requiredEvidence: List<String> = listOf(
        "Definiciones y versiones de métricas",
        "Exportaciones autorizadas ELK/SonarQube y configuración",
        "Código base/candidato y aprobación CI/CD",
        "Muestras JMeter/APM, conteos, carga y entorno comparables",
        "Registros KMS/HSM y certificado aplicable sin secretos",
        "Ventana y definición de SLA/disponibilidad",
        "Fundamento y autorización legal/contractual cuando procedan"
    )

    private val MC_40 = MathContext(40, RoundingMode.HALF_UP)

    fun exactReductionPercent(before: Rational, after: Rational): Rational {
        // ((before - after) / before) * 100
        val diffNum = before.num * after.den - after.num * before.den
        val diffDen = before.den * after.den
        val num = diffNum * before.den * BigInteger.valueOf(100)
        val den = diffDen * before.num
        return Rational.reduce(num, den)
    }

    fun formatApprox40SigFigs(r: Rational): String {
        val bdNum = BigDecimal(r.num)
        val bdDen = BigDecimal(r.den)
        // Check if terminating decimal by stripping factors of 2 and 5 from denominator
        var d = r.den
        while (d.mod(BigInteger.TWO) == BigInteger.ZERO) d = d.divide(BigInteger.TWO)
        while (d.mod(BigInteger.valueOf(5)) == BigInteger.ZERO) d = d.divide(BigInteger.valueOf(5))
        return if (d == BigInteger.ONE) {
            bdNum.divide(bdDen).stripTrailingZeros().toPlainString()
        } else {
            bdNum.divide(bdDen, MC_40).stripTrailingZeros().toPlainString()
        }
    }

    fun formatRoundedOneDecimal(r: Rational): String {
        val bdNum = BigDecimal(r.num)
        val bdDen = BigDecimal(r.den)
        return bdNum.divide(bdDen, 16, RoundingMode.HALF_UP)
            .setScale(1, RoundingMode.HALF_UP)
            .toPlainString()
    }

    private fun parsePositiveDecimal(raw: String): BigDecimal? {
        val cleaned = raw.trim()
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        return if (bd > BigDecimal.ZERO) bd else null
    }

    private fun parseNonNegativeDecimal(raw: String): BigDecimal? {
        val cleaned = raw.trim()
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        return if (bd >= BigDecimal.ZERO) bd else null
    }

    private fun decimalToRational(bd: BigDecimal): Rational {
        val scale = bd.scale()
        return if (scale >= 0) {
            Rational.reduce(bd.unscaledValue(), BigInteger.TEN.pow(scale))
        } else {
            Rational.reduce(bd.unscaledValue() * BigInteger.TEN.pow(-scale), BigInteger.ONE)
        }
    }

    fun evaluate(input: CoherenceCalculatorInput = CoherenceCalculatorInput()): CoherenceAuditSnapshot {
        val cBefore = parsePositiveDecimal(input.complexityBefore)
        val cAfter = parseNonNegativeDecimal(input.complexityAfter)
        val dBefore = parsePositiveDecimal(input.debtDaysBefore)
        val dAfter = parseNonNegativeDecimal(input.debtDaysAfter)
        val hPerDay = parsePositiveDecimal(input.hoursPerDay)
        val pBefore = parsePositiveDecimal(input.ppuBeforeMs)
        val pAfter = parseNonNegativeDecimal(input.ppuAfterMs)
        val slaTarget = parsePositiveDecimal(input.slaTargetMs)
        val tBefore = parsePositiveDecimal(input.ttftBeforeMs)
        val tAfter = parseNonNegativeDecimal(input.ttftAfterMs)
        val eBefore = parsePositiveDecimal(input.errorBeforePct)
        val eAfter = parseNonNegativeDecimal(input.errorAfterUpperPct)

        if (cBefore == null || cAfter == null || dBefore == null || dAfter == null ||
            hPerDay == null || pBefore == null || pAfter == null || slaTarget == null ||
            tBefore == null || tAfter == null || eBefore == null || eAfter == null
        ) {
            return CoherenceAuditSnapshot(
                input = input,
                metrics = emptyList(),
                parseError = "Todas las cifras base deben ser positivas (> 0) y los valores posteriores no negativos (≥ 0)."
            )
        }

        val isDefault = input == CoherenceCalculatorInput()

        val cFrac = exactReductionPercent(decimalToRational(cBefore), decimalToRational(cAfter))
        val dFrac = exactReductionPercent(decimalToRational(dBefore), decimalToRational(dAfter))
        val pFrac = exactReductionPercent(decimalToRational(pBefore), decimalToRational(pAfter))
        val tFrac = exactReductionPercent(decimalToRational(tBefore), decimalToRational(tAfter))
        val eFrac = exactReductionPercent(decimalToRational(eBefore), decimalToRational(eAfter))

        val hoursBefore = dBefore.multiply(hPerDay).stripTrailingZeros().toPlainString()
        val hoursAfter = dAfter.multiply(hPerDay).stripTrailingZeros().toPlainString()
        val hoursDiff = dBefore.subtract(dAfter).multiply(hPerDay).stripTrailingZeros().toPlainString()

        val ppuDiff = pBefore.subtract(pAfter).stripTrailingZeros().toPlainString()
        val slaMargin = slaTarget.subtract(pAfter).stripTrailingZeros().toPlainString()
        val errorDropPp = eBefore.subtract(eAfter).stripTrailingZeros().toPlainString()

        val metrics = listOf(
            ExactReductionResult(
                id = "cyclomatic_complexity",
                title = "Complejidad ciclomática",
                unit = "",
                beforeText = cBefore.stripTrailingZeros().toPlainString(),
                afterText = cAfter.stripTrailingZeros().toPlainString(),
                isStrictUpperBoundAfter = false,
                exactFraction = cFrac,
                approx40SigFigs = formatApprox40SigFigs(cFrac),
                roundedOneDecimal = formatRoundedOneDecimal(cFrac),
                authorStatedPercent = if (isDefault) "42.5" else null,
                absoluteDiffText = cBefore.subtract(cAfter).stripTrailingZeros().toPlainString(),
                extraMetrics = emptyList(),
                note = if (isDefault) "Redondeo ROUND_HALF_UP da 42.6% frente a 42.5% en la descripción del autor." else null,
                verifiedFlagLabel = "Medición empírica verificada: NO"
            ),
            ExactReductionResult(
                id = "technical_debt",
                title = "Deuda técnica estimada",
                unit = "días",
                beforeText = dBefore.stripTrailingZeros().toPlainString(),
                afterText = dAfter.stripTrailingZeros().toPlainString(),
                isStrictUpperBoundAfter = false,
                exactFraction = dFrac,
                approx40SigFigs = formatApprox40SigFigs(dFrac),
                roundedOneDecimal = formatRoundedOneDecimal(dFrac),
                authorStatedPercent = null,
                absoluteDiffText = "${dBefore.subtract(dAfter).stripTrailingZeros().toPlainString()} días",
                extraMetrics = listOf(
                    "Jornada asumida" to "${hPerDay.stripTrailingZeros().toPlainString()} h/día",
                    "Horas estimadas" to "$hoursBefore h → $hoursAfter h (Δ $hoursDiff h)"
                ),
                note = "Ahorro real de esfuerzo no verificado empíricamente.",
                verifiedFlagLabel = "Esfuerzo ahorrado verificado: NO"
            ),
            ExactReductionResult(
                id = "ppu_p95_ms",
                title = "Latencia PPU p95",
                unit = "ms",
                beforeText = pBefore.stripTrailingZeros().toPlainString(),
                afterText = pAfter.stripTrailingZeros().toPlainString(),
                isStrictUpperBoundAfter = false,
                exactFraction = pFrac,
                approx40SigFigs = formatApprox40SigFigs(pFrac),
                roundedOneDecimal = formatRoundedOneDecimal(pFrac),
                authorStatedPercent = if (isDefault) "71.8" else null,
                absoluteDiffText = "$ppuDiff ms",
                extraMetrics = listOf(
                    "Objetivo SLA declarado" to "< ${slaTarget.stripTrailingZeros().toPlainString()} ms",
                    "Margen numérico" to "$slaMargin ms"
                ),
                note = if (isDefault) "Redondeo ROUND_HALF_UP da 71.9% frente a 71.8% en la descripción del autor." else null,
                verifiedFlagLabel = "Cumplimiento SLA verificado: NO"
            ),
            ExactReductionResult(
                id = "ttft_mean_ms",
                title = "TTFT medio",
                unit = "ms",
                beforeText = tBefore.stripTrailingZeros().toPlainString(),
                afterText = tAfter.stripTrailingZeros().toPlainString(),
                isStrictUpperBoundAfter = false,
                exactFraction = tFrac,
                approx40SigFigs = formatApprox40SigFigs(tFrac),
                roundedOneDecimal = formatRoundedOneDecimal(tFrac),
                authorStatedPercent = null,
                absoluteDiffText = "${tBefore.subtract(tAfter).stripTrailingZeros().toPlainString()} ms",
                extraMetrics = emptyList(),
                note = "20% menos tiempo hasta el primer token en las cifras declaradas; no se deduce mejora de throughput ni tiempo total de generación.",
                verifiedFlagLabel = "Carga de rendimiento ejecutada: NO"
            ),
            ExactReductionResult(
                id = "error_rate_percent",
                title = "Tasa de error (%)",
                unit = "%",
                beforeText = "${eBefore.stripTrailingZeros().toPlainString()}%",
                afterText = "< ${eAfter.stripTrailingZeros().toPlainString()}%",
                isStrictUpperBoundAfter = true,
                exactFraction = eFrac,
                approx40SigFigs = formatApprox40SigFigs(eFrac),
                roundedOneDecimal = formatRoundedOneDecimal(eFrac),
                authorStatedPercent = null,
                absoluteDiffText = "> $errorDropPp pp",
                extraMetrics = listOf(
                    "Caída en puntos porcentuales" to "> $errorDropPp pp (estricta)",
                    "Reducción relativa (cota inf.)" to "> ${eFrac.toExactFractionText()}%"
                ),
                note = "Cálculo condicional: conserva desigualdad estricta y exige medidas comparables; falta tamaño muestral y definición de error.",
                verifiedFlagLabel = "Tasa empírica verificada: NO"
            )
        )

        return CoherenceAuditSnapshot(input = input, metrics = metrics)
    }

    /**
     * Runs 6 deterministic checks confirming exact rational agreement with
     * kumi-ciclo-cognitivo-coherencia-aritmetica.json v2.6.
     */
    fun runVerificationSuite(): SuiteExecutionSummary {
        val t0 = System.nanoTime()
        val checks = mutableListOf<VerificationCheckResult>()
        val snap = evaluate(CoherenceCalculatorInput())

        fun check(id: String, title: String, ok: Boolean, detail: String) {
            checks.add(VerificationCheckResult(id, title, ok, detail))
        }

        val cc = snap.metrics.first { it.id == "cyclomatic_complexity" }
        check(
            "CA-01",
            "Complejidad ciclomática: 1575/37 y ROUND_HALF_UP 42.6%",
            cc.exactFraction.toExactFractionText() == "1575/37" &&
                cc.approx40SigFigs == "42.56756756756756756756756756756756756757" &&
                cc.roundedOneDecimal == "42.6" &&
                cc.hasRoundingDiscrepancy,
            "exacta=${cc.exactFraction.toExactFractionText()}, 1dec=${cc.roundedOneDecimal}% (autor: 42.5%)"
        )

        val td = snap.metrics.first { it.id == "technical_debt" }
        check(
            "CA-02",
            "Deuda técnica: 68% exacto y 40→12.8 h (Δ 27.2 h)",
            td.exactFraction.toExactFractionText() == "68" &&
                td.roundedOneDecimal == "68.0" &&
                td.extraMetrics.any { it.second.contains("40 h → 12.8 h (Δ 27.2 h)") },
            "exacta=${td.exactFraction.toExactFractionText()}%, horas=40→12.8 (Δ 27.2 h)"
        )

        val ppu = snap.metrics.first { it.id == "ppu_p95_ms" }
        check(
            "CA-03",
            "PPU p95: 575/8 = 71.875%, 71.9% y margen SLA 85 ms",
            ppu.exactFraction.toExactFractionText() == "575/8" &&
                ppu.approx40SigFigs == "71.875" &&
                ppu.roundedOneDecimal == "71.9" &&
                ppu.absoluteDiffText == "805 ms" &&
                ppu.extraMetrics.any { it.second == "85 ms" },
            "exacta=${ppu.exactFraction.toExactFractionText()} (${ppu.approx40SigFigs}%), Δ=805 ms, margen=85 ms"
        )

        val ttft = snap.metrics.first { it.id == "ttft_mean_ms" }
        check(
            "CA-04",
            "TTFT medio: 450→360 ms = 20% exacto",
            ttft.exactFraction.toExactFractionText() == "20" &&
                ttft.roundedOneDecimal == "20.0",
            "exacta=${ttft.exactFraction.toExactFractionText()}%, 1dec=${ttft.roundedOneDecimal}%"
        )

        val err = snap.metrics.first { it.id == "error_rate_percent" }
        check(
            "CA-05",
            "Tasa de error: cota estricta > 1.39 pp y > 695/7%",
            err.isStrictUpperBoundAfter &&
                err.exactFraction.toExactFractionText() == "695/7" &&
                err.absoluteDiffText == "> 1.39 pp",
            "cota inf. exclusiva > ${err.exactFraction.toExactFractionText()}%, Δ > 1.39 pp"
        )

        check(
            "CA-06",
            "Integridad de inventario: 7 afirmaciones no verificadas y 7 evidencias",
            unverifiedClaims.size == 7 && requiredEvidence.size == 7,
            "7 claims not_provided + 7 evidencias requeridas documentadas"
        )

        val elapsed = (System.nanoTime() - t0) / 1_000_000L
        return SuiteExecutionSummary(
            suiteName = "Coherencia Aritmética v2.6",
            passedCount = checks.count { it.passed },
            totalCount = checks.size,
            durationMs = elapsed.coerceAtLeast(1L),
            note = "Verificación racional exacta y redondeo ROUND_HALF_UP de cifras declaradas (sin medición empírica).",
            checks = checks
        )
    }

    fun buildJsonExport(snapshot: CoherenceAuditSnapshot): String {
        val m = snapshot.metrics.associateBy { it.id }
        val cc = m["cyclomatic_complexity"]
        val td = m["technical_debt"]
        val ppu = m["ppu_p95_ms"]
        val ttft = m["ttft_mean_ms"]
        val err = m["error_rate_percent"]
        return buildString {
            appendLine("{")
            appendLine("  \"document_version\": \"$DOCUMENT_VERSION\",")
            appendLine("  \"cutoff_date\": \"$CUTOFF_DATE\",")
            appendLine("  \"provenance\": \"$PROVENANCE\",")
            appendLine("  \"scope\": \"$SCOPE\",")
            appendLine("  \"arithmetic\": \"$ARITHMETIC_SPEC\",")
            appendLine("  \"empirical_measurements_verified\": false,")
            appendLine("  \"performance_workload_executed\": false,")
            appendLine("  \"cryptographic_key_operations_performed\": false,")
            appendLine("  \"external_tools_executed\": [],")
            if (cc != null) {
                appendLine("  \"cyclomatic_complexity\": {")
                appendLine("    \"before\": \"${cc.beforeText}\",")
                appendLine("    \"after\": \"${cc.afterText}\",")
                appendLine("    \"reduction_percent_exact_fraction\": \"${cc.exactFraction.toExactFractionText()}\",")
                appendLine("    \"reduction_percent_decimal_approx\": \"${cc.approx40SigFigs}\",")
                appendLine("    \"rounded_one_decimal_percent\": \"${cc.roundedOneDecimal}\"")
                appendLine("  },")
            }
            if (td != null) {
                appendLine("  \"estimated_technical_debt_days\": {")
                appendLine("    \"before\": \"${td.beforeText}\",")
                appendLine("    \"after\": \"${td.afterText}\",")
                appendLine("    \"reduction_percent_exact_fraction\": \"${td.exactFraction.toExactFractionText()}\",")
                appendLine("    \"rounded_one_decimal_percent\": \"${td.roundedOneDecimal}\"")
                appendLine("  },")
            }
            if (ppu != null) {
                appendLine("  \"ppu_p95_ms\": {")
                appendLine("    \"before\": \"${ppu.beforeText}\",")
                appendLine("    \"after\": \"${ppu.afterText}\",")
                appendLine("    \"reduction_percent_exact_fraction\": \"${ppu.exactFraction.toExactFractionText()}\",")
                appendLine("    \"reduction_percent_decimal_approx\": \"${ppu.approx40SigFigs}\",")
                appendLine("    \"rounded_one_decimal_percent\": \"${ppu.roundedOneDecimal}\",")
                appendLine("    \"sla_compliance_verified\": false")
                appendLine("  },")
            }
            if (ttft != null) {
                appendLine("  \"ttft_mean_ms\": {")
                appendLine("    \"before\": \"${ttft.beforeText}\",")
                appendLine("    \"after\": \"${ttft.afterText}\",")
                appendLine("    \"reduction_percent_exact_fraction\": \"${ttft.exactFraction.toExactFractionText()}\",")
                appendLine("    \"rounded_one_decimal_percent\": \"${ttft.roundedOneDecimal}\"")
                appendLine("  },")
            }
            if (err != null) {
                appendLine("  \"error_rate_percent\": {")
                appendLine("    \"before\": \"${snapshot.input.errorBeforePct}\",")
                appendLine("    \"after_upper_bound_exclusive\": \"${snapshot.input.errorAfterUpperPct}\",")
                appendLine("    \"relative_reduction_percent_lower_bound_exclusive_exact_fraction\": \"${err.exactFraction.toExactFractionText()}\",")
                appendLine("    \"empirical_rate_verified\": false")
                appendLine("  },")
            }
            appendLine("  \"learning_status\": \"$LEARNING_STATUS\"")
            append("}")
        }
    }
}
