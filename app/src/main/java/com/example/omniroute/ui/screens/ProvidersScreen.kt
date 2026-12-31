package com.example.omniroute.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.omniroute.data.model.CircuitState
import com.example.omniroute.data.model.Provider
import com.example.omniroute.data.model.ProviderCategory
import com.example.omniroute.ui.OmniRouteViewModel
import com.example.omniroute.ui.components.CircuitBadge
import com.example.omniroute.ui.components.EditApiKeyDialog
import com.example.omniroute.ui.components.EditRateLimitDialog
import com.example.omniroute.ui.components.ProviderMiniSparklineChart
import com.example.omniroute.ui.security.KeyRotationManager
import com.example.omniroute.ui.security.KeyRotationSchedule
import com.example.omniroute.ui.security.RotationIntervalDays
import com.example.omniroute.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class TokenCheckStatus {
    VERIFIED,
    HIGH_LATENCY,
    CIRCUIT_OPEN,
    NO_MASK
}

private data class TokenCheckResult(
    val status: TokenCheckStatus,
    val latencyMs: Int,
    val maskedHint: String,
    val checkedAtMs: Long
)

@Composable
fun ProvidersScreen(
    viewModel: OmniRouteViewModel,
    modifier: Modifier = Modifier
) {
    val providers by viewModel.filteredProviders.collectAsState()
    val searchQuery by viewModel.providerSearchQuery.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val editingProvider by viewModel.editingProvider.collectAsState()
    val editingRateLimitProvider by viewModel.editingRateLimitProvider.collectAsState()
    val latencyHistoryMap by viewModel.providerLatencyHistory.collectAsState()
    val autoPingEnabled by viewModel.autoPingEnabled.collectAsState()
    val autoPingCountdownSec by viewModel.autoPingCountdownSec.collectAsState()
    val isPingingAll by viewModel.isPingingAll.collectAsState()
    val lastAutoPingTimestampMs by viewModel.lastAutoPingTimestampMs.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rotationManager = remember(context) { KeyRotationManager(context) }
    var rotationSchedules by remember(rotationManager) {
        mutableStateOf(rotationManager.loadAll())
    }
    val latestProviders by rememberUpdatedState(providers)
    var tokenCheckResults by remember { mutableStateOf<Map<String, TokenCheckResult>>(emptyMap()) }
    var isVerifyingTokens by remember { mutableStateOf(false) }
    var verifyProgressText by remember { mutableStateOf<String?>(null) }
    var lastTokenVerifyMs by remember { mutableStateOf<Long?>(null) }

    fun runTokenConnectivityVerification() {
        if (isVerifyingTokens) return
        isVerifyingTokens = true
        val targets = latestProviders.filter { it.isConfigured }.ifEmpty { latestProviders }
        scope.launch {
            val updated = tokenCheckResults.toMutableMap()
            targets.forEachIndexed { index, target ->
                val safeHint = KeyRotationManager.sanitizeMaskedHint(
                    target.keyMask.ifBlank {
                        if (target.isConfigured) "Configured" else "Not configured"
                    }
                )
                verifyProgressText = "Checking ${index + 1}/${targets.size}: ${target.name} ($safeHint)"
                viewModel.testProvider(target.id)
                delay(150L)
                val refreshed = latestProviders.firstOrNull { it.id == target.id } ?: target
                val hasValidMask = refreshed.isConfigured &&
                    refreshed.keyMask.isNotBlank() &&
                    (refreshed.keyMask.contains('•') || refreshed.keyMask.contains('*'))
                val status = when {
                    refreshed.circuitState == CircuitState.OPEN -> TokenCheckStatus.CIRCUIT_OPEN
                    !hasValidMask -> TokenCheckStatus.NO_MASK
                    refreshed.latencyMs > 300 -> TokenCheckStatus.HIGH_LATENCY
                    else -> TokenCheckStatus.VERIFIED
                }
                updated[target.id] = TokenCheckResult(
                    status = status,
                    latencyMs = refreshed.latencyMs,
                    maskedHint = safeHint,
                    checkedAtMs = System.currentTimeMillis()
                )
                tokenCheckResults = updated.toMap()
            }
            lastTokenVerifyMs = System.currentTimeMillis()
            verifyProgressText = null
            isVerifyingTokens = false
        }
    }

    val activeEndpointCount = remember(providers) {
        val configured = providers.count { it.isConfigured }
        if (configured > 0) configured else providers.size
    }

    editingProvider?.let { provider ->
        EditApiKeyDialog(
            provider = provider,
            onDismiss = { viewModel.closeEditProvider() },
            onSave = { key -> viewModel.saveProviderKey(provider.id, key) }
        )
    }

    editingRateLimitProvider?.let { provider ->
        EditRateLimitDialog(
            provider = provider,
            onDismiss = { viewModel.closeRateLimitEditor() },
            onSave = { rpm, tpm, dailyCap, burstPct ->
                viewModel.saveProviderRateLimits(provider.id, rpm, tpm, dailyCap, burstPct)
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Title & Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Provider Catalog", style = MaterialTheme.typography.headlineLarge, color = OmniTextPrimary)
                Text("291 AI providers supported with unified interface", color = OmniTextSecondary, fontSize = 13.sp)
            }
            Surface(
                color = OmniCyan.copy(alpha = 0.15f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    "${providers.size} Shown",
                    color = OmniCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Automated 60-Second Ping Health Monitor Bar
        AutoPingMonitorBar(
            enabled = autoPingEnabled,
            countdownSec = autoPingCountdownSec,
            isPingingAll = isPingingAll,
            activeCount = activeEndpointCount,
            lastCheckedMs = lastAutoPingTimestampMs,
            onToggleEnabled = { viewModel.toggleAutoPing() },
            onPingAllNow = { viewModel.pingAllActiveProviders() }
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Automated Gateway Token Connectivity Verification (masked hints only)
        TokenConnectivityVerifyBar(
            isVerifying = isVerifyingTokens,
            progressText = verifyProgressText,
            results = tokenCheckResults,
            targetCount = activeEndpointCount,
            lastVerifiedMs = lastTokenVerifyMs,
            onVerifyTokens = { runTokenConnectivityVerification() }
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { viewModel.setProviderSearch(it) },
            placeholder = { Text("Search providers or models (e.g. Gemini, Groq, Llama)...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = OmniTextMuted) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.setProviderSearch("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = OmniTextMuted)
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = OmniTextPrimary,
                unfocusedTextColor = OmniTextPrimary,
                focusedBorderColor = OmniCyan,
                unfocusedBorderColor = OmniBorder,
                focusedContainerColor = OmniSurface,
                unfocusedContainerColor = OmniSurface
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_providers_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Category Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { viewModel.setCategoryFilter(null) },
                label = { Text("All (291)") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = OmniCyan,
                    selectedLabelColor = OmniBg,
                    containerColor = OmniSurfaceVariant,
                    labelColor = OmniTextSecondary
                )
            )
            ProviderCategory.values().forEach { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { viewModel.setCategoryFilter(category) },
                    label = { Text(category.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OmniCyan,
                        selectedLabelColor = OmniBg,
                        containerColor = OmniSurfaceVariant,
                        labelColor = OmniTextSecondary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Provider List
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(providers, key = { it.id }) { provider ->
                val history = latencyHistoryMap[provider.id]
                    ?: listOf(provider.latencyMs, provider.latencyMs)
                val maskedHint = remember(provider.keyMask, provider.isConfigured) {
                    KeyRotationManager.sanitizeMaskedHint(
                        provider.keyMask.ifBlank {
                            if (provider.isConfigured) "Configured" else "Not configured"
                        }
                    )
                }
                ProviderItemCard(
                    provider = provider,
                    latencyHistory = history,
                    rotationSchedule = rotationSchedules[provider.id],
                    tokenCheckResult = tokenCheckResults[provider.id],
                    displayMaskedHint = maskedHint,
                    onToggleRotationEnabled = { nextEnabled ->
                        rotationSchedules = rotationManager.setEnabled(
                            providerId = provider.id,
                            enabled = nextEnabled,
                            currentMaskedHint = maskedHint
                        )
                    },
                    onSelectRotationInterval = { days ->
                        rotationSchedules = rotationManager.setIntervalDays(
                            providerId = provider.id,
                            days = days,
                            currentMaskedHint = maskedHint
                        )
                    },
                    onMarkKeyRotated = {
                        rotationSchedules = rotationManager.markRotated(
                            providerId = provider.id,
                            currentMaskedHint = maskedHint
                        )
                    },
                    onEditKey = { viewModel.openEditProvider(provider) },
                    onEditRateLimits = { viewModel.openRateLimitEditor(provider) },
                    onTestPing = { viewModel.testProvider(provider.id) }
                )
            }
        }
    }
}

@Composable
private fun ProviderItemCard(
    provider: Provider,
    latencyHistory: List<Int>,
    rotationSchedule: KeyRotationSchedule?,
    tokenCheckResult: TokenCheckResult?,
    displayMaskedHint: String,
    onToggleRotationEnabled: (Boolean) -> Unit,
    onSelectRotationInterval: (Int) -> Unit,
    onMarkKeyRotated: () -> Unit,
    onEditKey: () -> Unit,
    onEditRateLimits: () -> Unit,
    onTestPing: () -> Unit
) {
    Surface(
        color = OmniSurface,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (provider.circuitState == CircuitState.OPEN) OmniRed.copy(alpha = 0.5f) else OmniBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Top Row: Name, Category, Circuit State
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(provider.name, color = OmniTextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(provider.category.label, color = OmniCyan, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }

                CircuitBadge(state = provider.circuitState)
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(provider.description, color = OmniTextSecondary, fontSize = 12.sp)

            Spacer(modifier = Modifier.height(10.dp))

            // Metadata row: Latency, Quota
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Speed,
                            contentDescription = null,
                            tint = if (provider.latencyMs < 120) OmniGreen else if (provider.latencyMs < 250) OmniCyan else OmniYellow,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "${provider.latencyMs} ms",
                            color = OmniTextPrimary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    tokenCheckResult?.let { check ->
                        val (label, tint) = when (check.status) {
                            TokenCheckStatus.VERIFIED -> "TOKEN OK · ${check.latencyMs}ms" to OmniGreen
                            TokenCheckStatus.HIGH_LATENCY -> "SLOW · ${check.latencyMs}ms" to OmniYellow
                            TokenCheckStatus.CIRCUIT_OPEN -> "CIRCUIT OPEN" to OmniRed
                            TokenCheckStatus.NO_MASK -> "NO MASK" to OmniTextMuted
                        }
                        Surface(
                            color = tint.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("provider_token_status_${provider.id}")
                        ) {
                            Text(
                                text = label,
                                color = tint,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Surface(
                    color = OmniSurfaceVariant,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        provider.freeTokensQuota,
                        color = OmniTextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Real-Time Historical Latency Trend Sparkline
            val sparklineSamples = remember(latencyHistory, provider.latencyMs) {
                if (latencyHistory.size >= 2) latencyHistory else listOf(provider.latencyMs, provider.latencyMs)
            }
            val latestMs = sparklineSamples.last()
            val prevMs = sparklineSamples.getOrElse(sparklineSamples.lastIndex - 1) { latestMs }
            val deltaMs = latestMs - prevMs
            val minMs = sparklineSamples.minOrNull() ?: latestMs
            val avgMs = sparklineSamples.average().toInt()
            val maxMs = sparklineSamples.maxOrNull() ?: latestMs
            val trendColor = when {
                provider.circuitState == CircuitState.OPEN || latestMs >= 500 -> OmniRed
                latestMs >= 250 -> OmniYellow
                latestMs < 120 -> OmniGreen
                else -> OmniCyan
            }
            val deltaColor = if (deltaMs <= 0) OmniGreen else if (deltaMs > 25) OmniRed else OmniYellow

            Surface(
                color = OmniCardDeep,
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    trendColor.copy(alpha = if (provider.circuitState == CircuitState.OPEN) 0.5f else 0.28f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_sparkline_card_${provider.id}")
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(trendColor)
                            )
                            Text(
                                text = if (provider.circuitState == CircuitState.OPEN) "CIRCUIT SPIKE" else "LIVE LATENCY TREND",
                                color = trendColor,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "min ${minMs} · avg ${avgMs} · pk ${maxMs}ms",
                                color = OmniTextMuted,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Surface(
                                color = deltaColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = if (deltaMs <= 0) "${deltaMs}ms" else "+${deltaMs}ms",
                                    color = deltaColor,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    ProviderMiniSparklineChart(
                        samples = sparklineSamples,
                        lineColor = trendColor,
                        accessibilityLabel = "${provider.name} live latency sparkline, latest ${latestMs}ms, average ${avgMs}ms",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .testTag("provider_sparkline_${provider.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Models Preview Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                provider.models.forEach { model ->
                    Surface(
                        color = OmniSurfaceElevated,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            model.name,
                            color = OmniTextPrimary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Rate-Limiting Threshold Summary Strip
            Surface(
                color = OmniCardDeep,
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, OmniBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = "Rate Limits",
                        tint = OmniCyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        "${formatRateCompact(provider.rpmLimit)} RPM",
                        color = OmniTextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("·", color = OmniTextMuted, fontSize = 11.sp)
                    Text(
                        "${formatRateCompact(provider.tpmLimit)} TPM",
                        color = OmniTextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("·", color = OmniTextMuted, fontSize = 11.sp)
                    Text(
                        "${formatRateCompact(provider.dailyTokenCap)}/day",
                        color = OmniTextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text("·", color = OmniTextMuted, fontSize = 11.sp)
                    Text(
                        "Failover @ ${provider.burstThresholdPercent}%",
                        color = OmniYellow,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Automated API Key Rotation Schedule (local metadata + masked hint only)
            KeyRotationScheduleStrip(
                providerId = provider.id,
                schedule = rotationSchedule,
                displayMaskedHint = displayMaskedHint,
                onToggleEnabled = onToggleRotationEnabled,
                onSelectInterval = onSelectRotationInterval,
                onMarkRotated = onMarkKeyRotated
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = OmniBorder)
            Spacer(modifier = Modifier.height(8.dp))

            // Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onEditRateLimits,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = OmniPurple),
                    border = androidx.compose.foundation.BorderStroke(1.dp, OmniPurple.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("rate_limit_provider_${provider.id}")
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Rate Limits", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = onTestPing,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = OmniCyan),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("ping_provider_${provider.id}")
                ) {
                    Icon(Icons.Default.NetworkPing, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ping", fontSize = 12.sp)
                }

                Button(
                    onClick = onEditKey,
                    colors = ButtonDefaults.buttonColors(containerColor = OmniSurfaceVariant, contentColor = OmniTextPrimary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("config_key_${provider.id}")
                ) {
                    Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(14.dp), tint = OmniCyan)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (provider.isConfigured) "Manage Key" else "Set Key", fontSize = 12.sp)
                }
            }
        }
    }
}

private fun formatRateCompact(value: Int): String = when {
    value >= 1_000_000_000 -> String.format(Locale.US, "%.1fB", value / 1_000_000_000.0)
    value >= 1_000_000 -> {
        val m = value / 1_000_000.0
        if (value % 1_000_000 == 0) "${value / 1_000_000}M" else String.format(Locale.US, "%.1fM", m)
    }
    value >= 1_000 -> {
        val k = value / 1_000.0
        if (value % 1_000 == 0) "${value / 1_000}K" else String.format(Locale.US, "%.1fK", k)
    }
    else -> value.toString()
}

@Composable
private fun KeyRotationScheduleStrip(
    providerId: String,
    schedule: KeyRotationSchedule?,
    displayMaskedHint: String,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectInterval: (Int) -> Unit,
    onMarkRotated: () -> Unit
) {
    val isEnabled = schedule?.enabled == true
    val selectedDays = KeyRotationManager.sanitizeInterval(schedule?.intervalDays ?: 90)
    val status = remember(schedule) { KeyRotationManager.computeStatus(schedule) }
    val statusColor = when {
        status.isDue -> OmniRed
        status.isDueSoon -> OmniYellow
        isEnabled -> OmniGreen
        else -> OmniTextMuted
    }
    val lastRotatedText = remember(schedule?.lastRotatedAtMs) {
        val ts = schedule?.lastRotatedAtMs ?: 0L
        if (ts <= 0L) {
            "Never recorded"
        } else {
            SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(ts))
        }
    }
    val hintToShow = KeyRotationManager.sanitizeMaskedHint(
        schedule?.maskedHint?.takeIf { it.isNotBlank() && it != "No key mask" } ?: displayMaskedHint
    )

    Surface(
        color = OmniCardDeep,
        shape = RoundedCornerShape(10.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = when {
                status.isDue -> OmniRed.copy(alpha = 0.55f)
                status.isDueSoon -> OmniYellow.copy(alpha = 0.5f)
                isEnabled -> OmniGreen.copy(alpha = 0.28f)
                else -> OmniBorder.copy(alpha = 0.7f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("key_rotation_card_$providerId")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Autorenew,
                        contentDescription = "API key rotation schedule",
                        tint = statusColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Key Rotation",
                                color = OmniTextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            status.badgeLabel?.let { badge ->
                                Surface(
                                    color = statusColor.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = badge,
                                        color = statusColor,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.4.sp,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${status.countdownLabel} · $hintToShow",
                            color = if (status.isDue || status.isDueSoon) statusColor else OmniTextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Switch(
                    checked = isEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OmniBg,
                        checkedTrackColor = OmniGreen,
                        uncheckedThumbColor = OmniTextSecondary,
                        uncheckedTrackColor = OmniSurfaceVariant
                    ),
                    modifier = Modifier.testTag("key_rotation_toggle_$providerId")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RotationIntervalDays.entries.forEach { option ->
                    val selected = selectedDays == option.days && isEnabled
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectInterval(option.days) },
                        label = {
                            Text(
                                text = option.label,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OmniCyan.copy(alpha = 0.2f),
                            selectedLabelColor = OmniCyan,
                            containerColor = OmniSurface,
                            labelColor = OmniTextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = OmniBorder,
                            selectedBorderColor = OmniCyan.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("key_rotation_${option.days}d_$providerId")
                    )
                }

                OutlinedButton(
                    onClick = onMarkRotated,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = OmniGreen),
                    border = androidx.compose.foundation.BorderStroke(1.dp, OmniGreen.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("key_rotation_mark_rotated_$providerId")
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Mark Rotated", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            Text(
                text = "Last rotated: $lastRotatedText · local metadata only (no raw secrets)",
                color = OmniTextMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun AutoPingMonitorBar(
    enabled: Boolean,
    countdownSec: Int,
    isPingingAll: Boolean,
    activeCount: Int,
    lastCheckedMs: Long?,
    onToggleEnabled: () -> Unit,
    onPingAllNow: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val statusColor = when {
        isPingingAll -> accent
        enabled -> OmniGreen
        else -> OmniTextMuted
    }
    val lastCheckedText = remember(lastCheckedMs) {
        if (lastCheckedMs == null) {
            "Pending"
        } else {
            SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(lastCheckedMs))
        }
    }

    Surface(
        color = OmniCardDeep,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = statusColor.copy(alpha = if (enabled || isPingingAll) 0.4f else 0.25f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("providers_auto_ping_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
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
                            .background(statusColor)
                    )
                    Column {
                        Text(
                            text = if (isPingingAll) "Pinging Active Gateways..." else "Auto-Ping Monitor · 60s",
                            color = OmniTextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (enabled) {
                                "Next ping in ${countdownSec}s · $activeCount active · Last $lastCheckedText"
                            } else {
                                "Paused · $activeCount active · Last $lastCheckedText"
                            },
                            color = OmniTextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Switch(
                    checked = enabled,
                    onCheckedChange = { onToggleEnabled() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OmniBg,
                        checkedTrackColor = accent,
                        uncheckedThumbColor = OmniTextSecondary,
                        uncheckedTrackColor = OmniSurfaceVariant
                    ),
                    modifier = Modifier.testTag("providers_auto_ping_toggle")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LinearProgressIndicator(
                    progress = {
                        if (isPingingAll) 1f else if (enabled) ((60 - countdownSec) / 60f).coerceIn(0f, 1f) else 0f
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = statusColor,
                    trackColor = OmniSurfaceVariant
                )
                Spacer(modifier = Modifier.width(12.dp))
                OutlinedButton(
                    onClick = onPingAllNow,
                    enabled = !isPingingAll,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (!isPingingAll) accent.copy(alpha = 0.55f) else OmniBorder
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("providers_ping_now_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.NetworkPing,
                        contentDescription = "Ping all active providers now",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isPingingAll) "Pinging..." else "Ping Now",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun TokenConnectivityVerifyBar(
    isVerifying: Boolean,
    progressText: String?,
    results: Map<String, TokenCheckResult>,
    targetCount: Int,
    lastVerifiedMs: Long?,
    onVerifyTokens: () -> Unit
) {
    val verifiedCount = remember(results) { results.values.count { it.status == TokenCheckStatus.VERIFIED } }
    val warnCount = remember(results) {
        results.values.count { it.status == TokenCheckStatus.HIGH_LATENCY || it.status == TokenCheckStatus.CIRCUIT_OPEN }
    }
    val noMaskCount = remember(results) { results.values.count { it.status == TokenCheckStatus.NO_MASK } }
    val lastTimeLabel = remember(lastVerifiedMs) {
        if (lastVerifiedMs == null) "Not run"
        else SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(lastVerifiedMs))
    }
    val borderColor = when {
        isVerifying -> OmniPurple.copy(alpha = 0.6f)
        warnCount > 0 -> OmniYellow.copy(alpha = 0.45f)
        verifiedCount > 0 -> OmniGreen.copy(alpha = 0.42f)
        else -> OmniBorder
    }

    Surface(
        color = OmniCardDeep,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("providers_token_verify_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = "Gateway token connectivity verifier",
                        tint = if (isVerifying) OmniPurple else if (warnCount > 0) OmniYellow else OmniGreen,
                        modifier = Modifier.size(17.dp)
                    )
                    Column {
                        Text(
                            text = if (isVerifying) "Verifying Gateway Tokens..." else "Token Connectivity Check",
                            color = OmniTextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = progressText
                                ?: if (results.isEmpty()) {
                                    "$targetCount endpoints ready · masked hints only (raw secrets never read)"
                                } else {
                                    "$verifiedCount ok · $warnCount alert · $noMaskCount no mask · Last $lastTimeLabel"
                                },
                            color = OmniTextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                OutlinedButton(
                    onClick = onVerifyTokens,
                    enabled = !isVerifying,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = OmniPurple,
                        disabledContentColor = OmniTextMuted
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (!isVerifying) OmniPurple.copy(alpha = 0.6f) else OmniBorder
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("providers_verify_tokens_btn")
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = OmniPurple
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.WifiTethering,
                            contentDescription = "Run automated token connectivity check",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isVerifying) "Checking..." else "Verify Tokens",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
