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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ContractPreset
import com.example.domain.ContractValidationResult
import com.example.domain.NeuroBinContractEngine
import com.example.domain.SuiteExecutionSummary
import com.example.ui.ContractLabState
import com.example.ui.components.CantorConstructionCanvas
import com.example.ui.components.SuiteCheckListCard
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContractScreen(
    state: ContractLabState,
    contractSuite: SuiteExecutionSummary?,
    corpusSuite: SuiteExecutionSummary?,
    onSelectPreset: (ContractPreset) -> Unit,
    onUpdateFields: (
        mText: String,
        nText: String,
        vectorHex: String,
        prefixHex: String,
        timestampHex: String
    ) -> Unit,
    onAutoExtractPrefix: () -> Unit,
    onRerunSuites: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("contract_screen_list"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp)
    ) {
        // Inspector Form Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = "Contrato binario NEUROBIN-TP",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Contrato NEUROBIN-TP (ser01b)",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "m ∈ [1, 65535] · n ∈ [0, min(64, m)] · prefijo alineado a derecha",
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
                        NeuroBinContractEngine.presets.forEach { preset ->
                            FilterChip(
                                selected = state.selectedPresetId == preset.id,
                                onClick = { onSelectPreset(preset) },
                                label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("tp_preset_${preset.id}")
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = state.mText,
                            onValueChange = {
                                onUpdateFields(it, state.nText, state.vectorHex, state.prefixHex, state.timestampHex)
                            },
                            label = { Text("Bits m") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tp_m_input")
                        )
                        OutlinedTextField(
                            value = state.nText,
                            onValueChange = {
                                onUpdateFields(state.mText, it, state.vectorHex, state.prefixHex, state.timestampHex)
                            },
                            label = { Text("Profundidad n") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tp_n_input")
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.vectorHex,
                        onValueChange = {
                            onUpdateFields(state.mText, state.nText, it, state.prefixHex, state.timestampHex)
                        },
                        label = { Text("Vector hex (payload)") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tp_vector_input")
                    )

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.prefixHex,
                        onValueChange = {
                            onUpdateFields(state.mText, state.nText, state.vectorHex, it, state.timestampHex)
                        },
                        label = { Text("Prefijo uint64 hex (alineado a derecha)") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tp_prefix_input")
                    )

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.timestampHex,
                        onValueChange = {
                            onUpdateFields(state.mText, state.nText, state.vectorHex, state.prefixHex, it)
                        },
                        label = { Text("timestamp_us uint64 hex") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tp_timestamp_input")
                    )

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onAutoExtractPrefix,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tp_auto_extract_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Auto-extraer prefijo de n bits alineado a derecha")
                    }
                }
            }
        }

        // Validation Result & Cantor Visualization
        when (val result = state.result) {
            is ContractValidationResult.Rejected -> {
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
                                contentDescription = "Trama rechazada",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "RECHAZADO · ${result.errorCode}",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = result.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            is ContractValidationResult.Valid -> {
                val frame = result.frame
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Trama válida",
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "TRAMA VÁLIDA",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = "${frame.frameBytesCount} B · ${frame.crc32Hex}",
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            FrameKeyValue("Prefijo (uint64)", "0x%016X".format(frame.prefixRightAligned.toLong()))
                            FrameKeyValue("Timestamp (uint64)", "0x%016X".format(frame.timestampUs.toLong()))
                            FrameKeyValue("CRC-32", frame.crc32Hex)
                            Text(
                                text = "SHA-256: ${frame.sha256Hex}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Cantor Finite Construction Visualizer
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Construcción finita de Cantor (n = ${frame.cantorInfo.depthN})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${frame.cantorInfo.totalIntervals} intervalos de longitud 1/${frame.cantorInfo.intervalDenominator}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(10.dp))
                            CantorConstructionCanvas(cantorInfo = frame.cantorInfo)
                            if (frame.cantorInfo.selectedPathBits.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Ruta binaria del prefijo: ${frame.cantorInfo.selectedPathBits}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 9/9 Original Contract Suite + 12/12 Audit Corpus Suite
        item {
            SuiteCheckListCard(
                summary = contractSuite,
                onRerun = onRerunSuites,
                testTagPrefix = "tp_contract_suite"
            )
        }
        item {
            SuiteCheckListCard(
                summary = corpusSuite,
                onRerun = onRerunSuites,
                testTagPrefix = "tp_corpus_suite"
            )
        }
    }
}

@Composable
private fun FrameKeyValue(label: String, value: String) {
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
