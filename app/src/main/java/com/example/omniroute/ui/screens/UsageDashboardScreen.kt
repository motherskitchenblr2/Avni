package com.example.omniroute.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.omniroute.data.model.*
import com.example.omniroute.ui.OmniRouteViewModel
import com.example.omniroute.ui.components.*
import com.example.omniroute.ui.theme.*
import java.util.Locale

private val ProviderAccentColors = listOf(
    OmniCyan,
    OmniMagenta,
    OmniOrange,
    OmniPurple
)

@Composable
fun UsageDashboardScreen(
    viewModel: OmniRouteViewModel,
    onOpenInspector: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snapshot by viewModel.apiUsageSnapshot.collectAsState()
    val telemetryLogs by viewModel.telemetryLogs.collectAsState()
    val selectedTelemetry by viewModel.selectedTelemetry.collectAsState()

    var selectedBarIndex by remember(snapshot.timeframe) {
        mutableIntStateOf((snapshot.barGroups.size - 1).coerceAtLeast(0))
    }
    var selectedProviderIndex by remember(snapshot.timeframe) {
        mutableIntStateOf(-1)
    }
    var showLatencyInQuickGrid by remember { mutableStateOf(false) }

    selectedTelemetry?.let { log ->
        TelemetryDetailDialog(
            log = log,
            onDismiss = { viewModel.selectTelemetry(null) }
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 800.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Header + Overview KPIs + Timeframe Switcher
            item {
                UsageHeaderSection(
                    snapshot = snapshot,
                    onSelectTimeframe = { viewModel.setUsageTimeframe(it) },
                    onOpenInspector = onOpenInspector
                )
            }

            // 2. Three Mini Area Sparkline Cards (Reference top row)
            item {
                SparklineMetricsRow(
                    sparklines = snapshot.sparklines,
                    isWide = isWide
                )
            }

            // 3. Token Savings Grouped Bar Chart + Provider Quick Grid
            item {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        TokenSavingsBarCard(
                            groups = snapshot.barGroups,
                            selectedIndex = selectedBarIndex,
                            onSelectGroup = { selectedBarIndex = it },
                            modifier = Modifier.weight(1.25f)
                        )
                        ProviderQuickGridCard(
                            shares = snapshot.providerShares,
                            selectedIndex = selectedProviderIndex,
                            showLatency = showLatencyInQuickGrid,
                            onToggleMode = { showLatencyInQuickGrid = it },
                            onSelectProvider = { idx ->
                                selectedProviderIndex = if (selectedProviderIndex == idx) -1 else idx
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        TokenSavingsBarCard(
                            groups = snapshot.barGroups,
                            selectedIndex = selectedBarIndex,
                            onSelectGroup = { selectedBarIndex = it }
                        )
                        ProviderQuickGridCard(
                            shares = snapshot.providerShares,
                            selectedIndex = selectedProviderIndex,
                            showLatency = showLatencyInQuickGrid,
                            onToggleMode = { showLatencyInQuickGrid = it },
                            onSelectProvider = { idx ->
                                selectedProviderIndex = if (selectedProviderIndex == idx) -1 else idx
                            }
                        )
                    }
                }
            }

            // 4. Provider Efficiency Rate (2x2 Donuts) + Overall Distribution (Rose Pie + Summary)
            item {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        ProviderEfficiencyCard(
                            shares = snapshot.providerShares,
                            selectedIndex = selectedProviderIndex,
                            onSelectProvider = { idx ->
                                selectedProviderIndex = if (selectedProviderIndex == idx) -1 else idx
                            },
                            modifier = Modifier.weight(1f)
                        )
                        OverallDistributionCard(
                            snapshot = snapshot,
                            selectedIndex = selectedProviderIndex,
                            onSelectSlice = { idx ->
                                selectedProviderIndex = if (selectedProviderIndex == idx) -1 else idx
                            },
                            onClearSelection = { selectedProviderIndex = -1 },
                            modifier = Modifier.weight(1.15f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        ProviderEfficiencyCard(
                            shares = snapshot.providerShares,
                            selectedIndex = selectedProviderIndex,
                            onSelectProvider = { idx ->
                                selectedProviderIndex = if (selectedProviderIndex == idx) -1 else idx
                            }
                        )
                        OverallDistributionCard(
                            snapshot = snapshot,
                            selectedIndex = selectedProviderIndex,
                            onSelectSlice = { idx ->
                                selectedProviderIndex = if (selectedProviderIndex == idx) -1 else idx
                            },
                            onClearSelection = { selectedProviderIndex = -1 }
                        )
                    }
                }
            }

            // 5. Recent Routed Activities Table (Live telemetryLogs)
            item {
                RecentRoutedActivityCard(
                    logs = telemetryLogs,
                    onClickLog = { viewModel.selectTelemetry(it) },
                    onOpenInspector = onOpenInspector
                )
            }
        }
    }
}

