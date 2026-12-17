package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.PhaseEngine
import com.example.domain.PhaseOutcome
import com.example.domain.PhasePreset
import com.example.domain.SuiteExecutionSummary
import com.example.ui.PhaseLabState
import com.example.ui.components.PhaseWaveformCanvas
import com.example.ui.components.SuiteCheckListCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhaseScreen(
    state: PhaseLabState,
    suiteSummary: SuiteExecutionSummary?,
    onSelectPreset: (PhasePreset) -> Unit,
    onUpdateFields: (
        trainA: String,
        trainB: String,
        windowT: String,
        tau: String,
        phaseShift: String,
        binsM: String,
        capacityL: String
    ) -> Unit,
    onRerunSuite: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("phase_screen_list"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ShowChart,
                            contentDescription = "Laboratorio de Fase",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Laboratorio de Fase",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Métrica exponencial en [0, T), envoltura de fase y ocupación",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PhaseEngine.presets.forEach { preset ->
                            FilterChip(
                                selected = state.selectedPresetId == preset.id,
                                onClick = { onSelectPreset(preset) },
                                label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("phase_preset_${preset.id}")
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.trainA,
                        onValueChange = {
                            onUpdateFields(it, state.trainB, state.windowT, state.tau, state.phaseShift, state.binsM, state.capacityL)
                        },
                        label = { Text("Tren A (tiempos en [0, T))") },
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phase_train_a_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.trainB,
                        onValueChange = {
                            onUpdateFields(state.trainA, it, state.windowT, state.tau, state.phaseShift, state.binsM, state.capacityL)
                        },
                        label = { Text("Tren B (tiempos en [0, T))") },
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phase_train_b_input")
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = state.windowT,
                            onValueChange = {
                                onUpdateFields(state.trainA, state.trainB, it, state.tau, state.phaseShift, state.binsM, state.capacityL)
                            },
                            label = { Text("T") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("phase_t_input")
                        )
                        OutlinedTextField(
                            value = state.tau,
                            onValueChange = {
                                onUpdateFields(state.trainA, state.trainB, state.windowT, it, state.phaseShift, state.binsM, state.capacityL)
                            },
                            label = { Text("τ") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("phase_tau_input")
                        )
                        OutlinedTextField(
                            value = state.phaseShift,
                            onValueChange = {
                                onUpdateFields(state.trainA, state.trainB, state.windowT, state.tau, it, state.binsM, state.capacityL)
                            },
                            label = { Text("Δφ ciclos") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("phase_shift_input")
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = state.binsM,
                            onValueChange = {
                                onUpdateFields(state.trainA, state.trainB, state.windowT, state.tau, state.phaseShift, it, state.capacityL)
                            },
                            label = { Text("Bins m (entero)") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("phase_m_input")
                        )
                        OutlinedTextField(
                            value = state.capacityL,
                            onValueChange = {
                                onUpdateFields(state.trainA, state.trainB, state.windowT, state.tau, state.phaseShift, state.binsM, it)
                            },
                            label = { Text("Capacidad L") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("phase_l_input")
                        )
                    }
                }
            }
        }

        when (val outcome = state.outcome) {
            is PhaseOutcome.Error -> {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = "Error de parámetros de fase",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = outcome.code,
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = outcome.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            is PhaseOutcome.Success -> {
                val analysis = outcome.analysis

                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Trazas exponenciales y ocupación",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Cian: Tren A · Oro: Tren B · Línea roja: límite L=${analysis.binCapacityL}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = if (analysis.saturated) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    },
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = if (analysis.saturated) "SATURADO" else "NOMINAL",
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (analysis.saturated) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            PhaseWaveformCanvas(analysis = analysis)
                        }
                    }
                }

                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Métricas analíticas verificadas",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            MetricLine("Distancia van Rossum D(A,B)", String.format(Locale.US, "%.8f", analysis.analyticDistance))
                            MetricLine("Simetría |D(A,B) − D(B,A)|", String.format(Locale.US, "%.2e", analysis.symmetricCheckDiff))
                            MetricLine("Conteo preservado tras envoltura", "${analysis.trainA.size} → ${analysis.wrappedTrainA.size} eventos")
                            MetricLine("Colapso de conteo C", String.format(Locale.US, "%.4f (%s)", analysis.collapseMetricC, if (analysis.boundsPassed) "dentro de cota" else "supera cota"))
                            MetricLine("Ocupación por bins", analysis.occupancyBinsWrappedA.joinToString(", ", "[", "]"))
                        }
                    }
                }
            }
        }

        item {
            SuiteCheckListCard(
                summary = suiteSummary,
                onRerun = onRerunSuite,
                testTagPrefix = "phase_suite"
            )
        }
    }
}

@Composable
private fun MetricLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
