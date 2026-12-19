package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AuditRecordCategory
import com.example.data.CloudRecordsUiState
import com.example.data.KumiCloudSyncRepository
import com.example.domain.CognitiveCoherenceEngine
import com.example.domain.CoherenceAuditSnapshot
import com.example.domain.CoherenceCalculatorInput
import com.example.domain.CollatzMetrics
import com.example.domain.ContractPreset
import com.example.domain.ContractValidationResult
import com.example.domain.EvidenceCatalog
import com.example.domain.GeminiRunState
import com.example.domain.GeminiValidationResult
import com.example.domain.KumiGeminiClient
import com.example.domain.KumiGeminiGuardrails
import com.example.domain.KumiGeminiModelOption
import com.example.domain.MultiVectorEngine
import com.example.domain.MultiVectorOutcome
import com.example.domain.MultiVectorPreset
import com.example.domain.NeuroBinContractEngine
import com.example.domain.PhaseEngine
import com.example.domain.PhaseOutcome
import com.example.domain.PhasePreset
import com.example.domain.SuiteExecutionSummary
import com.example.domain.TiePolicy
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class KumiTab(val route: String) {
    EVIDENCE("evidence"),
    MULTI_VECTOR("multivector"),
    PHASE("phase"),
    CONTRACT("contract"),
    COHERENCE("coherence"),
    GEMINI("gemini")
}

data class GeminiConsoleState(
    val prompt: String = "",
    val selectedModel: KumiGeminiModelOption = KumiGeminiModelOption.HYDROGEN,
    val maxTokensText: String = "1024",
    val allowSend: Boolean = false,
    val runState: GeminiRunState = GeminiRunState.Idle
)

data class MultiVectorLabState(
    val selectedPresetId: String = MultiVectorEngine.presets.first().id,
    val rawInput: String = MultiVectorEngine.presets.first().rawInput,
    val thresholdText: String = MultiVectorEngine.presets.first().thresholdText,
    val tiePolicy: TiePolicy = MultiVectorEngine.presets.first().tiePolicy,
    val outcome: MultiVectorOutcome = MultiVectorEngine.analyze(
        MultiVectorEngine.presets.first().rawInput,
        MultiVectorEngine.presets.first().thresholdText,
        MultiVectorEngine.presets.first().tiePolicy.code
    )
)

data class PhaseLabState(
    val selectedPresetId: String = PhaseEngine.presets.first().id,
    val trainA: String = PhaseEngine.presets.first().trainA,
    val trainB: String = PhaseEngine.presets.first().trainB,
    val windowT: String = PhaseEngine.presets.first().windowT,
    val tau: String = PhaseEngine.presets.first().tau,
    val phaseShift: String = PhaseEngine.presets.first().phaseShift,
    val binsM: String = PhaseEngine.presets.first().binsM,
    val capacityL: String = PhaseEngine.presets.first().capacityL,
    val outcome: PhaseOutcome = PhaseEngine.analyze(
        PhaseEngine.presets.first().trainA,
        PhaseEngine.presets.first().trainB,
        PhaseEngine.presets.first().windowT,
        PhaseEngine.presets.first().tau,
        PhaseEngine.presets.first().phaseShift,
        PhaseEngine.presets.first().binsM,
        PhaseEngine.presets.first().capacityL
    )
)

data class ContractLabState(
    val selectedPresetId: String = NeuroBinContractEngine.presets.first().id,
    val mText: String = NeuroBinContractEngine.presets.first().m.toString(),
    val nText: String = NeuroBinContractEngine.presets.first().n.toString(),
    val vectorHex: String = NeuroBinContractEngine.presets.first().vectorHex,
    val prefixHex: String = NeuroBinContractEngine.presets.first().prefixHex,
    val timestampHex: String = NeuroBinContractEngine.presets.first().timestampHex,
    val result: ContractValidationResult = evaluateContractInput(
        NeuroBinContractEngine.presets.first().m.toString(),
        NeuroBinContractEngine.presets.first().n.toString(),
        NeuroBinContractEngine.presets.first().vectorHex,
        NeuroBinContractEngine.presets.first().prefixHex,
        NeuroBinContractEngine.presets.first().timestampHex
    )
)

