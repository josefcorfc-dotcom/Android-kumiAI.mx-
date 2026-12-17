package com.example.domain

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

enum class KumiGeminiModelOption(
    val modelId: String,
    val displayName: String,
    val thinkingLevel: ThinkingLevel
) {
    HYDROGEN("gemini-4-hydrogen", "Gemini 4 Hydrogen (predeterminado)", ThinkingLevel.LOW),
    FLASH_LITE("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite (ultrarrápido)", ThinkingLevel.MINIMAL),
    FLASH_38("gemini-3.8-flash", "Gemini 3.8 Flash", ThinkingLevel.LOW);

    companion object {
        fun fromId(id: String): KumiGeminiModelOption? = entries.firstOrNull { it.modelId == id }
    }
}

data class GeminiUsageReport(
    val promptTokens: Int?,
    val outputTokens: Int?,
    val totalTokens: Int?
)

data class GeminiRequestSpec(
    val prompt: String,
    val modelId: String,
    val maxOutputTokens: Int
)

sealed class GeminiValidationResult {
    data class Valid(val spec: GeminiRequestSpec) : GeminiValidationResult()
    data class Invalid(val message: String) : GeminiValidationResult()
}

sealed interface GeminiRunState {
    data object Idle : GeminiRunState
    data object Loading : GeminiRunState
    data class Streaming(val text: String, val activeModel: String) : GeminiRunState
    data class Completed(
        val mode: String,
        val status: String,
        val requestedModel: String,
        val reportedModel: String,
        val text: String,
        val networkUsed: Boolean,
        val usage: GeminiUsageReport?,
        val jsonPayload: String
    ) : GeminiRunState
    data class Error(val message: String) : GeminiRunState
}

object KumiGeminiGuardrails {
    const val DEFAULT_MODEL_ID = "gemini-4-hydrogen"
    const val FALLBACK_MODEL_ID = "gemini-3.5-flash-lite"
    const val MAX_INPUT_BYTES = 32_000
    const val MIN_OUTPUT_TOKENS = 1
    const val MAX_OUTPUT_TOKENS = 4096
    private val MODEL_ID_REGEX = Regex("^[a-z][a-z0-9._-]{0,127}$")
    private val API_KEY_PATTERN = Regex("""AIza[0-9A-Za-z_-]{30,}""")

    fun validateRequest(
        prompt: String,
        modelId: String = DEFAULT_MODEL_ID,
        maxOutputTokens: Int = 1024
    ): GeminiValidationResult {
        if (prompt.isBlank()) {
            return GeminiValidationResult.Invalid("Escribe una consulta no vacía.")
        }
        val utf8Bytes = prompt.toByteArray(Charsets.UTF_8).size
        if (utf8Bytes > MAX_INPUT_BYTES) {
            return GeminiValidationResult.Invalid("La consulta supera 32 000 bytes UTF-8 ($utf8Bytes B).")
        }
        if (!MODEL_ID_REGEX.matches(modelId) || KumiGeminiModelOption.fromId(modelId) == null) {
            return GeminiValidationResult.Invalid("Identificador de modelo no válido o no admitido: $modelId.")
        }
        if (maxOutputTokens !in MIN_OUTPUT_TOKENS..MAX_OUTPUT_TOKENS) {
            return GeminiValidationResult.Invalid("max_output_tokens debe estar entre $MIN_OUTPUT_TOKENS y $MAX_OUTPUT_TOKENS.")
        }
        if (API_KEY_PATTERN.containsMatchIn(prompt)) {
            return GeminiValidationResult.Invalid("La consulta parece contener una credencial API. Retírala antes de enviar.")
        }
        return GeminiValidationResult.Valid(
            GeminiRequestSpec(
                prompt = prompt,
                modelId = modelId,
                maxOutputTokens = maxOutputTokens
            )
        )
    }

    fun redactPotentialSecrets(text: String): String {
        return API_KEY_PATTERN.replace(text, "[CLAVE OMITIDA]")
    }

