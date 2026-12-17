package com.example.domain

import kotlin.math.ln

data class SourceArtifactHash(
    val path: String,
    val sha256: String,
    val layer: String
)

data class VerificationCheckResult(
    val id: String,
    val title: String,
    val passed: Boolean,
    val detail: String
)

data class SuiteExecutionSummary(
    val suiteName: String,
    val passedCount: Int,
    val totalCount: Int,
    val durationMs: Long,
    val note: String,
    val checks: List<VerificationCheckResult>
) {
    val allPassed: Boolean get() = passedCount == totalCount && totalCount > 0
}

data class CollatzMetrics(
    val seed: Long,
    val steps: Int,
    val oddSteps: Int,
    val evenSteps: Int,
    val peakValue: Long,
    val entropyIndex: Float
)

object EvidenceCatalog {
    const val TITLE = "Kumi AI.mx — Evidencia para presentación pública"
    const val PREPARED_UTC = "2026-12-16T06:53:21.473689+00:00"
    const val AUTHOR = "José Francisco Cantoriano Leyva"
    const val ORCID = "0009-0007-6963-1205"
    const val ORCID_URL = "https://orcid.org/0009-0007-6963-1205"
    const val SLOGAN = "Seguridad · Diseño · Elegancia"
    const val NODE_REF = "MX-SQ-3000_G6"
    const val GIT_COMMIT = "fd87cafc8823e45f7a7c41a50e6e46441547f94f"
    const val PUBLICATION_STATUS =
        "Material preparado; no publicado ni enviado desde esta conversación. Sin URL pública de la mini-app verificada."
    const val POSTULATE_EXPRESSION =
        "∞ − n = NeuroBIN { ∞(H = 0.9998) − n(ε = 0.9940) = NeuroBin (∞) }"
    const val SCOPE_DISCLAIMER =
        "La expresión conceptual se distingue explícitamente de las definiciones computables y de las hipótesis pendientes. Los estados operativos no constituyen certificación regulatoria ni respaldo institucional."

    val sourceHashes: List<SourceArtifactHash> = listOf(
        SourceArtifactHash(
            path = "src/App.tsx",
            sha256 = "e9215e6cb80a441c5d50fca5795d84f4e9504a038982a583008b7679701b9bec",
            layer = "Interfaz"
        ),
        SourceArtifactHash(
            path = "src/MultiVectorLab.tsx",
            sha256 = "e29988dcb41f70388f6d561fc009a993723912afe32358661619f59a60dc40c4",
            layer = "Multi-Vector"
        ),
        SourceArtifactHash(
            path = "src/multiVectorMath.ts",
            sha256 = "320ec25532605f4b7c881ee76db493de2974db2bcf53a2215f564eec1aadadc3",
            layer = "Multi-Vector"
        ),
        SourceArtifactHash(
            path = "src/multiVectorWorkbook.ts",
            sha256 = "96102f4ab6512de95623584e9a4c268d662a56d33f019a2d62b7d6f9a9c79463",
            layer = "Multi-Vector"
        ),
        SourceArtifactHash(
            path = "src/PhaseLab.tsx",
            sha256 = "7802c9af6b607a37b9607bf87b03e727cae9cd16a6dfe3774d4d28cea15e9dac",
            layer = "Fase"
        ),
        SourceArtifactHash(
            path = "src/phaseMath.ts",
            sha256 = "a59d707771d660f67eb7ac081cfb59ddd2c55ebfa02ee276f42f742de84a5139",
            layer = "Fase"
        ),
        SourceArtifactHash(
            path = "tests/ser01b_supplied.py",
            sha256 = "9422b498e31d61d890b19ab490ed2523771f0d97e9b1c820183603a9fec1ae20",
            layer = "Contrato TP"
        ),
        SourceArtifactHash(
            path = "tests/audit_ser01b.py",
            sha256 = "ac7ea71bec12f243d895039b607984a7a63ec55c1d955cb0bc5313e0e220f0aa",
            layer = "Contrato TP"
        ),
        SourceArtifactHash(
            path = "tests/multiVector.cjs",
            sha256 = "af55870f8a497f943767a105c88089c4f78dea9a6d7c8e42b7165c801c757b90",
            layer = "Pruebas JS"
        ),
        SourceArtifactHash(
            path = "tests/phase.cjs",
            sha256 = "701ac06e0f7a8ada23278283ff1d24fb09d09521ee989f17025d191ee0de6dd1",
            layer = "Pruebas JS"
        )
    )

