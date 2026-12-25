package com.example.omniroute.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.omniroute.data.model.*
import com.example.omniroute.data.model.CircuitState
import com.example.omniroute.ui.OmniRouteViewModel
import com.example.omniroute.ui.components.AccentThemePickerCard
import com.example.omniroute.ui.components.CircuitBadge
import com.example.omniroute.ui.components.OmniCard
import com.example.omniroute.ui.components.StatItem
import com.example.omniroute.ui.components.rememberAnimatedCountFloat
import com.example.omniroute.ui.components.rememberAnimatedCountInt
import com.example.omniroute.ui.components.rememberAnimatedCountLong
import com.example.omniroute.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Locale

@Composable
fun DashboardScreen(
    viewModel: OmniRouteViewModel,
    onNavigateToPlayground: () -> Unit,
    onNavigateToUsage: () -> Unit = {},
    userEmail: String? = null,
    onSignOut: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeCombo by viewModel.activeCombo.collectAsState()
    val pools by viewModel.freeTierPools.collectAsState()
    val providers by viewModel.providers.collectAsState()
    val simulate429 by viewModel.simulate429OnPrimary.collectAsState()
    val compressionEnabled by viewModel.compressionEnabled.collectAsState()
    val telemetryLogs by viewModel.telemetryLogs.collectAsState()
    val syncState by viewModel.syncState.collectAsState()
    val accentTheme by viewModel.accentTheme.collectAsState()
    val circuitAlertSound by viewModel.circuitAlertSoundEnabled.collectAsState()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pdfStatusMessage by remember { mutableStateOf<String?>(null) }
    var pdfStatusIsError by remember { mutableStateOf(false) }
    var isExportingPdf by remember { mutableStateOf(false) }

    val securityPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isExportingPdf = true
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            viewModel.writeSecurityAuditPdf(out, userEmail)
                        } ?: error("Unable to open output stream for PDF file")
                    }
                }
                isExportingPdf = false
                result.onSuccess {
                    pdfStatusIsError = false
                    pdfStatusMessage = "Security & Vulnerability Audit PDF exported (${providers.size} providers, ${telemetryLogs.size} logs audited)."
                }.onFailure { err ->
                    pdfStatusIsError = true
                    pdfStatusMessage = "PDF export failed: ${err.localizedMessage ?: "unknown error"}"
                }
            }
        }
    }

    val totalSavedTokens = telemetryLogs.sumOf { it.savedTokens }
    val openCircuits = providers.count { it.circuitState == CircuitState.OPEN }
    val totalProviderCount = providers.size.coerceAtLeast(1)
    val healthyProviderCount = (totalProviderCount - openCircuits).coerceAtLeast(0)
    val avgRouteTtftMs = remember(providers) {
        val active = providers.filter { it.isConfigured }.ifEmpty { providers }
        if (active.isEmpty()) 142 else active.map { it.latencyMs }.average().toInt()
    }

    // Smooth numerical count-up animations for Usage summary cards
    val animatedBudgetBillions = rememberAnimatedCountFloat(1.53f, durationMillis = 900)
    val animatedUsedMillions = rememberAnimatedCountFloat(197.8f, durationMillis = 900)
    val animatedMonthlyProgress = rememberAnimatedCountFloat(0.129f, durationMillis = 900)
    val animatedSavedTokens = rememberAnimatedCountLong((totalSavedTokens + 12450).toLong(), durationMillis = 950)
    val animatedCompressionPct = rememberAnimatedCountFloat(89.3f, durationMillis = 850)
    val animatedHealthyCount = rememberAnimatedCountInt(healthyProviderCount, durationMillis = 700)
    val animatedOpenCount = rememberAnimatedCountInt(openCircuits, durationMillis = 700)
    val animatedAvgTtftMs = rememberAnimatedCountInt(avgRouteTtftMs, durationMillis = 850)
    val intFormatter = remember { NumberFormat.getIntegerInstance(Locale.US) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // App Header / Hero
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(OmniGreen)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "GATEWAY OPERATIONAL",
                            color = OmniGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        "OmniRoute Gateway",
                        style = MaterialTheme.typography.headlineLarge,
                        color = OmniTextPrimary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = OmniSurfaceVariant,
                        shape = RoundedCornerShape(20.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, OmniBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CloudDone,
                                contentDescription = "Cloud Sync Status",
                                tint = when (syncState) {
                                    is com.example.omniroute.data.model.CloudSyncState.Synced -> OmniGreen
                                    is com.example.omniroute.data.model.CloudSyncState.Connecting -> OmniCyan
                                    is com.example.omniroute.data.model.CloudSyncState.Error -> OmniYellow
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when (syncState) {
                                    is com.example.omniroute.data.model.CloudSyncState.Synced -> "Cloud Synced"
                                    is com.example.omniroute.data.model.CloudSyncState.Connecting -> "Syncing..."
                                    is com.example.omniroute.data.model.CloudSyncState.Error -> "Offline Cache"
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
                            .testTag("dashboard_sign_out_btn")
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
        }

        // Accent Color Customization Picker
        item {
            AccentThemePickerCard(
                selectedTheme = accentTheme,
                onSelectTheme = { viewModel.setAccentTheme(it) }
            )
        }

        // Latency Threshold Alert Banner
        item {
            LatencyThresholdAlertBanner(
                providers = providers,
                onResetCircuits = { viewModel.resetCircuitBreakers() }
            )
        }

        // Free Tokens Budget Card
        item {
            val accentPrimary = MaterialTheme.colorScheme.primary
            val accentGlow = MaterialTheme.colorScheme.primaryContainer
            OmniCard(
                borderColor = accentPrimary,
                glowColor = accentGlow
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TOTAL FREE POOL BUDGET", color = OmniTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            String.format(Locale.US, "~%.2f Billion", animatedBudgetBillions),
                            color = accentPrimary,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text("Free Tokens / Month (43 Pools / 516 Models)", color = OmniTextSecondary, fontSize = 12.sp)
                    }

                    Surface(
                        color = accentPrimary.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            "Zero Cost",
                            color = accentPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Multi-pool visual progress
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Monthly Usage Aggregation", color = OmniTextSecondary, fontSize = 12.sp)
                        Text(
                            String.format(
                                Locale.US,
                                "%.1fM / 1.53B (%.1f%%)",
                                animatedUsedMillions,
                                animatedMonthlyProgress * 100f
                            ),
                            color = OmniTextPrimary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { animatedMonthlyProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = accentPrimary,
                        trackColor = OmniSurfaceVariant
                    )
                }
            }
        }

        // Live Stats Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatItem(
                    title = "RTK TOKENS SAVED",
                    value = "${intFormatter.format(animatedSavedTokens)} tok",
                    accentColor = OmniGreen,
                    subValue = String.format(Locale.US, "~%.1f%% avg savings", animatedCompressionPct),
                    modifier = Modifier.weight(1f)
                )
                StatItem(
                    title = "CIRCUIT HEALTH",
                    value = if (openCircuits == 0) "$animatedHealthyCount/$totalProviderCount OK" else "$animatedOpenCount TRIPPED",
                    accentColor = if (openCircuits == 0) OmniCyan else OmniRed,
                    subValue = if (openCircuits == 0) "All breakers closed" else "Auto-failover active",
                    modifier = Modifier.weight(1f)
                )
                StatItem(
                    title = "AVG ROUTE TTFT",
                    value = "$animatedAvgTtftMs ms",
                    accentColor = OmniPurple,
                    subValue = "Sub-second stream",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // API Usage Analytics Shortcut Card
        item {
            Surface(
                color = OmniSurface,
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    Brush.horizontalGradient(listOf(OmniMagenta.copy(alpha = 0.6f), OmniCyan.copy(alpha = 0.6f)))
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .clickable { onNavigateToUsage() }
                    .testTag("dashboard_open_usage_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(OmniCyanGlow),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.BarChart,
                                contentDescription = "API Usage Analytics",
                                tint = OmniCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "API Usage & Traffic Analytics",
                                color = OmniTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Open Dashboard analytics, token savings trends & CSV export",
                                color = OmniTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = "Open API Usage",
                        tint = OmniCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Security & Vulnerability Audit PDF Export Card
        item {
            SecurityAuditPdfCard(
                openCircuits = openCircuits,
                anomalyCount = telemetryLogs.count {
                    it.statusCode == 429 || it.statusCode >= 400 || it.fallbackTriggered || it.circuitBreaker == CircuitState.OPEN
                },
                providerCount = providers.size,
                isExporting = isExportingPdf,
                statusMessage = pdfStatusMessage,
                statusIsError = pdfStatusIsError,
                onDismissStatus = { pdfStatusMessage = null },
                onExportPdf = {
                    securityPdfLauncher.launch(viewModel.suggestedSecurityAuditPdfFilename())
                }
            )
        }

        // Resilience & Failover Simulation Control
        item {
            OmniCard(
                borderColor = if (simulate429) OmniRed else OmniBorder
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.ElectricBolt,
                                contentDescription = null,
                                tint = if (simulate429) OmniRed else OmniYellow,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Simulate Upstream 429 Rate Limit",
                                color = OmniTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            if (simulate429)
                                "Primary provider will return 429; OmniRoute will failover in <15ms"
                            else
                                "Test transparent failover to secondary provider without dropping client",
                            color = OmniTextSecondary,
                            fontSize = 12.sp
                        )
                    }

                    Switch(
                        checked = simulate429,
                        onCheckedChange = { viewModel.toggleSimulate429() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = OmniRed,
                            checkedTrackColor = OmniRed.copy(alpha = 0.3f),
                            uncheckedThumbColor = OmniTextMuted,
                            uncheckedTrackColor = OmniSurfaceVariant
                        ),
                        modifier = Modifier.testTag("toggle_simulate_429")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = OmniBorder)
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        val accentColor = MaterialTheme.colorScheme.primary
                        Icon(
                            imageVector = if (circuitAlertSound) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                            contentDescription = "Circuit Trip Audio Alert",
                            tint = if (circuitAlertSound) accentColor else OmniTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "429 Trip Audio Alert",
                                color = OmniTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (circuitAlertSound)
                                    "Chimes when a breaker trips to OPEN"
                                else
                                    "Muted · optional local alert chime",
                                color = OmniTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextButton(
                            onClick = { viewModel.previewCircuitAlertSound() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_test_circuit_alert_sound")
                        ) {
                            Text(
                                text = "Test",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Switch(
                            checked = circuitAlertSound,
                            onCheckedChange = { viewModel.toggleCircuitAlertSound() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OmniBg,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = OmniTextMuted,
                                uncheckedTrackColor = OmniSurfaceVariant
                            ),
                            modifier = Modifier.testTag("toggle_circuit_alert_sound")
                        )
                    }
                }

                if (openCircuits > 0 || simulate429) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { viewModel.resetCircuitBreakers() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OmniGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset All Circuit Breakers to CLOSED")
                    }
                }
            }
        }

        // Active Combo Highlight
        item {
            activeCombo?.let { combo ->
                OmniCard(borderColor = OmniPurple) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ACTIVE ROUTING COMBO", color = OmniPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(combo.name, color = OmniTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(combo.description, color = OmniTextSecondary, fontSize = 12.sp)
                        }

                        Button(
                            onClick = onNavigateToPlayground,
                            colors = ButtonDefaults.buttonColors(containerColor = OmniPurple, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("btn_test_active_combo")
                        ) {
                            Text("Test Chat", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = OmniBorder)
                    Spacer(modifier = Modifier.height(8.dp))

                    Text("Fallback Sequence Chain:", color = OmniTextMuted, fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        combo.targets.forEachIndexed { index, target ->
                            Surface(
                                color = OmniSurfaceVariant,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(6.dp)) {
                                    Text("#${index + 1} ${target.providerName}", color = OmniTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text(target.modelId, color = OmniCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Documented Free Tiers List Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Free Tiers Pool Tracker",
                    style = MaterialTheme.typography.titleMedium,
                    color = OmniTextPrimary
                )
                Text(
                    "Re-audited bi-weekly",
                    color = OmniTextMuted,
                    fontSize = 11.sp
                )
            }
        }

        // Pool Items
        items(pools, key = { it.id }) { pool ->
            val animatedPoolUsage = rememberAnimatedCountFloat(pool.usagePercent, durationMillis = 800)
            Surface(
                color = OmniSurface,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, OmniBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(pool.providerName, color = OmniTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(pool.poolName, color = OmniTextMuted, fontSize = 12.sp)
                        }

                        Surface(
                            color = OmniGreen.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                pool.quotaString,
                                color = OmniGreen,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Reset in: ${pool.resetTimer}", color = OmniTextSecondary, fontSize = 11.sp)
                        Text(
                            "${(animatedPoolUsage * 100).toInt()}% utilized",
                            color = OmniTextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { animatedPoolUsage.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = OmniCyan,
                        trackColor = OmniSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LatencyThresholdAlertBanner(
    providers: List<Provider>,
    onResetCircuits: () -> Unit,
    modifier: Modifier = Modifier
) {
    var thresholdMs by remember { mutableFloatStateOf(500f) }
    val slowProviders = remember(providers, thresholdMs) {
        providers.filter { it.latencyMs > thresholdMs }
    }
    var dismissed by remember { mutableStateOf(false) }

    if (slowProviders.isNotEmpty() && !dismissed) {
        Surface(
            color = OmniYellow.copy(alpha = 0.15f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, OmniYellow.copy(alpha = 0.6f)),
            modifier = modifier
                .fillMaxWidth()
                .testTag("latency_threshold_alert_banner")
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.WarningAmber,
                            contentDescription = "Latency Alert",
                            tint = OmniYellow,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Latency Threshold Alert",
                            color = OmniTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = { dismissed = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Dismiss alert",
                            tint = OmniTextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                val names = slowProviders.joinToString(", ") { "${it.name} (${it.latencyMs}ms)" }
                Text(
                    "Active provider(s) $names exceed the ${thresholdMs.toInt()}ms latency threshold.",
                    color = OmniTextSecondary,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Threshold: ${thresholdMs.toInt()} ms",
                        color = OmniCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = onResetCircuits,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OmniYellow),
                        border = BorderStroke(1.dp, OmniYellow.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                    ) {
                        Text("Auto-Failover Fastlane", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Slider(
                    value = thresholdMs,
                    onValueChange = { thresholdMs = it },
                    valueRange = 200f..1000f,
                    steps = 16,
                    colors = SliderDefaults.colors(
                        thumbColor = OmniYellow,
                        activeTrackColor = OmniYellow,
                        inactiveTrackColor = OmniSurfaceVariant
                    ),
                    modifier = Modifier.testTag("latency_threshold_slider")
                )
            }
        }
    }
}

@Composable
private fun SecurityAuditPdfCard(
    openCircuits: Int,
    anomalyCount: Int,
    providerCount: Int,
    isExporting: Boolean,
    statusMessage: String?,
    statusIsError: Boolean,
    onDismissStatus: () -> Unit,
    onExportPdf: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    OmniCard(borderColor = accent.copy(alpha = 0.45f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = "Security Audit PDF Report",
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Security & Vulnerability Audit PDF",
                        color = OmniTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$providerCount nodes · $openCircuits open · $anomalyCount anomalies · Firestore rules",
                        color = OmniTextMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Button(
                onClick = onExportPdf,
                enabled = !isExporting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent.copy(alpha = 0.18f),
                    contentColor = accent
                ),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("usage_export_security_pdf_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.FileDownload,
                    contentDescription = "Export Security Audit PDF",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isExporting) "Building..." else "Export PDF",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (statusMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            val bannerColor = if (statusIsError) OmniRed else OmniGreen
            Surface(
                color = bannerColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("usage_security_pdf_status_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = statusMessage,
                        color = OmniTextPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismissStatus,
                        modifier = Modifier.testTag("usage_dismiss_pdf_banner_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss PDF export notice",
                            tint = OmniTextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

