package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.FirestoreKumiCloudRepository
import com.example.domain.CognitiveCoherenceEngine
import com.example.domain.EvidenceCatalog
import com.example.domain.MultiVectorEngine
import com.example.ui.KumiTab
import com.example.ui.KumiViewModel
import com.example.ui.auth.signOutGoogle
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CoherenceScreen
import com.example.ui.screens.ContractScreen
import com.example.ui.screens.EvidenceScreen
import com.example.ui.screens.GeminiConsoleScreen
import com.example.ui.screens.MultiVectorScreen
import com.example.ui.screens.PhaseScreen
import com.example.ui.theme.KumiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // STEP 1: Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            var isDarkTheme by rememberSaveable { mutableStateOf(true) }
            var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose {
                    Firebase.auth.removeAuthStateListener(listener)
                }
            }

            DisposableEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(Color.Transparent.toArgb())
                    } else {
                        SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(Color.Transparent.toArgb())
                    } else {
                        SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
                    }
                )
                onDispose {}
            }

            KumiTheme(darkTheme = isDarkTheme) {
                val signedInUser = currentUser
                if (signedInUser == null) {
                    AuthScreen()
                } else {
                    key(signedInUser.uid) {
                        val appContext = applicationContext
                        val factory = remember(signedInUser.uid) {
                            viewModelFactory {
                                initializer {
                                    KumiViewModel(
                                        cloudRepository = FirestoreKumiCloudRepository(appContext),
                                        userDisplayName = signedInUser.displayName.orEmpty(),
                                        userEmail = signedInUser.email.orEmpty()
                                    )
                                }
                            }
                        }
                        val viewModel: KumiViewModel = viewModel(
                            key = signedInUser.uid,
                            factory = factory
                        )
                        KumiAppShell(
                            viewModel = viewModel,
                            isDarkTheme = isDarkTheme,
                            onToggleTheme = { isDarkTheme = !isDarkTheme }
                        )
                    }
                }
            }
        }
    }
}

