package com.example.omniroute.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.omniroute.data.model.CircuitState
import com.example.omniroute.data.model.Provider
import com.example.omniroute.data.model.TelemetryLog
import com.example.omniroute.ui.theme.*
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private enum class PercentileSortMode(val label: String, val tag: String) {
    P99("p99", "p99"),
    P50("p50", "p50"),
    TPS("tok/s", "tps")
}

private data class ProviderPercentileMetric(
    val providerId: String,
    val providerName: String,
    val shortCode: String,
    val circuitState: CircuitState,
    val p50Ms: Int,
    val p95Ms: Int,
    val p99Ms: Int,
    val throughputTps: Int,
    val sampleCount: Int,
    val sourceLabel: String
)

private fun computeInterpolatedPercentile(sorted: List<Int>, q: Double): Int {
    if (sorted.isEmpty()) return 0
    if (sorted.size == 1) return sorted.first()
    val pos = (sorted.size - 1) * q
    val lo = floor(pos).toInt()
    val hi = ceil(pos).toInt()
    val frac = pos - lo
    return (sorted[lo] + (sorted[hi] - sorted[lo]) * frac).roundToInt()
}

private fun buildPercentileMetrics(
    providers: List<Provider>,
    logs: List<TelemetryLog>
): List<ProviderPercentileMetric> {
    val baselineThroughput = mapOf(
        "groq" to 386,
        "gemini" to 174,
        "mistral" to 136,
        "openrouter" to 118,
        "deepseek" to 96,
        "ollama" to 82
    )
    val shortCodes = mapOf(
        "gemini" to "GEM",
        "mistral" to "MIS",
        "groq" to "GRQ",
        "deepseek" to "DSK",
        "openrouter" to "OPR",
        "ollama" to "OLL"
    )
    val activeProviders = providers.filter { it.isConfigured }.ifEmpty { providers }
    if (activeProviders.isEmpty()) return emptyList()

    return activeProviders.map { prov ->
        val firstWord = prov.name.substringBefore(" ")
        val matchingLogs = logs.filter {
            it.provider.contains(firstWord, ignoreCase = true) ||
                it.provider.contains(prov.id, ignoreCase = true)
        }
        val sortedLat = matchingLogs.map { it.latencyMs.coerceAtLeast(15) }.sorted()
        val baseLat = prov.latencyMs.coerceAtLeast(20)
        val jitterPct = ((prov.id.hashCode() and 0x7FFFFFFF) % 9) * 0.015

        val (p50, p95, p99, source) = when {
            sortedLat.size >= 5 -> {
                val lp50 = computeInterpolatedPercentile(sortedLat, 0.50)
                val lp95 = maxOf(lp50, computeInterpolatedPercentile(sortedLat, 0.95))
                val lp99 = maxOf(lp95, computeInterpolatedPercentile(sortedLat, 0.99))
                PercentileResult(lp50, lp95, lp99, "LIVE")
            }
            sortedLat.isNotEmpty() -> {
                val lp50 = computeInterpolatedPercentile(sortedLat, 0.50)
                val lMax = sortedLat.last()
                val mult95 = if (prov.circuitState == CircuitState.OPEN) 2.1 else if (prov.circuitState == CircuitState.HALF_OPEN) 1.88 else 1.54 + jitterPct
                val mult99 = if (prov.circuitState == CircuitState.OPEN) 2.75 else if (prov.circuitState == CircuitState.HALF_OPEN) 2.6 else 2.08 + jitterPct * 1.4
                val est95 = maxOf(lMax, (lp50 * mult95).roundToInt())
                val est99 = maxOf(est95 + 12, (lp50 * mult99).roundToInt())
                PercentileResult(lp50, est95, est99, "BLENDED")
            }
            else -> {
                val mult95 = when (prov.circuitState) {
                    CircuitState.OPEN -> 2.15
                    CircuitState.HALF_OPEN -> 1.92
                    CircuitState.CLOSED -> 1.52 + jitterPct
                }
                val mult99 = when (prov.circuitState) {
                    CircuitState.OPEN -> 2.8
                    CircuitState.HALF_OPEN -> 2.68
                    CircuitState.CLOSED -> 2.04 + jitterPct * 1.5
                }
                val est95 = when (prov.circuitState) {
                    CircuitState.OPEN -> maxOf(680, (baseLat * mult95).roundToInt())
                    else -> (baseLat * mult95).roundToInt()
                }
                val est99 = when (prov.circuitState) {
                    CircuitState.OPEN -> maxOf(960, (baseLat * mult99).roundToInt())
                    else -> maxOf(est95 + 18, (baseLat * mult99).roundToInt())
                }
                PercentileResult(baseLat, est95, est99, "EST")
            }
        }

        val baseTps = baselineThroughput[prov.id] ?: 125
        val tps = if (matchingLogs.isNotEmpty()) {
            val samples = matchingLogs.map { log ->
                val secs = log.latencyMs.coerceAtLeast(40) / 1000.0
                (log.completionTokens / secs).toInt().coerceIn(45, 520)
            }
            ((samples.average() * 0.65) + (baseTps * 0.35)).roundToInt()
        } else {
            baseTps
        }

        ProviderPercentileMetric(
            providerId = prov.id,
            providerName = prov.name,
            shortCode = shortCodes[prov.id] ?: prov.name.take(3).uppercase(Locale.US),
            circuitState = prov.circuitState,
            p50Ms = p50,
            p95Ms = p95,
            p99Ms = p99,
            throughputTps = tps,
            sampleCount = sortedLat.size,
            sourceLabel = source
        )
    }
}