    /**
     * Deterministic Collatz (3x+1) stopping-time and Shannon parity entropy calculator
     * for the analog mathematical instrument gauge.
     */
    fun computeCollatzMetrics(rawSeed: Long): CollatzMetrics {
        val seed = rawSeed.coerceIn(2L, 1_000_000L)
        var current = seed
        var steps = 0
        var oddSteps = 0
        var evenSteps = 0
        var peak = seed
        val maxGuard = 1500
        while (current > 1L && steps < maxGuard) {
            if (current % 2L == 0L) {
                current /= 2L
                evenSteps++
            } else {
                current = current * 3L + 1L
                oddSteps++
            }
            if (current > peak) peak = current
            steps++
        }
        val pOdd = if (steps > 0) oddSteps.toDouble() / steps.toDouble() else 0.0
        val pEven = if (steps > 0) evenSteps.toDouble() / steps.toDouble() else 0.0
        val shannonBits = -(
            (if (pOdd > 0.0) pOdd * (ln(pOdd) / ln(2.0)) else 0.0) +
                (if (pEven > 0.0) pEven * (ln(pEven) / ln(2.0)) else 0.0)
            )
        return CollatzMetrics(
            seed = seed,
            steps = steps,
            oddSteps = oddSteps,
            evenSteps = evenSteps,
            peakValue = peak,
            entropyIndex = shannonBits.toFloat().coerceIn(0f, 1f)
        )
    }

    fun buildShareableEvidenceDigest(
        mvSummary: SuiteExecutionSummary?,
        phaseSummary: SuiteExecutionSummary?,
        contractSummary: SuiteExecutionSummary?,
        corpusSummary: SuiteExecutionSummary?,
        coherenceSummary: SuiteExecutionSummary? = null,
        geminiSummary: SuiteExecutionSummary? = null
    ): String = buildString {
        appendLine("Kumi AI.mx — Evidencia para presentación pública")
        appendLine("Autor: $AUTHOR (ORCID: $ORCID)")
        appendLine("Lema: $SLOGAN")
        appendLine("Nodo de referencia: $NODE_REF | Commit: $GIT_COMMIT")
        appendLine("Preparado UTC: $PREPARED_UTC")
        appendLine("Estado: $PUBLICATION_STATUS")
        appendLine()
        appendLine("Expresión conceptual: $POSTULATE_EXPRESSION")
        appendLine("Nota: $SCOPE_DISCLAIMER")
        appendLine()
        appendLine("Verificación determinista local en dispositivo:")
        appendLine("- Multi-Vector: ${mvSummary?.let { "${it.passedCount}/${it.totalCount} (${it.durationMs} ms)" } ?: "Pendiente"}")
        appendLine("- Fase: ${phaseSummary?.let { "${it.passedCount}/${it.totalCount} (${it.durationMs} ms)" } ?: "Pendiente"}")
        appendLine("- Contrato NEUROBIN-TP: ${contractSummary?.let { "${it.passedCount}/${it.totalCount} (${it.durationMs} ms)" } ?: "Pendiente"}")
        appendLine("- Corpus de auditoría: ${corpusSummary?.let { "${it.passedCount}/${it.totalCount} (${it.durationMs} ms)" } ?: "Pendiente"}")
        appendLine("- Coherencia Aritmética v2.6: ${coherenceSummary?.let { "${it.passedCount}/${it.totalCount} (${it.durationMs} ms)" } ?: "Pendiente"}")
        appendLine("- Kumi Gemini Guardrails: ${geminiSummary?.let { "${it.passedCount}/${it.totalCount} (${it.durationMs} ms)" } ?: "Pendiente"}")
        appendLine()
        appendLine("Manifiesto SHA-256 (sin vectores binarios ni prefijos):")
        sourceHashes.forEach { item ->
            appendLine("  ${item.path}: ${item.sha256}")
        }
    }
}