private data class NavDestination(
    val tab: KumiTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KumiAppShell(
    viewModel: KumiViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(uiState.cloudFeedbackMessage) {
        val message = uiState.cloudFeedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearCloudFeedback()
    }

    val bottomDestinations = remember {
        listOf(
            NavDestination(KumiTab.EVIDENCE, R.string.nav_evidence, Icons.Filled.Verified, Icons.Outlined.Verified),
            NavDestination(KumiTab.MULTI_VECTOR, R.string.nav_multivector, Icons.Filled.Hub, Icons.Outlined.Hub),
            NavDestination(KumiTab.PHASE, R.string.nav_phase, Icons.AutoMirrored.Filled.ShowChart, Icons.AutoMirrored.Filled.ShowChart),
            NavDestination(KumiTab.CONTRACT, R.string.nav_contract, Icons.Filled.VerifiedUser, Icons.Outlined.VerifiedUser),
            NavDestination(KumiTab.COHERENCE, R.string.nav_coherence, Icons.Filled.Calculate, Icons.Outlined.Calculate)
        )
    }

    val railDestinations = remember(bottomDestinations) {
        bottomDestinations + NavDestination(
            KumiTab.GEMINI,
            R.string.nav_gemini,
            Icons.Filled.AutoAwesome,
            Icons.Outlined.AutoAwesome
        )
    }

    // Back press on secondary tabs returns smoothly to Evidence home screen
    BackHandler(enabled = uiState.activeTab != KumiTab.EVIDENCE) {
        viewModel.selectTab(KumiTab.EVIDENCE)
    }

    fun copyToClipboard(label: String, text: String, toastMsg: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        scope.launch { snackbarHostState.showSnackbar(toastMsg) }
    }

    fun sharePlainText(subject: String, body: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, subject))
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("No se encontró aplicación para compartir.") }
        }
    }

    fun openOrcid() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(EvidenceCatalog.ORCID_URL))
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            copyToClipboard("ORCID", EvidenceCatalog.ORCID_URL, "Enlace ORCID copiado al portapapeles.")
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    actions = {
                        IconButton(
                            onClick = { viewModel.selectTab(KumiTab.GEMINI) },
                            modifier = Modifier.testTag("topbar_gemini_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.activeTab == KumiTab.GEMINI) {
                                    Icons.Filled.AutoAwesome
                                } else {
                                    Icons.Outlined.AutoAwesome
                                },
                                contentDescription = stringResource(R.string.cd_open_gemini),
                                tint = if (uiState.activeTab == KumiTab.GEMINI) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                        IconButton(
                            onClick = {
                                val digest = EvidenceCatalog.buildShareableEvidenceDigest(
                                    uiState.multiVectorSuite,
                                    uiState.phaseSuite,
                                    uiState.contractSuite,
                                    uiState.corpusSuite,
                                    uiState.coherenceSuite,
                                    uiState.geminiSuite
                                )
                                sharePlainText(EvidenceCatalog.TITLE, digest)
                            },
                            modifier = Modifier.testTag("topbar_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.cd_share_dossier),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onToggleTheme,
                            modifier = Modifier.testTag("topbar_theme_toggle")
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = stringResource(R.string.cd_toggle_theme),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch { signOutGoogle(context) }
                            },
                            modifier = Modifier.testTag("topbar_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = stringResource(R.string.cd_sign_out),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        bottomDestinations.forEach { dest ->
                            val selected = uiState.activeTab == dest.tab
                            val label = stringResource(dest.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_item_${dest.tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        railDestinations.forEach { dest ->
                            val selected = uiState.activeTab == dest.tab
                            val label = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("rail_item_${dest.tab.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp)

                    when (uiState.activeTab) {
                        KumiTab.EVIDENCE -> EvidenceScreen(
                            uiState = uiState,
                            onRunFullAudit = {
                                viewModel.runAllVerificationSuites()
                                scope.launch {
                                    snackbarHostState.showSnackbar("Auditoría de 86 comprobaciones actualizada.")
                                }
                            },
                            onSelectSeed = viewModel::setCollatzSeed,
                            onNavigateTab = viewModel::selectTab,
                            onOpenOrcid = ::openOrcid,
                            onCopyHash = { path, sha ->
                                copyToClipboard(path, sha, "SHA-256 de $path copiado.")
                            },
                            onShareDossier = {
                                val digest = EvidenceCatalog.buildShareableEvidenceDigest(
                                    uiState.multiVectorSuite,
                                    uiState.phaseSuite,
                                    uiState.contractSuite,
                                    uiState.corpusSuite,
                                    uiState.coherenceSuite,
                                    uiState.geminiSuite
                                )
                                sharePlainText(EvidenceCatalog.TITLE, digest)
                            },
                            onSaveCloudSnapshot = viewModel::saveAuditSnapshotToCloud,
                            onDeleteCloudRecord = viewModel::deleteCloudRecord,
                            onRetryCloudSync = viewModel::startCloudObservers,
                            modifier = contentModifier
                        )

                        KumiTab.MULTI_VECTOR -> MultiVectorScreen(
                            state = uiState.multiVector,
                            suiteSummary = uiState.multiVectorSuite,
                            onSelectPreset = viewModel::applyMultiVectorPreset,
                            onInputChange = viewModel::updateMultiVectorInput,
                            onThresholdChange = viewModel::updateMultiVectorThreshold,
                            onTiePolicyChange = viewModel::updateMultiVectorTiePolicy,
                            onCopySnapshot = { analysis ->
                                val snap = MultiVectorEngine.buildSafeSnapshot(analysis)
                                copyToClipboard(
                                    "Kumi Multi-Vector Snapshot",
                                    snap,
                                    "Snapshot seguro (sin vectores ni prefijos) copiado."
                                )
                            },
                            onExportWorkbook = { analysis ->
                                val report = MultiVectorEngine.formatWorkbookAsText(analysis)
                                sharePlainText("Kumi AI.mx — Libro Multi-Vector (6 hojas)", report)
                            },
                            onRerunSuite = {
                                viewModel.runMultiVectorSuiteOnly()
                                scope.launch { snackbarHostState.showSnackbar("Suite Multi-Vector (29 pruebas) re-ejecutada.") }
                            },
                            modifier = contentModifier
                        )

                        KumiTab.PHASE -> PhaseScreen(
                            state = uiState.phase,
                            suiteSummary = uiState.phaseSuite,
                            onSelectPreset = viewModel::applyPhasePreset,
                            onUpdateFields = { a, b, t, tau, shift, m, l ->
                                viewModel.updatePhaseFields(a, b, t, tau, shift, m, l)
                            },
                            onRerunSuite = {
                                viewModel.runPhaseSuiteOnly()
                                scope.launch { snackbarHostState.showSnackbar("Suite de Fase (24 pruebas) re-ejecutada.") }
                            },
                            modifier = contentModifier
                        )

                        KumiTab.CONTRACT -> ContractScreen(
                            state = uiState.contract,
                            contractSuite = uiState.contractSuite,
                            corpusSuite = uiState.corpusSuite,
                            onSelectPreset = viewModel::applyContractPreset,
                            onUpdateFields = { m, n, vec, pref, ts ->
                                viewModel.updateContractFields(m, n, vec, pref, ts)
                            },
                            onAutoExtractPrefix = viewModel::autoExtractContractPrefix,
                            onRerunSuites = {
                                viewModel.runContractSuitesOnly()
                                scope.launch { snackbarHostState.showSnackbar("Suites de contrato (9+12 pruebas) re-ejecutadas.") }
                            },
                            modifier = contentModifier
                        )

                        KumiTab.COHERENCE -> CoherenceScreen(
                            snapshot = uiState.coherenceSnapshot,
                            checkedEvidenceIndices = uiState.checkedEvidenceIndices,
                            suiteSummary = uiState.coherenceSuite,
                            onUpdateInput = viewModel::updateCoherenceInput,
                            onResetDefaults = {
                                viewModel.resetCoherenceDefaults()
                                scope.launch { snackbarHostState.showSnackbar("Cifras restauradas al documento v2.6.") }
                            },
                            onToggleEvidenceItem = viewModel::toggleRequiredEvidenceItem,
                            onCopyJson = { snap ->
                                val json = CognitiveCoherenceEngine.buildJsonExport(snap)
                                copyToClipboard(
                                    "kumi-ciclo-cognitivo-coherencia-aritmetica.json",
                                    json,
                                    "JSON v2.6 copiado al portapapeles."
                                )
                            },
                            onShareJson = { snap ->
                                val json = CognitiveCoherenceEngine.buildJsonExport(snap)
                                sharePlainText("kumi-ciclo-cognitivo-coherencia-aritmetica.json (v2.6)", json)
                            },
                            onRerunSuite = {
                                viewModel.runCoherenceSuiteOnly()
                                scope.launch { snackbarHostState.showSnackbar("Suite de coherencia aritmética (6 pruebas) re-ejecutada.") }
                            },
                            modifier = contentModifier
                        )

                        KumiTab.GEMINI -> GeminiConsoleScreen(
                            state = uiState.gemini,
                            suiteSummary = uiState.geminiSuite,
                            onPromptChange = viewModel::updateGeminiPrompt,
                            onSelectModel = viewModel::selectGeminiModel,
                            onMaxTokensChange = viewModel::updateGeminiMaxTokens,
                            onAllowSendChange = viewModel::setGeminiAllowSend,
                            onRunCheck = viewModel::runGeminiCheck,
                            onRunDemo = viewModel::runGeminiDemo,
                            onSendLive = viewModel::sendGeminiLive,
                            onCopyJson = { json ->
                                copyToClipboard("kumi_gemini.json", json, "Respuesta JSON copiada al portapapeles.")
                            },
                            onShareJson = { json ->
                                sharePlainText("Kumi AI.mx — Respuesta Gemini", json)
                            },
                            onRerunSuite = {
                                viewModel.runGeminiSuiteOnly()
                                scope.launch { snackbarHostState.showSnackbar("Suite de guardrails Gemini (6 pruebas) re-ejecutada.") }
                            },
                            modifier = contentModifier
                        )
                    }
                }
            }
        }
    }
}