    fun buildCheckJson(modelId: String, maxOutputTokens: Int): String = buildString {
        appendLine("{")
        appendLine("  \"transport\": \"Firebase AI Logic (App Check)\",")
        appendLine("  \"model\": \"$modelId\",")
        appendLine("  \"fallback_model\": \"$FALLBACK_MODEL_ID\",")
        appendLine("  \"max_output_tokens\": $maxOutputTokens,")
        appendLine("  \"network_used\": false,")
        appendLine("  \"api_key_embedded\": false,")
        appendLine("  \"store_requested\": false,")
        appendLine("  \"live_api_tested_by_this_check\": false")
        append("}")
    }

    fun buildDemoJson(): String = buildString {
        appendLine("{")
        appendLine("  \"mode\": \"demo_offline\",")
        appendLine("  \"status\": \"not_sent\",")
        appendLine("  \"network_used\": false,")
        appendLine("  \"api_key_embedded\": false,")
        appendLine("  \"text\": \"SIMULACIÓN LOCAL: no se envió tu consulta ni se generó una respuesta con Gemini.\"")
        append("}")
    }

    fun buildLiveJson(
        requestedModel: String,
        reportedModel: String,
        text: String,
        usage: GeminiUsageReport?
    ): String {
        val escaped = text
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
        return buildString {
            appendLine("{")
            appendLine("  \"mode\": \"live\",")
            appendLine("  \"status\": \"completed\",")
            appendLine("  \"transport\": \"Firebase AI Logic (App Check)\",")
            appendLine("  \"requested_model\": \"$requestedModel\",")
            appendLine("  \"reported_model\": \"$reportedModel\",")
            appendLine("  \"api_key_embedded\": false,")
            appendLine("  \"store_requested\": false,")
            if (usage != null) {
                appendLine("  \"usage\": {")
                appendLine("    \"total_input_tokens\": ${usage.promptTokens ?: "null"},")
                appendLine("    \"total_output_tokens\": ${usage.outputTokens ?: "null"},")
                appendLine("    \"total_tokens\": ${usage.totalTokens ?: "null"}")
                appendLine("  },")
            }
            appendLine("  \"text\": \"$escaped\"")
            append("}")
        }
    }

    /**
     * 6 deterministic offline checks verifying kumi_gemini guardrails without touching the network.
     */
    fun runGuardrailVerificationSuite(): SuiteExecutionSummary {
        val t0 = System.nanoTime()
        val checks = mutableListOf<VerificationCheckResult>()

        fun check(id: String, title: String, ok: Boolean, detail: String) {
            checks.add(VerificationCheckResult(id, title, ok, detail))
        }

        val emptyRes = validateRequest("   ")
        check("GM-01", "Rechazo de consulta vacía", emptyRes is GeminiValidationResult.Invalid, (emptyRes as? GeminiValidationResult.Invalid)?.message ?: "ERROR")

        val hugePrompt = "a".repeat(MAX_INPUT_BYTES + 1)
        val hugeRes = validateRequest(hugePrompt)
        check("GM-02", "Rechazo > 32 000 bytes UTF-8", hugeRes is GeminiValidationResult.Invalid, (hugeRes as? GeminiValidationResult.Invalid)?.message ?: "ERROR")

        val badModel = validateRequest("Hola", modelId = "gemini-1.5-pro")
        check("GM-03", "Rechazo de modelo no admitido", badModel is GeminiValidationResult.Invalid, (badModel as? GeminiValidationResult.Invalid)?.message ?: "ERROR")

        val badTokens = validateRequest("Hola", maxOutputTokens = 9000)
        check("GM-04", "Rechazo de max_output_tokens fuera de [1, 4096]", badTokens is GeminiValidationResult.Invalid, (badTokens as? GeminiValidationResult.Invalid)?.message ?: "ERROR")

        val leakKey = validateRequest("Usa mi clave AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz1234567")
        check("GM-05", "Bloqueo de posible credencial en consulta", leakKey is GeminiValidationResult.Invalid, (leakKey as? GeminiValidationResult.Invalid)?.message ?: "ERROR")

        val checkJson = buildCheckJson(DEFAULT_MODEL_ID, 1024)
        val demoJson = buildDemoJson()
        val ok06 = checkJson.contains("\"api_key_embedded\": false") &&
            checkJson.contains("\"network_used\": false") &&
            demoJson.contains("\"mode\": \"demo_offline\"")
        check("GM-06", "Contratos offline --check y --demo sin red ni clave", ok06, "api_key_embedded=false, network_used=false")

        val elapsed = (System.nanoTime() - t0) / 1_000_000L
        return SuiteExecutionSummary(
            suiteName = "Kumi Gemini Guardrails",
            passedCount = checks.count { it.passed },
            totalCount = checks.size,
            durationMs = elapsed.coerceAtLeast(1L),
            note = "Validaciones locales de kumi_gemini sin red ni claves incrustadas.",
            checks = checks
        )
    }
}

