package com.example.omniroute.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.omniroute.data.model.*
import com.example.omniroute.ui.OmniRouteViewModel
import com.example.omniroute.ui.SystemHealthSummary
import com.example.omniroute.ui.alerts.WebhookConfigState
import com.example.omniroute.ui.alerts.WebhookPlatform
import com.example.omniroute.ui.components.*
import com.example.omniroute.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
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
    userEmail: String? = null,
    onSignOut: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val snapshot by viewModel.apiUsageSnapshot.collectAsState()
    val telemetryLogs by viewModel.dashboardTelemetryLogs.collectAsState()
    val providers by viewModel.providers.collectAsState()
    val selectedTelemetry by viewModel.selectedTelemetry.collectAsState()
    val syncState by viewModel.syncState.collectAsState()
    val accentTheme by viewModel.accentTheme.collectAsState()
    val liveStreamEnabled by viewModel.livePacketStreamEnabled.collectAsState()
    val refreshIntervalSec by viewModel.telemetryRefreshIntervalSec.collectAsState()
    val pendingEventsCount by viewModel.pendingStreamEventsCount.collectAsState()
    val lastRefreshMs by viewModel.lastDashboardRefreshMs.collectAsState()
    val systemHealth by viewModel.systemHealth.collectAsState()
    val webhookState by viewModel.webhookState.collectAsState()
    val isTestingWebhook by viewModel.isTestingWebhook.collectAsState()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportStatusMessage by remember { mutableStateOf<String?>(null) }
    var exportStatusIsError by remember { mutableStateOf(false) }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val csvText = viewModel.buildUsageCsvContent()
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csvText.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: error("Unable to open output stream for selected file")
                    }
                }
                result.onSuccess {
                    exportStatusIsError = false
                    exportStatusMessage = "Exported ${snapshot.timeframe.label} analytics & ${telemetryLogs.size} logs to CSV."
                }.onFailure { err ->
                    exportStatusIsError = true
                    exportStatusMessage = "CSV export failed: ${err.localizedMessage ?: "unknown error"}"
                }
            }
        }
    }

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
                    syncState = syncState,
                    systemHealth = systemHealth,
                    liveStreamEnabled = liveStreamEnabled,
                    refreshIntervalSec = refreshIntervalSec,
                    pendingEventsCount = pendingEventsCount,
                    lastRefreshMs = lastRefreshMs,
                    userEmail = userEmail,
                    exportStatusMessage = exportStatusMessage,
                    exportStatusIsError = exportStatusIsError,
                    onDismissExportStatus = { exportStatusMessage = null },
                    onToggleLiveStream = { viewModel.toggleLivePacketStream() },
                    onCycleRefreshInterval = { viewModel.cycleTelemetryRefreshInterval() },
                    onSelectTimeframe = { viewModel.setUsageTimeframe(it) },
                    onExportCsv = {
                        csvExportLauncher.launch(viewModel.suggestedUsageCsvFilename())
                    },
                    onOpenInspector = onOpenInspector,
                    onSignOut = onSignOut
                )
            }

            // 1b. Accent Color Customization Picker
            item {
                AccentThemePickerCard(
                    selectedTheme = accentTheme,
                    onSelectTheme = { viewModel.setAccentTheme(it) }
                )
            }

            // 1c. Discord & Slack Circuit-Breaker Webhook Alert Configuration
            item {
                WebhookAlertConfigCard(
                    state = webhookState,
                    isTesting = isTestingWebhook,
                    onSave = { url, platform, enabled ->
                        viewModel.saveWebhookConfig(url, platform, enabled)
                    },
                    onToggleEnabled = { viewModel.toggleWebhookAlertsEnabled() },
                    onTest = { url, platform -> viewModel.sendTestWebhookAlert(url, platform) },
                    onClear = { viewModel.clearWebhookConfig() }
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

            // 3b. Active Provider Latency vs Throughput Breakdown Chart
            item {
                ProviderLatencyThroughputCard(
                    metrics = snapshot.providerPerformance
                )
            }

            // 3b-ii. API Gateway Throughput & Latency Percentile Breakdown (p50/p95/p99)
            item {
                GatewayPercentileThroughputCard(
                    providers = providers,
                    telemetryLogs = telemetryLogs
                )
            }

            // 3c. Cost Estimation Tool & ROI Projection
            item {
                CostEstimationCard()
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
    syncState: CloudSyncState,
    systemHealth: SystemHealthSummary,
    liveStreamEnabled: Boolean,
    refreshIntervalSec: Int,
    pendingEventsCount: Int,
    lastRefreshMs: Long,
    userEmail: String?,
    exportStatusMessage: String?,
    exportStatusIsError: Boolean,
    onDismissExportStatus: () -> Unit,
    onToggleLiveStream: () -> Unit,
    onCycleRefreshInterval: () -> Unit,
    onSelectTimeframe: (UsageTimeframe) -> Unit,
    onExportCsv: () -> Unit,
    onOpenInspector: () -> Unit,
    onSignOut: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Title + Cloud Sync Badge + Sign Out
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val accent = MaterialTheme.colorScheme.primary
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "TELEMETRY & SAVINGS",
                        color = accent,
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = OmniSurfaceVariant,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, OmniBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CloudDone,
                            contentDescription = "Cloud Sync Status",
                            tint = when (syncState) {
                                is CloudSyncState.Synced -> OmniGreen
                                is CloudSyncState.Connecting -> OmniCyan
                                is CloudSyncState.Error -> OmniYellow
                            },
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = when (syncState) {
                                is CloudSyncState.Synced -> "Synced"
                                is CloudSyncState.Connecting -> "Syncing..."
                                is CloudSyncState.Error -> "Offline"
                            },
                            color = OmniTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("usage_sign_out_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Logout,
                        contentDescription = "Sign out ${userEmail ?: ""}",
                        tint = OmniTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // System Health Score % Indicator + Auto-Refresh Stream Controls
        SystemHealthAndStreamBar(
            health = systemHealth,
            liveStreamEnabled = liveStreamEnabled,
            refreshIntervalSec = refreshIntervalSec,
            pendingEventsCount = pendingEventsCount,
            lastRefreshMs = lastRefreshMs,
            onToggleLiveStream = onToggleLiveStream,
            onCycleRefreshInterval = onCycleRefreshInterval
        )

        // Quick Action Buttons: Export CSV + Live Logs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val accentPrimary = MaterialTheme.colorScheme.primary
            Button(
                onClick = onExportCsv,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentPrimary.copy(alpha = 0.16f),
                    contentColor = accentPrimary
                ),
                border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("usage_export_csv_btn")
            ) {
                Icon(
                    Icons.Default.FileDownload,
                    contentDescription = "Export CSV",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Export CSV", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onOpenInspector,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = OmniTextPrimary),
                border = BorderStroke(1.dp, OmniBorder),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("usage_open_inspector_btn")
            ) {
                Icon(
                    Icons.Default.ReceiptLong,
                    contentDescription = "Open Live Inspector",
                    tint = accentPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Live Logs", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (exportStatusMessage != null) {
            val accent = if (exportStatusIsError) OmniRed else OmniGreen
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("usage_csv_status_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (exportStatusIsError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = exportStatusMessage,
                            color = OmniTextPrimary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(
                        onClick = onDismissExportStatus,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Dismiss export notice",
                            tint = OmniTextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Overview Hero Totals (with smooth numerical count-up animations)
        val animatedTokensSaved = rememberAnimatedCountLong(snapshot.totalTokensSaved, durationMillis = 850)
        val animatedEstCost = rememberAnimatedCountFloat(snapshot.estCostSavedUsd.toFloat(), durationMillis = 850)
        val animatedTotalRequests = rememberAnimatedCountInt(snapshot.totalRequests, durationMillis = 850)
        val animatedFreeTierPct = rememberAnimatedCountFloat(snapshot.freeTierRoutedPercent, durationMillis = 850)

        val heroAccent = MaterialTheme.colorScheme.primary
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = OmniSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp,
                    Brush.horizontalGradient(listOf(heroAccent.copy(alpha = 0.72f), OmniPurple.copy(alpha = 0.4f)))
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
                        formatCompactCount(animatedTokensSaved),
                        color = OmniTextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = String.format(Locale.US, "$%.2f est. saved", animatedEstCost),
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
                        formatCompactCount(animatedTotalRequests.toLong()),
                        color = OmniTextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f%% free-tier", animatedFreeTierPct),
                        color = heroAccent,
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
                        targetValue = if (selected) heroAccent else OmniTextMuted,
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
                                    heroAccent.copy(alpha = 0.45f),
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
private fun ProviderLatencyThroughputCard(
    metrics: List<ProviderPerformanceMetric>,
    modifier: Modifier = Modifier
) {
    var sortByThroughput by remember { mutableStateOf(true) }
    val orderedMetrics = remember(metrics, sortByThroughput) {
        if (sortByThroughput) {
            metrics.sortedByDescending { it.throughputTps }
        } else {
            metrics.sortedBy { it.latencyMs }
        }
    }
    var selectedIdx by remember(orderedMetrics) { mutableIntStateOf(0) }
    val focused = orderedMetrics.getOrNull(selectedIdx)

    OmniCard(modifier = modifier, borderColor = OmniBorder) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Latency vs. Throughput",
                    color = OmniTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Active LLM providers · tap a row to inspect caps",
                    color = OmniTextMuted,
                    fontSize = 11.sp
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(OmniCardDeep)
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ModeToggleChip(
                    label = "tok/s",
                    selected = sortByThroughput,
                    onClick = { sortByThroughput = true },
                    testTag = "perf_sort_throughput_btn"
                )
                ModeToggleChip(
                    label = "TTFT",
                    selected = !sortByThroughput,
                    onClick = { sortByThroughput = false },
                    testTag = "perf_sort_latency_btn"
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChartLegendDot(color = OmniCyan, label = "Median Latency (ms)")
            ChartLegendDot(color = OmniMagenta, label = "Throughput (tok/s)")
        }

        Spacer(modifier = Modifier.height(12.dp))

        val chartHeight = (orderedMetrics.size.coerceAtLeast(1) * 52).dp
        ProviderLatencyThroughputChart(
            metrics = orderedMetrics,
            selectedIndex = selectedIdx,
            onSelectProvider = { selectedIdx = it },
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .testTag("provider_latency_throughput_chart")
        )

        if (focused != null) {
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
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            focused.providerName,
                            color = OmniTextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Limit: ${focused.rpmLimit} RPM · ${formatCompactCount(focused.tpmLimit.toLong())} TPM",
                            color = OmniTextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${focused.latencyMs} ms",
                                color = OmniCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text("TTFT", color = OmniTextMuted, fontSize = 9.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${focused.throughputTps} t/s",
                                color = OmniMagenta,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text("Speed", color = OmniTextMuted, fontSize = 9.sp)
                        }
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

@Composable
private fun CostEstimationCard(modifier: Modifier = Modifier) {
    var projectedTokens by remember { mutableFloatStateOf(5_000_000f) }
    var selectedTierIndex by remember { mutableIntStateOf(0) }
    val pricingTiers = listOf(
        Triple("Commercial GPT-4 / Claude Tier", 0.03f, "High-end proprietary reasoning models"),
        Triple("Standard Flash Tier", 0.005f, "Standard production assistant models"),
        Triple("Open-Source / LPU Tier", 0.0015f, "Cost-efficient open weights & Groq")
    )
    val currentTier = pricingTiers[selectedTierIndex]
    val costWithoutOmni = (projectedTokens / 1000f) * currentTier.second
    val costWithOmni = costWithoutOmni * (1f - 0.893f) * 0.05f
    val monthlySavings = (costWithoutOmni - costWithOmni).coerceAtLeast(0f)

    OmniCard(modifier = modifier, borderColor = OmniGreen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Cost Estimation Tool",
                    color = OmniTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Projected monthly spend based on pricing tiers & RTK compression",
                    color = OmniTextMuted,
                    fontSize = 11.sp
                )
            }
            Surface(
                color = OmniGreen.copy(alpha = 0.15f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    "ROI Optimizer",
                    color = OmniGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            pricingTiers.forEachIndexed { idx, tier ->
                val selected = idx == selectedTierIndex
                Surface(
                    color = if (selected) OmniSurfaceElevated else OmniCardDeep,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (selected) OmniGreen else OmniBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTierIndex = idx }
                        .testTag("cost_tier_$idx")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            tier.first.substringBefore(" "),
                            color = if (selected) OmniGreen else OmniTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "$${String.format(Locale.US, "%.3f", tier.second)}/1k",
                            color = OmniTextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Projected Monthly Volume", color = OmniTextSecondary, fontSize = 12.sp)
                Text(
                    formatCompactCount(projectedTokens.toLong()) + " tokens",
                    color = OmniCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Slider(
                value = projectedTokens,
                onValueChange = { projectedTokens = it },
                valueRange = 500_000f..50_000_000f,
                steps = 49,
                colors = SliderDefaults.colors(
                    thumbColor = OmniCyan,
                    activeTrackColor = OmniCyan,
                    inactiveTrackColor = OmniSurfaceVariant
                ),
                modifier = Modifier.testTag("cost_projection_slider")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = OmniBorder)
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = OmniCardDeep,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, OmniRed.copy(alpha = 0.4f)),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Without OmniRoute", color = OmniTextMuted, fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        String.format(Locale.US, "$%.2f", costWithoutOmni),
                        color = OmniRed,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text("Standard API billing", color = OmniTextMuted, fontSize = 9.sp)
                }
            }

            Surface(
                color = OmniCardDeep,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, OmniGreen.copy(alpha = 0.6f)),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("With OmniRoute RTK", color = OmniTextMuted, fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        String.format(Locale.US, "$%.2f", costWithOmni),
                        color = OmniGreen,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        String.format(Locale.US, "Save $%.2f/mo", monthlySavings),
                        color = OmniCyan,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun SystemHealthAndStreamBar(
    health: SystemHealthSummary,
    liveStreamEnabled: Boolean,
    refreshIntervalSec: Int,
    pendingEventsCount: Int,
    lastRefreshMs: Long,
    onToggleLiveStream: () -> Unit,
    onCycleRefreshInterval: () -> Unit
) {
    val healthColor by animateColorAsState(
        targetValue = when {
            health.scorePercent >= 90 -> OmniGreen
            health.scorePercent >= 70 -> OmniYellow
            else -> OmniRed
        },
        label = "health_score_color"
    )
    val animatedScore = rememberAnimatedCountInt(health.scorePercent, durationMillis = 650)
    val formattedRefreshTime = remember(lastRefreshMs) {
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(lastRefreshMs))
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Overall System Health Score % Indicator
        Surface(
            color = OmniSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, healthColor.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "System health score ${health.scorePercent} percent, ${health.statusLabel}, ${health.closedCount} of ${health.activeCount} breakers closed"
                }
                .testTag("dashboard_health_score_indicator")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 5.dp.toPx()
                            val inset = strokeWidth / 2f
                            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                            drawArc(
                                color = Color(0xFF1B2335),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = healthColor,
                                startAngle = -90f,
                                sweepAngle = (animatedScore.coerceIn(0, 100) / 100f) * 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                        Text(
                            text = "${animatedScore.coerceIn(0, 100)}%",
                            color = healthColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "System Health",
                                color = OmniTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = healthColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = health.statusLabel.uppercase(Locale.US),
                                    color = healthColor,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${health.closedCount}/${health.activeCount.coerceAtLeast(1)} closed · ${health.providerUptimePercent}% uptime · ${health.recentTripCount} recent trip${if (health.recentTripCount == 1) "" else "s"}",
                            color = OmniTextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Auto-Refresh Interval Toggle (Pause / Resume live telemetry stream)
        Surface(
            color = OmniCardDeep,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                1.dp,
                if (liveStreamEnabled) OmniGreen.copy(alpha = 0.42f) else OmniYellow.copy(alpha = 0.45f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (liveStreamEnabled) OmniGreen else OmniYellow)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (liveStreamEnabled) "Live Telemetry" else "Stream Paused",
                                color = OmniTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (pendingEventsCount > 0) {
                                Surface(
                                    color = OmniYellow.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(5.dp)
                                ) {
                                    Text(
                                        text = "+$pendingEventsCount queued",
                                        color = OmniYellow,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (liveStreamEnabled) {
                                "Every ${refreshIntervalSec}s · $formattedRefreshTime"
                            } else {
                                "Frozen · $formattedRefreshTime"
                            },
                            color = OmniTextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onCycleRefreshInterval,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OmniBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("dashboard_refresh_interval_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Cycle auto-refresh interval",
                            tint = if (liveStreamEnabled) OmniGreen else OmniTextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${refreshIntervalSec}s",
                            color = OmniTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Button(
                        onClick = onToggleLiveStream,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (liveStreamEnabled) OmniGreen.copy(alpha = 0.16f) else OmniYellow.copy(alpha = 0.18f),
                            contentColor = if (liveStreamEnabled) OmniGreen else OmniYellow
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (liveStreamEnabled) OmniGreen.copy(alpha = 0.55f) else OmniYellow.copy(alpha = 0.6f)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("dashboard_auto_refresh_toggle")
                    ) {
                        Icon(
                            imageVector = if (liveStreamEnabled) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (liveStreamEnabled) "Pause live telemetry stream" else "Resume live telemetry stream",
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (liveStreamEnabled) "Pause" else "Resume",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WebhookAlertConfigCard(
    state: WebhookConfigState,
    isTesting: Boolean,
    onSave: (String?, WebhookPlatform, Boolean) -> Unit,
    onToggleEnabled: () -> Unit,
    onTest: (String?, WebhookPlatform) -> Unit,
    onClear: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var selectedPlatform by remember(state.platform) { mutableStateOf(state.platform) }
    var urlInput by remember { mutableStateOf("") }
    val accent = MaterialTheme.colorScheme.primary

    Surface(
        color = OmniSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (state.enabled) OmniGreen.copy(alpha = 0.45f) else OmniBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_webhook_alert_card")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (state.enabled) OmniGreen.copy(alpha = 0.16f) else accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Webhook Trip Alerts",
                            tint = if (state.enabled) OmniGreen else accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Webhook Trip Alerts",
                                color = OmniTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = if (state.enabled) OmniGreen.copy(alpha = 0.18f) else OmniSurfaceVariant,
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = if (state.enabled) "${state.platform.label.uppercase(Locale.US)} ON" else "OFF",
                                    color = if (state.enabled) OmniGreen else OmniTextMuted,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = if (state.hasConfiguredUrl) {
                                "${state.maskedUrlHint} · encrypted locally"
                            } else {
                                "Alert Discord or Slack when breakers trip to OPEN"
                            },
                            color = OmniTextMuted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse webhook settings" else "Expand webhook settings",
                    tint = OmniTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (expanded) {
                HorizontalDivider(color = OmniBorder)
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WebhookPlatform.entries.forEach { platform ->
                                val active = selectedPlatform == platform
                                FilterChip(
                                    selected = active,
                                    onClick = { selectedPlatform = platform },
                                    label = {
                                        Text(
                                            platform.label,
                                            fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.2f),
                                        selectedLabelColor = accent,
                                        containerColor = OmniCardDeep,
                                        labelColor = OmniTextSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = active,
                                        borderColor = OmniBorder,
                                        selectedBorderColor = accent.copy(alpha = 0.65f)
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("webhook_platform_${platform.name.lowercase(Locale.US)}")
                                )
                            }
                        }

                        Switch(
                            checked = state.enabled,
                            onCheckedChange = { onToggleEnabled() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OmniBg,
                                checkedTrackColor = OmniGreen,
                                uncheckedThumbColor = OmniTextMuted,
                                uncheckedTrackColor = OmniSurfaceVariant
                            ),
                            modifier = Modifier.testTag("webhook_enabled_toggle")
                        )
                    }

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = {
                            Text("${selectedPlatform.label} HTTPS Webhook URL", fontSize = 11.sp)
                        },
                        placeholder = {
                            Text(
                                text = if (state.hasConfiguredUrl) "Saved — paste new URL to replace" else selectedPlatform.placeholder,
                                fontSize = 11.sp,
                                color = OmniTextMuted
                            )
                        },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = OmniTextPrimary,
                            unfocusedTextColor = OmniTextPrimary,
                            focusedBorderColor = accent,
                            unfocusedBorderColor = OmniBorder,
                            focusedContainerColor = OmniCardDeep,
                            unfocusedContainerColor = OmniCardDeep
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("webhook_url_input")
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = OmniGreen,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Encrypted at rest via Android Keystore AES-256-GCM · never synced to Firestore",
                            color = OmniTextMuted,
                            fontSize = 10.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onSave(urlInput.takeIf { it.isNotBlank() }, selectedPlatform, true)
                                urlInput = ""
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = OmniBg
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("webhook_save_btn")
                        ) {
                            Text("Save", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                onTest(urlInput.takeIf { it.isNotBlank() }, selectedPlatform)
                            },
                            enabled = !isTesting && (urlInput.isNotBlank() || state.hasConfiguredUrl),
                            border = BorderStroke(1.dp, OmniBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("webhook_test_btn")
                        ) {
                            Text(
                                text = if (isTesting) "Sending..." else "Test Alert",
                                color = OmniTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (state.hasConfiguredUrl) {
                            IconButton(
                                onClick = {
                                    urlInput = ""
                                    onClear()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("webhook_clear_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Remove saved webhook URL",
                                    tint = OmniRed,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    if (state.lastStatusMessage != null) {
                        val color = if (state.lastStatusIsError) OmniRed else OmniGreen
                        Surface(
                            color = color.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("webhook_status_banner")
                        ) {
                            Text(
                                text = state.lastStatusMessage,
                                color = OmniTextPrimary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}


