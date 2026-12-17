package com.example

import com.example.domain.CognitiveCoherenceEngine
import com.example.domain.EvidenceCatalog
import com.example.domain.KumiGeminiGuardrails
import com.example.domain.MultiVectorEngine
import com.example.domain.NeuroBinContractEngine
import com.example.domain.PhaseEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KumiNeuroBinEngineTest {
    @Test
    fun multiVectorSuitePassesAll29Checks() {
        val summary = MultiVectorEngine.runVerificationSuite()
        val failed = summary.checks.filterNot { it.passed }.joinToString("\n") { "${it.id}: ${it.title} -> ${it.detail}" }
        assertEquals("Failed MultiVector checks:\n$failed", 29, summary.passedCount)
        assertEquals(29, summary.totalCount)
    }

    @Test
    fun phaseSuitePassesAll24Checks() {
        val summary = PhaseEngine.runVerificationSuite()
        val failed = summary.checks.filterNot { it.passed }.joinToString("\n") { "${it.id}: ${it.title} -> ${it.detail}" }
        assertEquals("Failed Phase checks:\n$failed", 24, summary.passedCount)
        assertEquals(24, summary.totalCount)
    }

    @Test
    fun neuroBinContractAndCorpusPassAll21Checks() {
        val contract = NeuroBinContractEngine.runOriginalContractSuite()
        val failedContract = contract.checks.filterNot { it.passed }.joinToString("\n") { "${it.id}: ${it.title} -> ${it.detail}" }
        assertEquals("Failed Contract checks:\n$failedContract", 9, contract.passedCount)

        val corpus = NeuroBinContractEngine.runAuditCorpusSuite()
        val failedCorpus = corpus.checks.filterNot { it.passed }.joinToString("\n") { "${it.id}: ${it.title} -> ${it.detail}" }
        assertEquals("Failed Corpus checks:\n$failedCorpus", 12, corpus.passedCount)
    }

    @Test
    fun cognitiveCoherenceSuitePassesAll6Checks() {
        val summary = CognitiveCoherenceEngine.runVerificationSuite()
        val failed = summary.checks.filterNot { it.passed }.joinToString("\n") { "${it.id}: ${it.title} -> ${it.detail}" }
        assertEquals("Failed Coherence checks:\n$failed", 6, summary.passedCount)
        assertEquals(6, summary.totalCount)
    }

    @Test
    fun geminiGuardrailsSuitePassesAll6Checks() {
        val summary = KumiGeminiGuardrails.runGuardrailVerificationSuite()
        val failed = summary.checks.filterNot { it.passed }.joinToString("\n") { "${it.id}: ${it.title} -> ${it.detail}" }
        assertEquals("Failed Gemini Guardrails checks:\n$failed", 6, summary.passedCount)
        assertEquals(6, summary.totalCount)
    }

    @Test
    fun collatzTelemetryIsDeterministicAndBounded() {
        val m1 = EvidenceCatalog.computeCollatzMetrics(3000L)
        val m2 = EvidenceCatalog.computeCollatzMetrics(3000L)
        assertEquals(m1, m2)
        assertTrue(m1.steps > 0)
        assertTrue(m1.entropyIndex in 0f..1f)
    }
}