data class KumiUiState(
    val activeTab: KumiTab = KumiTab.EVIDENCE,
    val isDarkTheme: Boolean = true,
    val collatzSeed: Long = 3000L,
    val collatzMetrics: CollatzMetrics = EvidenceCatalog.computeCollatzMetrics(3000L),
    val multiVector: MultiVectorLabState = MultiVectorLabState(),
    val phase: PhaseLabState = PhaseLabState(),
    val contract: ContractLabState = ContractLabState(),
    val coherenceSnapshot: CoherenceAuditSnapshot = CognitiveCoherenceEngine.evaluate(),
    val checkedEvidenceIndices: Set<Int> = emptySet(),
    val gemini: GeminiConsoleState = GeminiConsoleState(),
    val isRunningAudit: Boolean = false,
    val multiVectorSuite: SuiteExecutionSummary? = null,
    val phaseSuite: SuiteExecutionSummary? = null,
    val contractSuite: SuiteExecutionSummary? = null,
    val corpusSuite: SuiteExecutionSummary? = null,
    val coherenceSuite: SuiteExecutionSummary? = null,
    val geminiSuite: SuiteExecutionSummary? = null,
    val userDisplayName: String = "",
    val userEmail: String = "",
    val cloudRecordsState: CloudRecordsUiState = CloudRecordsUiState.Loading,
    val isSavingCloudRecord: Boolean = false,
    val cloudFeedbackMessage: String? = null
) {
    val totalPassed: Int
        get() = (multiVectorSuite?.passedCount ?: 0) +
            (phaseSuite?.passedCount ?: 0) +
            (contractSuite?.passedCount ?: 0) +
            (corpusSuite?.passedCount ?: 0) +
            (coherenceSuite?.passedCount ?: 0) +
            (geminiSuite?.passedCount ?: 0)

    val totalChecks: Int
        get() = (multiVectorSuite?.totalCount ?: 0) +
            (phaseSuite?.totalCount ?: 0) +
            (contractSuite?.totalCount ?: 0) +
            (corpusSuite?.totalCount ?: 0) +
            (coherenceSuite?.totalCount ?: 0) +
            (geminiSuite?.totalCount ?: 0)
}

private fun evaluateContractInput(
    mText: String,
    nText: String,
    vectorHex: String,
    prefixHex: String,
    timestampHex: String
): ContractValidationResult {
    val m = mText.trim().toIntOrNull()
        ?: return ContractValidationResult.Rejected(
            NeuroBinContractEngine.ERR_BIT_LENGTH_RANGE,
            "m debe ser un entero en [1, 65535]."
        )
    val n = nText.trim().toIntOrNull()
        ?: return ContractValidationResult.Rejected(
            NeuroBinContractEngine.ERR_SEMANTIC_DEPTH,
            "n debe ser un entero en [0, min(64, m)]."
        )
    val payload = NeuroBinContractEngine.parseHexBytes(vectorHex)
        ?: return ContractValidationResult.Rejected(
            NeuroBinContractEngine.ERR_BIT_LENGTH_RANGE,
            "Vector hexadecimal inválido (use longitud par de caracteres 0-9, A-F)."
        )
    val prefix = NeuroBinContractEngine.parseHexULong(prefixHex)
        ?: return ContractValidationResult.Rejected(
            NeuroBinContractEngine.ERR_SEMANTIC_PREFIX_MISMATCH,
            "Prefijo uint64 hexadecimal inválido (1 a 16 dígitos hex)."
        )
    val ts = NeuroBinContractEngine.parseHexULong(timestampHex)
        ?: return ContractValidationResult.Rejected(
            "ERR_TIMESTAMP_HEX",
            "Marca temporal timestamp_us uint64 hexadecimal inválida."
        )
    return NeuroBinContractEngine.validateAndEncode(m, n, payload, prefix, ts)
}

