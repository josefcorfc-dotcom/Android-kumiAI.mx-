package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CantorIntervalInfo
import com.example.domain.CollatzMetrics
import com.example.domain.MultiVectorAnalysis
import com.example.domain.PhaseAnalysis
import com.example.domain.SuiteExecutionSummary
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun AnalogEntropyGauge(
    metrics: CollatzMetrics,
    modifier: Modifier = Modifier
) {
    val animatedEntropy by animateFloatAsState(
        targetValue = metrics.entropyIndex,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "entropy_needle"
    )
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val pivotColor = MaterialTheme.colorScheme.onSurface
    val gaugeCd = stringResource(R.string.cd_analog_gauge)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(176.dp)
            .semantics { contentDescription = gaugeCd },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val diameter = min(size.width * 0.72f, size.height * 1.45f)
            val radius = diameter / 2f
            val center = Offset(size.width / 2f, size.height * 0.78f)
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(diameter, diameter)

            // Outer metallic track arc (180 degrees from left to right)
            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
            )

            // Active gradient arc proportional to deterministic Collatz parity entropy
            drawArc(
                brush = Brush.horizontalGradient(listOf(secondaryColor, primaryColor, tertiaryColor)),
                startAngle = 180f,
                sweepAngle = 180f * animatedEntropy.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
            )

            // Precision dial tick marks
            val tickCount = 20
            for (i in 0..tickCount) {
                val frac = i.toFloat() / tickCount
                val angleRad = (PI + frac * PI)
                val isMajor = i % 5 == 0
                val innerR = radius - if (isMajor) 22.dp.toPx() else 16.dp.toPx()
                val outerR = radius - 8.dp.toPx()
                drawLine(
                    color = if (isMajor) primaryColor.copy(alpha = 0.85f) else trackColor,
                    start = Offset(
                        center.x + (cos(angleRad) * innerR).toFloat(),
                        center.y + (sin(angleRad) * innerR).toFloat()
                    ),
                    end = Offset(
                        center.x + (cos(angleRad) * outerR).toFloat(),
                        center.y + (sin(angleRad) * outerR).toFloat()
                    ),
                    strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Needle
            val needleAngle = PI + animatedEntropy.coerceIn(0f, 1f) * PI
            val needleLen = radius - 26.dp.toPx()
            val tip = Offset(
                center.x + (cos(needleAngle) * needleLen).toFloat(),
                center.y + (sin(needleAngle) * needleLen).toFloat()
            )
            drawLine(
                color = secondaryColor,
                start = center,
                end = tip,
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = primaryColor,
                radius = 7.dp.toPx(),
                center = center
            )
            drawCircle(
                color = pivotColor,
                radius = 3.dp.toPx(),
                center = center
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = String.format(Locale.US, "H(3x+1) = %.4f bits", metrics.entropyIndex),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Semilla ${metrics.seed} · ${metrics.steps} pasos · Pico ${metrics.peakValue}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun MultiVectorGraphCanvas(
    analysis: MultiVectorAnalysis,
    modifier: Modifier = Modifier
) {
    val gold = MaterialTheme.colorScheme.primary
    val cyan = MaterialTheme.colorScheme.secondary
    val emerald = MaterialTheme.colorScheme.tertiary
    val crimson = MaterialTheme.colorScheme.error
    val outline = MaterialTheme.colorScheme.outline
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val graphCd = stringResource(R.string.cd_graph_canvas)

    val clusterPalette = remember(gold, cyan, emerald, crimson) {
        listOf(
            cyan,
            gold,
            emerald,
            Color(0xFFA78BFA),
            Color(0xFFFB923C),
            crimson
        )
    }

    val nodeToCc = remember(analysis) {
        val map = IntArray(analysis.observations.size)
        analysis.connectedComponents.forEachIndexed { ccIdx, members ->
            members.forEach { m -> map[m] = ccIdx }
        }
        map
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .semantics { contentDescription = graphCd }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val n = analysis.observations.size
            if (n == 0) return@Canvas
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = min(size.width, size.height) * 0.37f

            val positions = Array(n) { idx ->
                val angle = -PI / 2.0 + (2.0 * PI * idx / n)
                Offset(
                    cx + (cos(angle) * radius).toFloat(),
                    cy + (sin(angle) * radius).toFloat()
                )
            }

            // Subtle orbital reference ring
            drawCircle(
                color = outline.copy(alpha = 0.2f),
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                )
            )

            // Undirected threshold edges (CC)
            for (edge in analysis.edges) {
                drawLine(
                    color = cyan.copy(alpha = 0.38f),
                    start = positions[edge.i],
                    end = positions[edge.j],
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Directed greedy choices (VM) highlighted in champagne gold
            for (choice in analysis.directedChoices) {
                val start = positions[choice.sourceIndex]
                for (targetIdx in choice.targetIndices) {
                    val end = positions[targetIdx]
                    val dx = end.x - start.x
                    val dy = end.y - start.y
                    val len = max(1f, kotlin.math.sqrt(dx * dx + dy * dy))
                    val ux = dx / len
                    val uy = dy / len
                    val trim = 14.dp.toPx()
                    val pStart = Offset(start.x + ux * trim, start.y + uy * trim)
                    val pEnd = Offset(end.x - ux * trim, end.y - uy * trim)
                    drawLine(
                        color = gold,
                        start = pStart,
                        end = pEnd,
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    // Arrowhead
                    val arrowLen = 7.dp.toPx()
                    val perpX = -uy
                    val perpY = ux
                    val a1 = Offset(pEnd.x - ux * arrowLen + perpX * arrowLen * 0.55f, pEnd.y - uy * arrowLen + perpY * arrowLen * 0.55f)
                    val a2 = Offset(pEnd.x - ux * arrowLen - perpX * arrowLen * 0.55f, pEnd.y - uy * arrowLen - perpY * arrowLen * 0.55f)
                    drawLine(gold, pEnd, a1, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(gold, pEnd, a2, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
            }

            // Draw nodes colored by CC cluster (isolated nodes ringed in crimson)
            val nodeR = if (n > 20) 6.dp.toPx() else 11.dp.toPx()
            for (i in 0 until n) {
                val pos = positions[i]
                val isIso = analysis.directedChoices[i].isIsolated
                val ringColor = if (isIso) crimson else clusterPalette[nodeToCc[i] % clusterPalette.size]
                drawCircle(color = surfaceHigh, radius = nodeR, center = pos)
                drawCircle(
                    color = ringColor,
                    radius = nodeR,
                    center = pos,
                    style = Stroke(width = 2.5.dp.toPx())
                )
                drawCircle(
                    color = ringColor.copy(alpha = 0.85f),
                    radius = nodeR * 0.35f,
                    center = pos
                )
            }
        }
    }
}

@Composable
fun PhaseWaveformCanvas(
    analysis: PhaseAnalysis,
    modifier: Modifier = Modifier
) {
    val gold = MaterialTheme.colorScheme.primary
    val cyan = MaterialTheme.colorScheme.secondary
    val crimson = MaterialTheme.colorScheme.error
    val outline = MaterialTheme.colorScheme.outline
    val phaseCd = stringResource(R.string.cd_phase_canvas)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .semantics { contentDescription = phaseCd }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val padH = 12.dp.toPx()
            val topSectionH = size.height * 0.56f
            val bottomTop = size.height * 0.64f
            val bottomH = size.height - bottomTop - 8.dp.toPx()
            val plotW = size.width - padH * 2

            // Baseline for exponential kernels
            drawLine(
                color = outline.copy(alpha = 0.45f),
                start = Offset(padH, topSectionH),
                end = Offset(size.width - padH, topSectionH),
                strokeWidth = 1.dp.toPx()
            )

            val samples = 96
            val valsA = FloatArray(samples + 1)
            val valsB = FloatArray(samples + 1)
            var peak = 1.0f
            for (s in 0..samples) {
                val t = (s.toDouble() / samples) * analysis.windowT
                var sumA = 0.0
                for (ev in analysis.trainA) {
                    if (t >= ev) sumA += exp(-(t - ev) / analysis.tau)
                }
                var sumB = 0.0
                for (ev in analysis.trainB) {
                    if (t >= ev) sumB += exp(-(t - ev) / analysis.tau)
                }
                valsA[s] = sumA.toFloat()
                valsB[s] = sumB.toFloat()
                peak = max(peak, max(valsA[s], valsB[s]))
            }

            fun buildCurvePath(values: FloatArray): Path {
                val p = Path()
                for (s in 0..samples) {
                    val x = padH + (s.toFloat() / samples) * plotW
                    val y = topSectionH - (values[s] / peak) * (topSectionH - 14.dp.toPx())
                    if (s == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                return p
            }

            drawPath(
                path = buildCurvePath(valsA),
                color = cyan,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = buildCurvePath(valsB),
                color = gold,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Wrapped A event ticks along top baseline
            for (w in analysis.wrappedTrainA) {
                val x = padH + ((w / analysis.windowT).toFloat().coerceIn(0f, 1f)) * plotW
                drawCircle(
                    color = cyan,
                    radius = 3.2.dp.toPx(),
                    center = Offset(x, topSectionH)
                )
            }

            // Occupancy histogram bars in lower section
            val bins = analysis.occupancyBinsWrappedA
            val m = bins.size
            if (m > 0) {
                val maxBarVal = max(analysis.binCapacityL + 1, bins.maxOrNull() ?: 1).toFloat()
                val slotW = plotW / m
                val gap = min(4.dp.toPx(), slotW * 0.2f)
                for (i in 0 until m) {
                    val count = bins[i]
                    val barH = (count / maxBarVal) * bottomH
                    val isOver = count > analysis.binCapacityL
                    drawRoundRect(
                        color = if (isOver) crimson else gold.copy(alpha = 0.8f),
                        topLeft = Offset(padH + i * slotW + gap / 2f, bottomTop + bottomH - barH),
                        size = Size(max(2f, slotW - gap), barH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }

                // Capacity threshold line L
                val capY = bottomTop + bottomH - (analysis.binCapacityL / maxBarVal) * bottomH
                drawLine(
                    color = crimson.copy(alpha = 0.85f),
                    start = Offset(padH, capY),
                    end = Offset(size.width - padH, capY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
                )
            }
        }
    }
}

@Composable
fun CantorConstructionCanvas(
    cantorInfo: CantorIntervalInfo,
    modifier: Modifier = Modifier
) {
    val gold = MaterialTheme.colorScheme.primary
    val cyan = MaterialTheme.colorScheme.secondary
    val muted = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val cantorCd = stringResource(R.string.cd_cantor_canvas)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(156.dp)
            .semantics { contentDescription = cantorCd }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val levelsToDraw = min(cantorInfo.depthN, 5)
            val padX = 8.dp.toPx()
            val usableW = size.width - padX * 2
            val rowCount = levelsToDraw + 1
            val rowH = size.height / rowCount
            val barH = min(14.dp.toPx(), rowH * 0.52f)

            var activeIntervals = listOf(0.0 to 1.0)
            var highlightLeft = 0.0
            var highlightWidth = 1.0

            for (lvl in 0..levelsToDraw) {
                val y = lvl * rowH + (rowH - barH) / 2f
                for ((l, r) in activeIntervals) {
                    val isSelected = l >= highlightLeft - 1e-9 && r <= highlightLeft + highlightWidth + 1e-9
                    drawRoundRect(
                        color = if (isSelected) gold else muted,
                        topLeft = Offset(padX + (l * usableW).toFloat(), y),
                        size = Size(max(2.5f, ((r - l) * usableW).toFloat()), barH),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }

                // Draw selected path indicator dot at right-aligned bit step
                if (lvl < levelsToDraw) {
                    val nextIntervals = ArrayList<Pair<Double, Double>>(activeIntervals.size * 2)
                    for ((l, r) in activeIntervals) {
                        val third = (r - l) / 3.0
                        nextIntervals.add(l to (l + third))
                        nextIntervals.add((r - third) to r)
                    }
                    activeIntervals = nextIntervals
                    highlightWidth /= 3.0
                    val bitChar = cantorInfo.selectedPathBits.getOrNull(lvl)
                    if (bitChar == '1') {
                        highlightLeft += 2.0 * highlightWidth
                    }
                }
            }

            // Highlight final projected coordinate marker in cyan
            val markerX = padX + (((cantorInfo.normalizedLeft + cantorInfo.normalizedRight) / 2.0) * usableW).toFloat()
            drawLine(
                color = cyan.copy(alpha = 0.7f),
                start = Offset(markerX, 0f),
                end = Offset(markerX, size.height),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
        }
    }
}

@Composable
fun SuiteCheckListCard(
    summary: SuiteExecutionSummary?,
    onRerun: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary?.suiteName ?: "Verificación determinista",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = summary?.note ?: "Ejecutando pruebas en dispositivo…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (summary != null) {
                    Surface(
                        color = if (summary.allPassed) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "${summary.passedCount}/${summary.totalCount}",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (summary.allPassed) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = summary?.let { "Ejecutado localmente en ${it.durationMs} ms" } ?: "En espera…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRerun,
                        modifier = Modifier.testTag("${testTagPrefix}_rerun_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.action_run_suite),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.testTag("${testTagPrefix}_expand_button")
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (expanded) "Ocultar detalle de pruebas" else "Ver detalle de pruebas",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded && summary != null) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))
                    summary?.checks?.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = if (item.passed) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                                contentDescription = if (item.passed) "Aprobada" else "Fallida",
                                tint = if (item.passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.id} · ${item.title}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = item.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (idx < summary.checks.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                        }
                    }
                }
            }
        }
    }
}