@Composable
private fun UsageHeaderSection(
    snapshot: ApiUsageSnapshot,
    onSelectTimeframe: (UsageTimeframe) -> Unit,
    onOpenInspector: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Title & Live Inspector Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(OmniCyan)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "TELEMETRY & SAVINGS",
                        color = OmniCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "API Usage",
                    style = MaterialTheme.typography.headlineLarge,
                    color = OmniTextPrimary
                )
            }

            OutlinedButton(
                onClick = onOpenInspector,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = OmniCyan),
                border = BorderStroke(1.dp, OmniBorder),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("usage_open_inspector_btn")
            ) {
                Icon(
                    Icons.Default.ReceiptLong,
                    contentDescription = "Open Live Inspector",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Live Logs", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Overview Hero Totals (mirrors "Total Balance" & "Pending" in reference)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = OmniSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp,
                    Brush.horizontalGradient(listOf(OmniCyan.copy(alpha = 0.65f), OmniPurple.copy(alpha = 0.45f)))
                ),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "Tokens Saved",
                        color = OmniTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        formatCompactCount(snapshot.totalTokensSaved),
                        color = OmniTextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = String.format(Locale.US, "$%.2f est. saved", snapshot.estCostSavedUsd),
                        color = OmniGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Surface(
                color = OmniSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OmniBorder),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "Routed Requests",
                        color = OmniTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        formatCompactCount(snapshot.totalRequests.toLong()),
                        color = OmniTextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f%% free-tier", snapshot.freeTierRoutedPercent),
                        color = OmniCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Segmented Timeframe Pill (mirrors Portfolio | History | Current in reference)
        Surface(
            color = OmniCardDeep,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, OmniBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                UsageTimeframe.entries.forEach { tf ->
                    val selected = snapshot.timeframe == tf
                    val bg by animateColorAsState(
                        targetValue = if (selected) OmniSurfaceElevated else Color.Transparent,
                        label = "tf_bg"
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (selected) OmniCyan else OmniTextMuted,
                        label = "tf_text"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .then(
                                if (selected) Modifier.border(
                                    1.dp,
                                    OmniCyan.copy(alpha = 0.45f),
                                    RoundedCornerShape(10.dp)
                                ) else Modifier
                            )
                            .clickable { onSelectTimeframe(tf) }
                            .testTag("timeframe_${tf.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tf.label,
                            color = textColor,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SparklineMetricsRow(
    sparklines: List<UsageSparklineMetric>,
    isWide: Boolean
) {
    val accentPairs = listOf(
        OmniMagenta to OmniMagenta,
        OmniOrange to OmniYellow,
        OmniCyan to OmniSkyBlue
    )

    if (isWide) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            sparklines.forEachIndexed { idx, metric ->
                val (lineCol, fillCol) = accentPairs[idx % accentPairs.size]
                SparklineMetricCard(
                    metric = metric,
                    lineColor = lineCol,
                    fillColor = fillCol,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            sparklines.forEachIndexed { idx, metric ->
                val (lineCol, fillCol) = accentPairs[idx % accentPairs.size]
                SparklineMetricCard(
                    metric = metric,
                    lineColor = lineCol,
                    fillColor = fillCol,
                    modifier = Modifier.width(232.dp)
                )
            }
        }
    }
}

@Composable
private fun SparklineMetricCard(
    metric: UsageSparklineMetric,
    lineColor: Color,
    fillColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = OmniSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OmniBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    metric.title,
                    color = OmniTextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Delta trend box matching reference up/down triangle badge
                Surface(
                    color = OmniCardDeep,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, OmniBorder.copy(alpha = 0.7f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val badgeColor = if (metric.isPositiveTrend) OmniGreen else OmniRed
                        Icon(
                            imageVector = if (metric.isPositiveTrend) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                            contentDescription = if (metric.isPositiveTrend) "Trending up" else "Trending down",
                            tint = badgeColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = metric.deltaText,
                            color = OmniTextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            AreaSparklineChart(
                points = metric.points,
                lineColor = lineColor,
                fillTopColor = fillColor,
                accessibilityLabel = "${metric.title} sparkline chart",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = OmniBorder.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    metric.footerLabel,
                    color = OmniTextMuted,
                    fontSize = 11.sp
                )
                Text(
                    metric.footerValue,
                    color = OmniTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun TokenSavingsBarCard(
    groups: List<TokenSavingsBarGroup>,
    selectedIndex: Int,
    onSelectGroup: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedGroup = groups.getOrNull(selectedIndex)

    OmniCard(modifier = modifier, borderColor = OmniBorder) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Token Savings Chart",
                    color = OmniTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Tap any period to inspect savings breakdown",
                    color = OmniTextMuted,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Compact Legend
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChartLegendDot(color = OmniMagenta, label = "RTK Saved")
            ChartLegendDot(color = OmniOrange, label = "Cache Hit")
            ChartLegendDot(color = OmniCyan, label = "Free Tier")
        }

        Spacer(modifier = Modifier.height(12.dp))

        GroupedGradientBarChart(
            groups = groups,
            selectedGroupIndex = selectedIndex,
            onSelectGroup = onSelectGroup,
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .testTag("token_savings_bar_chart")
        )

        if (selectedGroup != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                color = OmniCardDeep,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, OmniBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "${selectedGroup.label} Summary",
                            color = OmniCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${formatCompactCount(selectedGroup.totalRequests.toLong())} requests routed",
                            color = OmniTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "${formatCompactCount(selectedGroup.totalTokensSaved)} saved",
                            color = OmniGreen,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            "RTK ${selectedGroup.rtkSavedPercent.toInt()}% · Free ${selectedGroup.freeRoutedPercent.toInt()}%",
                            color = OmniTextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderQuickGridCard(
    shares: List<ProviderTrafficShare>,
    selectedIndex: Int,
    showLatency: Boolean,
    onToggleMode: (Boolean) -> Unit,
    onSelectProvider: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    OmniCard(modifier = modifier, borderColor = OmniBorder) {
        // Header with "Tokens | Latency" toggle (echoes Buy | Sell in reference)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Provider Traffic",
                color = OmniTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(OmniCardDeep)
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ModeToggleChip(
                    label = "Tokens",
                    selected = !showLatency,
                    onClick = { onToggleMode(false) },
                    testTag = "quick_grid_tokens_btn"
                )
                ModeToggleChip(
                    label = "Latency",
                    selected = showLatency,
                    onClick = { onToggleMode(true) },
                    testTag = "quick_grid_latency_btn"
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2x2 Grid of Provider Cards
        val rows = shares.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEachIndexed { rowIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEachIndexed { colIdx, item ->
                        val globalIdx = rowIdx * 2 + colIdx
                        val accent = ProviderAccentColors[globalIdx % ProviderAccentColors.size]
                        val isSelected = selectedIndex == globalIdx

                        Surface(
                            color = if (isSelected) OmniSurfaceElevated else OmniCardDeep,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) accent else OmniBorder.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 68.dp)
                                .clickable { onSelectProvider(globalIdx) }
                                .testTag("provider_quick_card_${item.providerId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.18f))
                                            .border(1.dp, accent.copy(alpha = 0.6f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = item.shortCode.take(1),
                                            color = accent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = item.providerName.substringBefore(" "),
                                            color = OmniTextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${formatCompactCount(item.requests.toLong())} req",
                                            color = OmniTextMuted,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (showLatency) "${item.avgLatencyMs}ms" else formatCompactCount(item.tokensSaved),
                                        color = if (showLatency) OmniCyan else OmniGreen,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = if (showLatency) "TTFT" else String.format(Locale.US, "$%.0f", item.estCostSavedUsd),
                                        color = OmniTextMuted,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderEfficiencyCard(
    shares: List<ProviderTrafficShare>,
    selectedIndex: Int,
    onSelectProvider: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ringPairs = listOf(
        OmniCyan to OmniMagenta,
        OmniMagenta to OmniCyan,
        OmniOrange to OmniCyan,
        OmniPurple to OmniCyan
    )

    OmniCard(modifier = modifier, borderColor = OmniBorder) {
        Text(
            "Savings Efficiency Rate",
            color = OmniTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Per-provider RTK compression & free-pool hit rate",
            color = OmniTextMuted,
            fontSize = 11.sp
        )

        Spacer(modifier = Modifier.height(16.dp))

        val rows = shares.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEachIndexed { rowIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEachIndexed { colIdx, item ->
                        val globalIdx = rowIdx * 2 + colIdx
                        val (primary, secondary) = ringPairs[globalIdx % ringPairs.size]
                        val isSelected = selectedIndex == globalIdx

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) OmniSurfaceVariant else OmniCardDeep)
                                .border(
                                    1.dp,
                                    if (isSelected) primary else OmniBorder.copy(alpha = 0.5f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectProvider(globalIdx) }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                                .testTag("efficiency_donut_${item.providerId}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.shortCode} rate",
                                    color = OmniTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = item.providerName.substringBefore(" "),
                                    color = OmniTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.sharePercent.toInt()}% traffic",
                                    color = OmniTextMuted,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            ProviderEfficiencyDonut(
                                percentage = item.efficiencyPercent,
                                primaryColor = primary,
                                secondaryColor = secondary,
                                size = 62.dp,
                                strokeWidth = 7.dp,
                                accessibilityLabel = "${item.providerName} efficiency ${item.efficiencyPercent} percent"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverallDistributionCard(
    snapshot: ApiUsageSnapshot,
    selectedIndex: Int,
    onSelectSlice: (Int) -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusedProvider = snapshot.providerShares.getOrNull(selectedIndex)

    OmniCard(modifier = modifier, borderColor = OmniBorder) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Traffic Distribution",
                    color = OmniTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Tap a wedge to inspect provider details",
                    color = OmniTextMuted,
                    fontSize = 11.sp
                )
            }

            if (focusedProvider != null) {
                TextButton(
                    onClick = onClearSelection,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("clear_slice_filter_btn")
                ) {
                    Text("Overall", color = OmniCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(148.dp)
            ) {
                VariableRadiusRosePieChart(
                    shares = snapshot.providerShares,
                    colors = ProviderAccentColors,
                    selectedIndex = selectedIndex,
                    onSelectSlice = onSelectSlice,
                    modifier = Modifier
                        .size(144.dp)
                        .testTag("provider_distribution_pie")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = focusedProvider?.providerName ?: "Overall share",
                    color = OmniTextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (focusedProvider != null) {
                    val accent = ProviderAccentColors[selectedIndex % ProviderAccentColors.size]
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${focusedProvider.providerName} · ${focusedProvider.sharePercent.toInt()}%",
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = focusedProvider.insightSummary,
                        color = OmniTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Text(
                        text = "Saved: ${formatCompactCount(focusedProvider.tokensSaved)} tok · ${focusedProvider.avgLatencyMs}ms",
                        color = OmniGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                } else {
                    Text(
                        text = snapshot.overallSummary,
                        color = OmniTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }

                // Compact provider color legend
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    snapshot.providerShares.chunked(2).forEachIndexed { rIdx, pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEachIndexed { cIdx, share ->
                                val idx = rIdx * 2 + cIdx
                                ChartLegendDot(
                                    color = ProviderAccentColors[idx % ProviderAccentColors.size],
                                    label = "${share.shortCode} ${share.sharePercent.toInt()}%"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentRoutedActivityCard(
    logs: List<TelemetryLog>,
    onClickLog: (TelemetryLog) -> Unit,
    onOpenInspector: () -> Unit
) {
    OmniCard(borderColor = OmniBorder) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Recent Activities",
                color = OmniTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            TextButton(
                onClick = onOpenInspector,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.testTag("recent_activities_view_all")
            ) {
                Text("Inspector", color = OmniCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "View all logs",
                    tint = OmniCyan,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Table Header (mirrors Currency | Send | Receive | Conditions in reference)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Provider", color = OmniTextMuted, fontSize = 11.sp, modifier = Modifier.weight(1.3f))
            Text("Saved", color = OmniTextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.9f))
            Text("Latency", color = OmniTextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.8f))
            Text("Status", color = OmniTextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.9f))
        }

        HorizontalDivider(color = OmniBorder.copy(alpha = 0.6f))

        if (logs.isEmpty()) {
            Text(
                text = "Send a message in Playground to populate live routing telemetry here.",
                color = OmniTextMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 14.dp)
            )
        } else {
            logs.take(5).forEachIndexed { idx, log ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onClickLog(log) }
                        .padding(vertical = 8.dp)
                        .testTag("usage_activity_row_$idx"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1.3f)) {
                        Text(
                            text = log.provider,
                            color = OmniTextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = log.model,
                            color = OmniTextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = "+${log.savedTokens} tok",
                        color = OmniGreen,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(0.9f)
                    )

                    Text(
                        text = "${log.latencyMs}ms",
                        color = OmniCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(0.8f)
                    )

                    Box(modifier = Modifier.weight(0.9f)) {
                        val isFailover = log.fallbackTriggered
                        val statusColor = if (isFailover) OmniYellow else OmniGreen
                        Surface(
                            color = statusColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (isFailover) "Failover" else "Completed",
                                color = statusColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (idx < logs.take(5).lastIndex) {
                    HorizontalDivider(color = OmniBorder.copy(alpha = 0.35f))
                }
            }
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = OmniTextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ModeToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) OmniSurfaceElevated else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) OmniCyan else OmniTextMuted,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

private fun formatCompactCount(value: Long): String {
    return when {
        value >= 1_000_000_000L -> String.format(Locale.US, "%.2fB", value / 1_000_000_000.0)
        value >= 1_000_000L -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
        value >= 1_000L -> String.format(Locale.US, "%.1fK", value / 1_000.0)
        else -> value.toString()
    }
}