private data class PercentileResult(
    val p50: Int,
    val p95: Int,
    val p99: Int,
    val source: String
)

@Composable
fun GatewayPercentileThroughputCard(
    providers: List<Provider>,
    telemetryLogs: List<TelemetryLog>,
    modifier: Modifier = Modifier
) {
    var sortMode by remember { mutableStateOf(PercentileSortMode.P99) }
    var selectedProviderId by remember { mutableStateOf<String?>(null) }

    val rawMetrics = remember(providers, telemetryLogs) {
        buildPercentileMetrics(providers, telemetryLogs)
    }
    if (rawMetrics.isEmpty()) return

    val sortedMetrics = remember(rawMetrics, sortMode) {
        when (sortMode) {
            PercentileSortMode.P99 -> rawMetrics.sortedByDescending { it.p99Ms }
            PercentileSortMode.P50 -> rawMetrics.sortedBy { it.p50Ms }
            PercentileSortMode.TPS -> rawMetrics.sortedByDescending { it.throughputTps }
        }
    }

    val maxP99 = remember(sortedMetrics) {
        val rawMax = sortedMetrics.maxOfOrNull { it.p99Ms } ?: 400
        ((rawMax + 99) / 100) * 100
    }.coerceAtLeast(300)

    val maxTps = remember(sortedMetrics) {
        (sortedMetrics.maxOfOrNull { it.throughputTps } ?: 200).coerceAtLeast(100)
    }

    val focused = sortedMetrics.firstOrNull { it.providerId == selectedProviderId } ?: sortedMetrics.first()

    Surface(
        color = OmniSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, OmniBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("gateway_percentile_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Sort Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Throughput & Latency Percentiles",
                        color = OmniTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "p50 / p95 / p99 tail-latency spread alongside live tok/s",
                        color = OmniTextMuted,
                        fontSize = 11.sp
                    )
                }

                Row(
                    modifier = Modifier
                        .background(OmniCardDeep, RoundedCornerShape(10.dp))
                        .border(1.dp, OmniBorder, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    PercentileSortMode.entries.forEach { mode ->
                        val active = sortMode == mode
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) OmniSurfaceElevated else Color.Transparent)
                                .clickable { sortMode = mode }
                                .padding(horizontal = 8.dp)
                                .testTag("percentile_sort_${mode.tag}")
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    !active -> OmniTextMuted
                                    mode == PercentileSortMode.P99 -> OmniRed
                                    mode == PercentileSortMode.P50 -> OmniCyan
                                    else -> OmniMagenta
                                }
                            )
                        }
                    }
                }
            }

            // Legend Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PercentileLegendItem(color = OmniCyan, label = "p50")
                PercentileLegendItem(color = OmniYellow, label = "p95")
                PercentileLegendItem(color = OmniRed, label = "p99")
                PercentileLegendItem(color = OmniMagenta, label = "tok/s")
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "0–${maxP99}ms",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = OmniTextMuted
                )
            }

            // Whisker Rows
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sortedMetrics.forEach { item ->
                    val isSelected = item.providerId == focused.providerId
                    val statusColor = when (item.circuitState) {
                        CircuitState.OPEN -> OmniRed
                        CircuitState.HALF_OPEN -> OmniYellow
                        CircuitState.CLOSED -> OmniGreen
                    }
                    val tpsFraction = (item.throughputTps.toFloat() / maxTps.toFloat()).coerceIn(0.08f, 1f)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) OmniSurfaceElevated else OmniCardDeep)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) OmniCyan.copy(alpha = 0.55f) else OmniBorder.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { selectedProviderId = item.providerId }
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                            .testTag("percentile_row_${item.providerId}")
                    ) {
                        // Left provider code & status dot
                        Column(modifier = Modifier.width(54.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Text(
                                    text = item.shortCode,
                                    color = OmniTextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(
                                text = item.sourceLabel,
                                color = if (item.sourceLabel == "LIVE") OmniGreen else OmniTextMuted,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Center whisker range track (p50 -> p95 -> p99)
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .height(24.dp)
                        ) {
                            val trackY = size.height / 2f
                            val trackH = 6.dp.toPx()
                            val padX = 6.dp.toPx()
                            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)

                            // Background track
                            drawRoundRect(
                                color = Color(0xFF1B2335),
                                topLeft = Offset(padX, trackY - trackH / 2f),
                                size = Size(usableW, trackH),
                                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                            )

                            // Subtle mid grid tick
                            drawLine(
                                color = Color(0xFF334155),
                                start = Offset(padX + usableW * 0.5f, trackY - 8.dp.toPx()),
                                end = Offset(padX + usableW * 0.5f, trackY + 8.dp.toPx()),
                                strokeWidth = 1.dp.toPx()
                            )

                            val x50 = padX + usableW * (item.p50Ms.toFloat() / maxP99.toFloat()).coerceIn(0f, 1f)
                            val x95 = padX + usableW * (item.p95Ms.toFloat() / maxP99.toFloat()).coerceIn(0f, 1f)
                            val x99 = padX + usableW * (item.p99Ms.toFloat() / maxP99.toFloat()).coerceIn(0f, 1f)

                            // Tail ribbon (p50 -> p99)
                            val spanW = (x99 - x50).coerceAtLeast(3.dp.toPx())
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(OmniCyan, OmniYellow, OmniRed),
                                    startX = x50,
                                    endX = x50 + spanW
                                ),
                                topLeft = Offset(x50, trackY - trackH / 2f),
                                size = Size(spanW, trackH),
                                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                            )

                            // p50 marker (cyan circle)
                            drawCircle(color = Color(0xFF0B0F19), radius = 5.5.dp.toPx(), center = Offset(x50, trackY))
                            drawCircle(color = OmniCyan, radius = 4.dp.toPx(), center = Offset(x50, trackY))

                            // p95 marker (amber diamond)
                            val d = 4.8.dp.toPx()
                            val diamond = Path().apply {
                                moveTo(x95, trackY - d)
                                lineTo(x95 + d, trackY)
                                lineTo(x95, trackY + d)
                                lineTo(x95 - d, trackY)
                                close()
                            }
                            drawPath(path = diamond, color = OmniYellow)

                            // p99 marker (red vertical cap)
                            drawRoundRect(
                                color = OmniRed,
                                topLeft = Offset(x99 - 2.dp.toPx(), trackY - 7.5.dp.toPx()),
                                size = Size(4.dp.toPx(), 15.dp.toPx()),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }

                        // Right throughput mini-gauge pill
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.width(62.dp)
                        ) {
                            Text(
                                text = "${item.throughputTps} t/s",
                                color = OmniMagenta,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(OmniSurfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(tpsFraction)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(OmniMagenta)
                                )
                            }
                        }
                    }
                }
            }

            // Focused SLA Breakdown Strip
            Surface(
                color = OmniCardDeep,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, OmniBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${focused.providerName} · ${focused.circuitState.name}",
                            color = OmniTextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (focused.sampleCount > 0) "${focused.sampleCount} live sample${if (focused.sampleCount == 1) "" else "s"}" else "Baseline profile",
                            color = OmniTextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        PercentileStatCell("p50", "${focused.p50Ms}ms", OmniCyan)
                        PercentileStatCell("p95", "${focused.p95Ms}ms", OmniYellow)
                        PercentileStatCell("p99", "${focused.p99Ms}ms", OmniRed)
                        PercentileStatCell("Spread", "+${(focused.p99Ms - focused.p50Ms).coerceAtLeast(0)}ms", OmniTextPrimary)
                        PercentileStatCell("Rate", "${focused.throughputTps} t/s", OmniMagenta)
                    }
                }
            }
        }
    }
}

@Composable
private fun PercentileLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            color = OmniTextSecondary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun PercentileStatCell(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            color = OmniTextMuted,
            fontSize = 10.sp
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