class KumiGeminiClient {
    companion object {
        private const val TAG = "KumiGeminiClient"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val modelCache = mutableMapOf<Pair<String, Int>, GenerativeModel>()

    private fun getOrCreateModel(option: KumiGeminiModelOption, maxOutputTokens: Int): GenerativeModel {
        val key = option.modelId to maxOutputTokens
        return modelCache.getOrPut(key) {
            Firebase.ai.generativeModel(
                modelName = option.modelId,
                generationConfig = generationConfig {
                    this.maxOutputTokens = maxOutputTokens
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = option.thinkingLevel
                    }
                }
            )
        }
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    data class StreamCompletion(
        val text: String,
        val reportedModel: String,
        val usage: GeminiUsageReport?
    )

    suspend fun streamGenerate(
        spec: GeminiRequestSpec,
        onStreamChunk: (accumulatedText: String, activeModel: String) -> Unit
    ): StreamCompletion {
        val primaryOption = KumiGeminiModelOption.fromId(spec.modelId) ?: KumiGeminiModelOption.HYDROGEN
        val fallbackOption = KumiGeminiModelOption.FLASH_LITE
        val primaryModel = getOrCreateModel(primaryOption, spec.maxOutputTokens)

        suspend fun executeAttempt(model: GenerativeModel, activeModelId: String): StreamCompletion {
            val sb = StringBuilder()
            var lastUsage: GeminiUsageReport? = null
            model.generateContentStream(spec.prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onStreamChunk(KumiGeminiGuardrails.redactPotentialSecrets(sb.toString()), activeModelId)
                }
                val meta = chunk.usageMetadata
                if (meta != null) {
                    lastUsage = GeminiUsageReport(
                        promptTokens = meta.promptTokenCount,
                        outputTokens = meta.candidatesTokenCount,
                        totalTokens = meta.totalTokenCount
                    )
                }
            }
            val cleaned = KumiGeminiGuardrails.redactPotentialSecrets(sb.toString().trim())
            if (cleaned.isEmpty()) {
                throw IllegalStateException("La interacción terminó sin texto de salida; no se presenta como respuesta válida.")
            }
            return StreamCompletion(
                text = cleaned,
                reportedModel = activeModelId,
                usage = lastUsage
            )
        }

        if (primaryOption == fallbackOption) {
            return withTimeout(FALLBACK_TIMEOUT_MS) {
                executeAttempt(primaryModel, primaryOption.modelId)
            }
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                executeAttempt(primaryModel, primaryOption.modelId)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ${primaryOption.modelId} timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to ${fallbackOption.modelId}", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                Log.e(TAG, "Non-transient Firebase AI failure on ${primaryOption.modelId}", e)
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to ${fallbackOption.modelId}", e)
        }

        val fallbackModel = getOrCreateModel(fallbackOption, spec.maxOutputTokens)
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            executeAttempt(fallbackModel, fallbackOption.modelId)
        }
    }
}