class KumiViewModel(
    private val cloudRepository: KumiCloudSyncRepository? = null,
    userDisplayName: String = "",
    userEmail: String = ""
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        KumiUiState(
            userDisplayName = userDisplayName,
            userEmail = userEmail,
            cloudRecordsState = if (cloudRepository != null) {
                CloudRecordsUiState.Loading
            } else {
                CloudRecordsUiState.Success(emptyList())
            }
        )
    )
    val uiState: StateFlow<KumiUiState> = _uiState.asStateFlow()

    private var auditRecordsJob: Job? = null
    private var checklistJob: Job? = null

    init {
        runAllVerificationSuites()
        startCloudObservers()
    }

    fun startCloudObservers() {
        val repo = cloudRepository ?: return
        auditRecordsJob?.cancel()
        checklistJob?.cancel()

        _uiState.update { it.copy(cloudRecordsState = CloudRecordsUiState.Loading) }

        auditRecordsJob = viewModelScope.launch {
            try {
                repo.observeAuditRecords()
                    .catch { e ->
                        val fsEx = e as? FirebaseFirestoreException ?: e.cause as? FirebaseFirestoreException
                        if (fsEx != null) {
                            _uiState.update {
                                it.copy(
                                    cloudRecordsState = CloudRecordsUiState.Error(
                                        fsEx.localizedMessage ?: "No se pudieron cargar los registros de Firestore."
                                    )
                                )
                            }
                        } else if (e is CancellationException) {
                            throw e
                        } else {
                            _uiState.update {
                                it.copy(
                                    cloudRecordsState = CloudRecordsUiState.Error(
                                        e.localizedMessage ?: "Error al sincronizar con Firestore."
                                    )
                                )
                            }
                        }
                    }
                    .collect { records ->
                        _uiState.update {
                            it.copy(cloudRecordsState = CloudRecordsUiState.Success(records))
                        }
                    }
            } catch (e: CancellationException) {
                val fsEx = e.cause as? FirebaseFirestoreException
                if (fsEx != null) {
                    _uiState.update {
                        it.copy(
                            cloudRecordsState = CloudRecordsUiState.Error(
                                fsEx.localizedMessage ?: "Permisos o conexión de Firestore interrumpidos."
                            )
                        )
                    }
                } else {
                    throw e
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        cloudRecordsState = CloudRecordsUiState.Error(
                            e.localizedMessage ?: "Error inesperado al observar Firestore."
                        )
                    )
                }
            }
        }

        checklistJob = viewModelScope.launch {
            try {
                repo.observeCoherenceChecklist()
                    .catch { e ->
                        if (e is CancellationException && e.cause !is FirebaseFirestoreException) {
                            throw e
                        }
                        Log.w("KumiViewModel", "Error observando lista v2.6 en Firestore", e)
                    }
                    .collect { syncedIndices ->
                        _uiState.update { it.copy(checkedEvidenceIndices = syncedIndices) }
                    }
            } catch (e: CancellationException) {
                if (e.cause !is FirebaseFirestoreException) throw e
            } catch (e: Exception) {
                Log.w("KumiViewModel", "Error inesperado observando lista v2.6", e)
            }
        }
    }

    fun saveAuditSnapshotToCloud() {
        val repo = cloudRepository ?: return
        if (_uiState.value.isSavingCloudRecord) return

        val state = _uiState.value
        val passed = state.totalPassed
        val total = state.totalChecks.coerceAtLeast(1)
        val title = "Auditoría integral ($passed/$total PASS) · n=${state.collatzSeed}"
        val summary = "MV ${state.multiVectorSuite?.passedCount ?: 0}/${state.multiVectorSuite?.totalCount ?: 0} · " +
            "Fase ${state.phaseSuite?.passedCount ?: 0}/${state.phaseSuite?.totalCount ?: 0} · " +
            "TP ${(state.contractSuite?.passedCount ?: 0) + (state.corpusSuite?.passedCount ?: 0)}/" +
            "${(state.contractSuite?.totalCount ?: 0) + (state.corpusSuite?.totalCount ?: 0)} · " +
            "v2.6 ${state.coherenceSuite?.passedCount ?: 0}/${state.coherenceSuite?.totalCount ?: 0} · " +
            "Gemini ${state.geminiSuite?.passedCount ?: 0}/${state.geminiSuite?.totalCount ?: 0} · " +
            "Checklist ${state.checkedEvidenceIndices.size}/7"

        _uiState.update { it.copy(isSavingCloudRecord = true) }
        viewModelScope.launch {
            val result = repo.saveAuditRecord(
                title = title,
                category = AuditRecordCategory.EVIDENCE,
                summary = summary,
                passedCount = passed,
                totalCount = total
            )
            _uiState.update {
                it.copy(
                    isSavingCloudRecord = false,
                    cloudFeedbackMessage = if (result.isSuccess) {
                        "Snapshot guardado en Firestore sin vectores crudos."
                    } else {
                        result.exceptionOrNull()?.localizedMessage
                            ?: "No se pudo guardar el snapshot en Firestore."
                    }
                )
            }
        }
    }

    fun deleteCloudRecord(recordId: String) {
        val repo = cloudRepository ?: return
        viewModelScope.launch {
            val result = repo.deleteAuditRecord(recordId)
            _uiState.update {
                it.copy(
                    cloudFeedbackMessage = if (result.isSuccess) {
                        "Registro eliminado de Firestore."
                    } else {
                        result.exceptionOrNull()?.localizedMessage
                            ?: "No se pudo eliminar el registro."
                    }
                )
            }
        }
    }

    fun clearCloudFeedback() {
        _uiState.update { it.copy(cloudFeedbackMessage = null) }
    }

    fun selectTab(tab: KumiTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleTheme() {
        _uiState.update { it.copy(isDarkTheme = !it.isDarkTheme) }
    }

    fun setCollatzSeed(seed: Long) {
        val clamped = seed.coerceIn(2L, 1_000_000L)
        _uiState.update {
            it.copy(
                collatzSeed = clamped,
                collatzMetrics = EvidenceCatalog.computeCollatzMetrics(clamped)
            )
        }
    }

    private val geminiClient by lazy { KumiGeminiClient() }

    fun runAllVerificationSuites() {
        if (_uiState.value.isRunningAudit) return
        _uiState.update { it.copy(isRunningAudit = true) }
        viewModelScope.launch {
            val results = withContext(Dispatchers.Default) {
                AuditBundle(
                    mv = MultiVectorEngine.runVerificationSuite(),
                    phase = PhaseEngine.runVerificationSuite(),
                    contract = NeuroBinContractEngine.runOriginalContractSuite(),
                    corpus = NeuroBinContractEngine.runAuditCorpusSuite(),
                    coherence = CognitiveCoherenceEngine.runVerificationSuite(),
                    gemini = KumiGeminiGuardrails.runGuardrailVerificationSuite()
                )
            }
            _uiState.update {
                it.copy(
                    isRunningAudit = false,
                    multiVectorSuite = results.mv,
                    phaseSuite = results.phase,
                    contractSuite = results.contract,
                    corpusSuite = results.corpus,
                    coherenceSuite = results.coherence,
                    geminiSuite = results.gemini
                )
            }
        }
    }

    fun runGeminiSuiteOnly() {
        viewModelScope.launch {
            val res = withContext(Dispatchers.Default) { KumiGeminiGuardrails.runGuardrailVerificationSuite() }
            _uiState.update { it.copy(geminiSuite = res) }
        }
    }

    // Kumi Gemini Console actions
    fun updateGeminiPrompt(prompt: String) {
        _uiState.update { it.copy(gemini = it.gemini.copy(prompt = prompt)) }
    }

    fun selectGeminiModel(option: KumiGeminiModelOption) {
        _uiState.update { it.copy(gemini = it.gemini.copy(selectedModel = option)) }
    }

    fun updateGeminiMaxTokens(raw: String) {
        _uiState.update { it.copy(gemini = it.gemini.copy(maxTokensText = raw)) }
    }

    fun setGeminiAllowSend(allow: Boolean) {
        _uiState.update { it.copy(gemini = it.gemini.copy(allowSend = allow)) }
    }

    fun runGeminiCheck() {
        val g = _uiState.value.gemini
        val maxTok = g.maxTokensText.trim().toIntOrNull() ?: 1024
        val json = KumiGeminiGuardrails.buildCheckJson(g.selectedModel.modelId, maxTok)
        _uiState.update {
            it.copy(
                gemini = it.gemini.copy(
                    runState = GeminiRunState.Completed(
                        mode = "check_offline",
                        status = "ok",
                        requestedModel = g.selectedModel.modelId,
                        reportedModel = g.selectedModel.modelId,
                        text = "Inspección pública local completada sin red ni lectura de claves. Autenticación delegada a Firebase AI Logic + App Check.",
                        networkUsed = false,
                        usage = null,
                        jsonPayload = json
                    )
                )
            )
        }
    }

    fun runGeminiDemo() {
        val g = _uiState.value.gemini
        val maxTok = g.maxTokensText.trim().toIntOrNull()
        if (maxTok == null) {
            _uiState.update {
                it.copy(gemini = it.gemini.copy(runState = GeminiRunState.Error("max_output_tokens debe ser un entero entre 1 y 4096.")))
            }
            return
        }
        when (val validation = KumiGeminiGuardrails.validateRequest(g.prompt, g.selectedModel.modelId, maxTok)) {
            is GeminiValidationResult.Invalid -> {
                _uiState.update { it.copy(gemini = it.gemini.copy(runState = GeminiRunState.Error(validation.message))) }
            }
            is GeminiValidationResult.Valid -> {
                val json = KumiGeminiGuardrails.buildDemoJson()
                _uiState.update {
                    it.copy(
                        gemini = it.gemini.copy(
                            runState = GeminiRunState.Completed(
                                mode = "demo_offline",
                                status = "not_sent",
                                requestedModel = validation.spec.modelId,
                                reportedModel = "offline",
                                text = "SIMULACIÓN LOCAL: no se envió tu consulta ni se generó una respuesta con Gemini.",
                                networkUsed = false,
                                usage = null,
                                jsonPayload = json
                            )
                        )
                    )
                }
            }
        }
    }

    fun sendGeminiLive() {
        val g = _uiState.value.gemini
        if (!g.allowSend) {
            _uiState.update {
                it.copy(
                    gemini = it.gemini.copy(
                        runState = GeminiRunState.Error("No se ha enviado nada. Activa 'Autorizar envío (--allow-send)' para consultar a Gemini.")
                    )
                )
            }
            return
        }
        val maxTok = g.maxTokensText.trim().toIntOrNull()
        if (maxTok == null) {
            _uiState.update {
                it.copy(gemini = it.gemini.copy(runState = GeminiRunState.Error("max_output_tokens debe ser un entero entre 1 y 4096.")))
            }
            return
        }
        val spec = when (val validation = KumiGeminiGuardrails.validateRequest(g.prompt, g.selectedModel.modelId, maxTok)) {
            is GeminiValidationResult.Invalid -> {
                _uiState.update { it.copy(gemini = it.gemini.copy(runState = GeminiRunState.Error(validation.message))) }
                return
            }
            is GeminiValidationResult.Valid -> validation.spec
        }

        _uiState.update { it.copy(gemini = it.gemini.copy(runState = GeminiRunState.Loading)) }
        viewModelScope.launch {
            try {
                val completion = geminiClient.streamGenerate(spec) { accumulated, activeModel ->
                    _uiState.update {
                        it.copy(
                            gemini = it.gemini.copy(
                                runState = GeminiRunState.Streaming(accumulated, activeModel)
                            )
                        )
                    }
                }
                val json = KumiGeminiGuardrails.buildLiveJson(
                    requestedModel = spec.modelId,
                    reportedModel = completion.reportedModel,
                    text = completion.text,
                    usage = completion.usage
                )
                _uiState.update {
                    it.copy(
                        gemini = it.gemini.copy(
                            runState = GeminiRunState.Completed(
                                mode = "live",
                                status = "completed",
                                requestedModel = spec.modelId,
                                reportedModel = completion.reportedModel,
                                text = completion.text,
                                networkUsed = true,
                                usage = completion.usage,
                                jsonPayload = json
                            )
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("KumiViewModel", "Gemini request timed out after failover", e)
                _uiState.update {
                    it.copy(
                        gemini = it.gemini.copy(
                            runState = GeminiRunState.Error("Tiempo de espera agotado tras intento de conmutación. Revisa antes de repetir.")
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("KumiViewModel", "Gemini live call failed", e)
                val safeMsg = KumiGeminiGuardrails.redactPotentialSecrets(
                    e.localizedMessage ?: "Error al consultar Gemini vía Firebase AI Logic."
                )
                _uiState.update {
                    it.copy(gemini = it.gemini.copy(runState = GeminiRunState.Error(safeMsg)))
                }
            }
        }
    }

    fun runCoherenceSuiteOnly() {
        viewModelScope.launch {
            val res = withContext(Dispatchers.Default) { CognitiveCoherenceEngine.runVerificationSuite() }
            _uiState.update { it.copy(coherenceSuite = res) }
        }
    }

    fun updateCoherenceInput(input: CoherenceCalculatorInput) {
        val snap = CognitiveCoherenceEngine.evaluate(input)
        _uiState.update { it.copy(coherenceSnapshot = snap) }
    }

    fun resetCoherenceDefaults() {
        val snap = CognitiveCoherenceEngine.evaluate(CoherenceCalculatorInput())
        _uiState.update { it.copy(coherenceSnapshot = snap) }
    }

    fun toggleRequiredEvidenceItem(index: Int) {
        var nextChecked: Set<Int> = emptySet()
        _uiState.update { state ->
            val updated = if (index in state.checkedEvidenceIndices) {
                state.checkedEvidenceIndices - index
            } else {
                state.checkedEvidenceIndices + index
            }
            nextChecked = updated
            state.copy(checkedEvidenceIndices = updated)
        }
        val repo = cloudRepository ?: return
        viewModelScope.launch {
            val result = repo.saveCoherenceChecklist(nextChecked)
            if (result.isFailure) {
                _uiState.update {
                    it.copy(
                        cloudFeedbackMessage = result.exceptionOrNull()?.localizedMessage
                            ?: "No se pudo sincronizar la lista v2.6 en Firestore."
                    )
                }
            }
        }
    }

    fun runMultiVectorSuiteOnly() {
        viewModelScope.launch {
            val res = withContext(Dispatchers.Default) { MultiVectorEngine.runVerificationSuite() }
            _uiState.update { it.copy(multiVectorSuite = res) }
        }
    }

    fun runPhaseSuiteOnly() {
        viewModelScope.launch {
            val res = withContext(Dispatchers.Default) { PhaseEngine.runVerificationSuite() }
            _uiState.update { it.copy(phaseSuite = res) }
        }
    }

    fun runContractSuitesOnly() {
        viewModelScope.launch {
            val (ct, cp) = withContext(Dispatchers.Default) {
                NeuroBinContractEngine.runOriginalContractSuite() to NeuroBinContractEngine.runAuditCorpusSuite()
            }
            _uiState.update { it.copy(contractSuite = ct, corpusSuite = cp) }
        }
    }

    // Multi-Vector Lab actions
    fun applyMultiVectorPreset(preset: MultiVectorPreset) {
        val outcome = MultiVectorEngine.analyze(preset.rawInput, preset.thresholdText, preset.tiePolicy.code)
        _uiState.update {
            it.copy(
                multiVector = MultiVectorLabState(
                    selectedPresetId = preset.id,
                    rawInput = preset.rawInput,
                    thresholdText = preset.thresholdText,
                    tiePolicy = preset.tiePolicy,
                    outcome = outcome
                )
            )
        }
    }

    fun updateMultiVectorInput(rawInput: String) {
        _uiState.update { state ->
            val cur = state.multiVector
            state.copy(
                multiVector = cur.copy(
                    selectedPresetId = "custom",
                    rawInput = rawInput,
                    outcome = MultiVectorEngine.analyze(rawInput, cur.thresholdText, cur.tiePolicy.code)
                )
            )
        }
    }

    fun updateMultiVectorThreshold(thresholdText: String) {
        _uiState.update { state ->
            val cur = state.multiVector
            state.copy(
                multiVector = cur.copy(
                    thresholdText = thresholdText,
                    outcome = MultiVectorEngine.analyze(cur.rawInput, thresholdText, cur.tiePolicy.code)
                )
            )
        }
    }

    fun updateMultiVectorTiePolicy(policy: TiePolicy) {
        _uiState.update { state ->
            val cur = state.multiVector
            state.copy(
                multiVector = cur.copy(
                    tiePolicy = policy,
                    outcome = MultiVectorEngine.analyze(cur.rawInput, cur.thresholdText, policy.code)
                )
            )
        }
    }

    // Phase Lab actions
    fun applyPhasePreset(preset: PhasePreset) {
        val outcome = PhaseEngine.analyze(
            preset.trainA, preset.trainB, preset.windowT, preset.tau,
            preset.phaseShift, preset.binsM, preset.capacityL
        )
        _uiState.update {
            it.copy(
                phase = PhaseLabState(
                    selectedPresetId = preset.id,
                    trainA = preset.trainA,
                    trainB = preset.trainB,
                    windowT = preset.windowT,
                    tau = preset.tau,
                    phaseShift = preset.phaseShift,
                    binsM = preset.binsM,
                    capacityL = preset.capacityL,
                    outcome = outcome
                )
            )
        }
    }

    fun updatePhaseFields(
        trainA: String = _uiState.value.phase.trainA,
        trainB: String = _uiState.value.phase.trainB,
        windowT: String = _uiState.value.phase.windowT,
        tau: String = _uiState.value.phase.tau,
        phaseShift: String = _uiState.value.phase.phaseShift,
        binsM: String = _uiState.value.phase.binsM,
        capacityL: String = _uiState.value.phase.capacityL
    ) {
        val outcome = PhaseEngine.analyze(trainA, trainB, windowT, tau, phaseShift, binsM, capacityL)
        _uiState.update { state ->
            state.copy(
                phase = state.phase.copy(
                    selectedPresetId = "custom",
                    trainA = trainA,
                    trainB = trainB,
                    windowT = windowT,
                    tau = tau,
                    phaseShift = phaseShift,
                    binsM = binsM,
                    capacityL = capacityL,
                    outcome = outcome
                )
            )
        }
    }

    // Contract TP actions
    fun applyContractPreset(preset: ContractPreset) {
        val res = evaluateContractInput(
            preset.m.toString(),
            preset.n.toString(),
            preset.vectorHex,
            preset.prefixHex,
            preset.timestampHex
        )
        _uiState.update {
            it.copy(
                contract = ContractLabState(
                    selectedPresetId = preset.id,
                    mText = preset.m.toString(),
                    nText = preset.n.toString(),
                    vectorHex = preset.vectorHex,
                    prefixHex = preset.prefixHex,
                    timestampHex = preset.timestampHex,
                    result = res
                )
            )
        }
    }

    fun updateContractFields(
        mText: String = _uiState.value.contract.mText,
        nText: String = _uiState.value.contract.nText,
        vectorHex: String = _uiState.value.contract.vectorHex,
        prefixHex: String = _uiState.value.contract.prefixHex,
        timestampHex: String = _uiState.value.contract.timestampHex
    ) {
        val res = evaluateContractInput(mText, nText, vectorHex, prefixHex, timestampHex)
        _uiState.update { state ->
            state.copy(
                contract = state.contract.copy(
                    selectedPresetId = "custom",
                    mText = mText,
                    nText = nText,
                    vectorHex = vectorHex,
                    prefixHex = prefixHex,
                    timestampHex = timestampHex,
                    result = res
                )
            )
        }
    }

    fun autoExtractContractPrefix() {
        val cur = _uiState.value.contract
        val bytes = NeuroBinContractEngine.parseHexBytes(cur.vectorHex) ?: return
        val n = cur.nText.trim().toIntOrNull()?.coerceIn(0, minOf(64, bytes.size * 8)) ?: return
        val extracted = NeuroBinContractEngine.extractRightAlignedPrefix(bytes, n)
        val hex = "%016X".format(extracted.toLong())
        updateContractFields(prefixHex = hex)
    }

    private data class AuditBundle(
        val mv: SuiteExecutionSummary,
        val phase: SuiteExecutionSummary,
        val contract: SuiteExecutionSummary,
        val corpus: SuiteExecutionSummary,
        val coherence: SuiteExecutionSummary,
        val gemini: SuiteExecutionSummary
    )
}
