package com.example.omniroute.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.omniroute.data.model.*
import com.example.omniroute.data.repository.OmniRouteRepository
import com.example.omniroute.ui.alerts.WebhookAlertManager
import com.example.omniroute.ui.alerts.WebhookConfigState
import com.example.omniroute.ui.alerts.WebhookDeliveryResult
import com.example.omniroute.ui.alerts.WebhookPlatform
import com.example.omniroute.ui.audio.CircuitBreakerAlertPlayer
import com.example.omniroute.ui.export.SecurityAuditPdfExporter
import com.example.omniroute.ui.theme.OmniAccentTheme
import java.io.OutputStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

enum class NavigationTab(val title: String) {
    DASHBOARD("Dashboard"),
    USAGE("Usage"),
    PROVIDERS("Providers"),
    COMBOS("Combos"),
    PLAYGROUND("Playground"),
    TRAFFIC("Inspector")
}

data class SystemHealthSummary(
    val scorePercent: Int = 100,
    val statusLabel: String = "Optimal",
    val activeCount: Int = 0,
    val closedCount: Int = 0,
    val openCount: Int = 0,
    val halfOpenCount: Int = 0,
    val recentTripCount: Int = 0,
    val providerUptimePercent: Int = 100
)

class OmniRouteViewModel(
    private val repository: OmniRouteRepository,
    private val webhookAlertManager: WebhookAlertManager? = null,
    initialAccentTheme: OmniAccentTheme = OmniAccentTheme.NEON_CYAN,
    initialCircuitAlertSoundEnabled: Boolean = false
) : ViewModel() {

    private val _currentTab = MutableStateFlow(NavigationTab.DASHBOARD)
    val currentTab: StateFlow<NavigationTab> = _currentTab.asStateFlow()

    private val _accentTheme = MutableStateFlow(initialAccentTheme)
    val accentTheme: StateFlow<OmniAccentTheme> = _accentTheme.asStateFlow()

    private val _circuitAlertSoundEnabled = MutableStateFlow(initialCircuitAlertSoundEnabled)
    val circuitAlertSoundEnabled: StateFlow<Boolean> = _circuitAlertSoundEnabled.asStateFlow()

    private val _webhookState = MutableStateFlow(webhookAlertManager?.loadState() ?: WebhookConfigState())
    val webhookState: StateFlow<WebhookConfigState> = _webhookState.asStateFlow()

    private val _isTestingWebhook = MutableStateFlow(false)
    val isTestingWebhook: StateFlow<Boolean> = _isTestingWebhook.asStateFlow()

    private val circuitAlertPlayer = CircuitBreakerAlertPlayer()

    private val _providerSearchQuery = MutableStateFlow("")
    val providerSearchQuery: StateFlow<String> = _providerSearchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<ProviderCategory?>(null)
    val selectedCategory: StateFlow<ProviderCategory?> = _selectedCategory.asStateFlow()

    private val _usageTimeframe = MutableStateFlow(UsageTimeframe.DAYS_30)
    val usageTimeframe: StateFlow<UsageTimeframe> = _usageTimeframe.asStateFlow()

    val syncState = repository.syncState
    val providers = repository.providers
    val combos = repository.combos
    val activeCombo = repository.activeCombo
    val chatMessages = repository.chatMessages
    val telemetryLogs = repository.telemetryLogs
    val freeTierPools = repository.freeTierPools
    val simulate429OnPrimary = repository.simulate429OnPrimary
    val compressionEnabled = repository.compressionEnabled
    val isGenerating = repository.isGenerating

    // Dashboard live telemetry stream pause/resume & refresh interval state
    private val _isWebSocketConnected = MutableStateFlow(true)
    val isWebSocketConnected: StateFlow<Boolean> = _isWebSocketConnected.asStateFlow()

    private val _webSocketLatencyMs = MutableStateFlow(14)
    val webSocketLatencyMs: StateFlow<Int> = _webSocketLatencyMs.asStateFlow()

    private val _livePacketStreamEnabled = MutableStateFlow(true)
    val livePacketStreamEnabled: StateFlow<Boolean> = _livePacketStreamEnabled.asStateFlow()

    private val _telemetryRefreshIntervalSec = MutableStateFlow(3)
    val telemetryRefreshIntervalSec: StateFlow<Int> = _telemetryRefreshIntervalSec.asStateFlow()

    private val _frozenDashboardLogs = MutableStateFlow<List<TelemetryLog>?>(null)
    private val _frozenDashboardProviders = MutableStateFlow<List<Provider>?>(null)
    private val _pendingStreamEventsCount = MutableStateFlow(0)
    val pendingStreamEventsCount: StateFlow<Int> = _pendingStreamEventsCount.asStateFlow()

    private val _lastDashboardRefreshMs = MutableStateFlow(System.currentTimeMillis())
    val lastDashboardRefreshMs: StateFlow<Long> = _lastDashboardRefreshMs.asStateFlow()

    val dashboardTelemetryLogs: StateFlow<List<TelemetryLog>> = combine(
        telemetryLogs,
        _frozenDashboardLogs
    ) { live, frozen ->
        frozen ?: live
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardProviders: StateFlow<List<Provider>> = combine(
        providers,
        _frozenDashboardProviders
    ) { live, frozen ->
        frozen ?: live
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val systemHealth: StateFlow<SystemHealthSummary> = combine(
        dashboardProviders,
        dashboardTelemetryLogs
    ) { provList, logList ->
        computeSystemHealth(provList, logList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SystemHealthSummary())

    val apiUsageSnapshot: StateFlow<ApiUsageSnapshot> = combine(
        dashboardTelemetryLogs,
        dashboardProviders,
        _usageTimeframe
    ) { logs, providerList, timeframe ->
        buildUsageSnapshot(logs, providerList, timeframe)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        buildUsageSnapshot(emptyList(), emptyList(), UsageTimeframe.DAYS_30)
    )

    val filteredProviders = combine(providers, _providerSearchQuery, _selectedCategory) { list, query, category ->
        list.filter { provider ->
            val matchesQuery = query.isBlank() ||
                    provider.name.contains(query, ignoreCase = true) ||
                    provider.models.any { it.name.contains(query, ignoreCase = true) }
            val matchesCategory = category == null || provider.category == category
            matchesQuery && matchesCategory
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // UI Dialog states
    private val _editingProvider = MutableStateFlow<Provider?>(null)
    val editingProvider: StateFlow<Provider?> = _editingProvider.asStateFlow()

    private val _editingRateLimitProvider = MutableStateFlow<Provider?>(null)
    val editingRateLimitProvider: StateFlow<Provider?> = _editingRateLimitProvider.asStateFlow()

    private val _isCreateComboOpen = MutableStateFlow(false)
    val isCreateComboOpen: StateFlow<Boolean> = _isCreateComboOpen.asStateFlow()

    private val _selectedTelemetry = MutableStateFlow<TelemetryLog?>(null)
    val selectedTelemetry: StateFlow<TelemetryLog?> = _selectedTelemetry.asStateFlow()

    private val _promptInput = MutableStateFlow("")
    val promptInput: StateFlow<String> = _promptInput.asStateFlow()

    // Real-time rolling latency sparkline history (last 12 samples per provider)
    private val _providerLatencyHistory = MutableStateFlow<Map<String, List<Int>>>(emptyMap())
    val providerLatencyHistory: StateFlow<Map<String, List<Int>>> = _providerLatencyHistory.asStateFlow()

    // Automated 60-second interval ping checker for active LLM gateways
    private val _autoPingEnabled = MutableStateFlow(true)
    val autoPingEnabled: StateFlow<Boolean> = _autoPingEnabled.asStateFlow()

    private val _autoPingCountdownSec = MutableStateFlow(60)
    val autoPingCountdownSec: StateFlow<Int> = _autoPingCountdownSec.asStateFlow()

    private val _isPingingAll = MutableStateFlow(false)
    val isPingingAll: StateFlow<Boolean> = _isPingingAll.asStateFlow()

    private val _lastAutoPingTimestampMs = MutableStateFlow<Long?>(null)
    val lastAutoPingTimestampMs: StateFlow<Long?> = _lastAutoPingTimestampMs.asStateFlow()

    init {
        viewModelScope.launch {
            var previousCircuitStates: Map<String, CircuitState>? = null
            providers.collect { list ->
                if (list.isEmpty()) return@collect
                val updated = _providerLatencyHistory.value.toMutableMap()
                list.forEach { prov ->
                    val existing = updated[prov.id]
                    if (existing.isNullOrEmpty()) {
                        updated[prov.id] = seedLatencyHistory(prov.id, prov.latencyMs, prov.circuitState)
                    } else if (existing.last() != prov.latencyMs) {
                        updated[prov.id] = (existing + prov.latencyMs.coerceAtLeast(12)).takeLast(12)
                    }
                }
                _providerLatencyHistory.value = updated

                val prior = previousCircuitStates
                if (prior != null) {
                    val newlyTrippedProviders = list.filter { prov ->
                        val prevState = prior[prov.id]
                        prevState != null && prevState != CircuitState.OPEN && prov.circuitState == CircuitState.OPEN
                    }
                    if (newlyTrippedProviders.isNotEmpty() && _circuitAlertSoundEnabled.value) {
                        circuitAlertPlayer.playCircuitTripAlert()
                    }
                    if (newlyTrippedProviders.isNotEmpty() && webhookAlertManager != null) {
                        newlyTrippedProviders.forEach { tripped ->
                            viewModelScope.launch {
                                val res = webhookAlertManager.notifyCircuitOpened(
                                    providerId = tripped.id,
                                    providerName = tripped.name,
                                    latencyMs = tripped.latencyMs
                                )
                                if (res is WebhookDeliveryResult.Failure) {
                                    _webhookState.value = _webhookState.value.copy(
                                        lastStatusMessage = res.message,
                                        lastStatusIsError = true
                                    )
                                }
                            }
                        }
                    }
                }
                previousCircuitStates = list.associate { it.id to it.circuitState }
            }
        }

        // Incorporate latest telemetry log latency samples when new logs arrive
        viewModelScope.launch {
            var initializedLogs = false
            var lastSeenLogId: String? = null
            telemetryLogs.collect { logs ->
                val frozen = _frozenDashboardLogs.value
                if (!_livePacketStreamEnabled.value && frozen != null) {
                    val frozenIds = frozen.mapTo(mutableSetOf()) { it.id }
                    _pendingStreamEventsCount.value = logs.count { it.id !in frozenIds }
                } else {
                    _lastDashboardRefreshMs.value = System.currentTimeMillis()
                    _pendingStreamEventsCount.value = 0
                }

                val newest = logs.firstOrNull() ?: run {
                    initializedLogs = true
                    return@collect
                }
                if (newest.id == lastSeenLogId) return@collect
                val isSubsequentEvent = initializedLogs
                initializedLogs = true
                lastSeenLogId = newest.id

                if (
                    isSubsequentEvent &&
                    _circuitAlertSoundEnabled.value &&
                    newest.circuitBreaker == CircuitState.OPEN &&
                    (newest.statusCode == 429 || newest.fallbackTriggered)
                ) {
                    circuitAlertPlayer.playCircuitTripAlert()
                }

                val matchingProvider = providers.value.firstOrNull { prov ->
                    newest.provider.contains(prov.name.substringBefore(" "), ignoreCase = true) ||
                        newest.provider.contains(prov.id, ignoreCase = true)
                } ?: return@collect
                appendLatencySample(matchingProvider.id, newest.latencyMs)
            }
        }

        // Lightweight in-memory live telemetry ticker respecting pause/resume and interval
        viewModelScope.launch {
            while (isActive) {
                val intervalMs = (_telemetryRefreshIntervalSec.value.coerceIn(3, 30)) * 1000L
                delay(intervalMs)
                if (!_livePacketStreamEnabled.value) continue
                val list = providers.value
                if (list.isNotEmpty()) {
                    val updated = _providerLatencyHistory.value.toMutableMap()
                    list.forEach { prov ->
                        val base = prov.latencyMs.coerceAtLeast(20)
                        val prev = updated[prov.id]?.lastOrNull() ?: base
                        val jitterRange = (base * 0.12f).toInt().coerceIn(5, 38)
                        val driftToBase = ((base - prev) * 0.35f).toInt()
                        val nextSample = if (prov.circuitState == CircuitState.OPEN) {
                            (base.coerceAtLeast(480) + Random.nextInt(40, 190)).coerceIn(500, 1200)
                        } else {
                            (prev + driftToBase + Random.nextInt(-jitterRange, jitterRange + 1))
                                .coerceIn((base * 0.65f).toInt().coerceAtLeast(18), (base * 1.45f).toInt().coerceAtLeast(45))
                        }
                        val history = updated[prov.id]
                            ?: seedLatencyHistory(prov.id, base, prov.circuitState)
                        updated[prov.id] = (history + nextSample).takeLast(12)
                    }
                    _providerLatencyHistory.value = updated
                    _lastDashboardRefreshMs.value = System.currentTimeMillis()
                }
            }
        }

        // Automated 60-second ping health monitor for all active LLM gateway endpoints
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                if (_autoPingEnabled.value && !_isPingingAll.value) {
                    val next = _autoPingCountdownSec.value - 1
                    if (next <= 0) {
                        pingAllActiveProviders()
                    } else {
                        _autoPingCountdownSec.value = next
                    }
                }
            }
        }
    }

    private fun seedLatencyHistory(providerId: String, baselineMs: Int, circuitState: CircuitState): List<Int> {
        val base = if (circuitState == CircuitState.OPEN) baselineMs.coerceAtLeast(520) else baselineMs.coerceAtLeast(22)
        val hashSeed = providerId.hashCode()
        return List(12) { idx ->
            val wave = kotlin.math.sin((idx + (hashSeed and 7)) * 0.78)
            val ripple = kotlin.math.cos((idx * 1.3) + (hashSeed and 3))
            val variance = (base * 0.14).coerceIn(6.0, 42.0)
            (base + (wave * variance) + (ripple * variance * 0.45))
                .toInt()
                .coerceAtLeast(if (circuitState == CircuitState.OPEN) 480 else 18)
        }.dropLast(1) + base
    }

    private fun appendLatencySample(providerId: String, sampleMs: Int) {
        val current = _providerLatencyHistory.value.toMutableMap()
        val prov = providers.value.firstOrNull { it.id == providerId }
        val existing = current[providerId]
            ?: seedLatencyHistory(providerId, prov?.latencyMs ?: sampleMs, prov?.circuitState ?: CircuitState.CLOSED)
        current[providerId] = (existing + sampleMs.coerceAtLeast(12)).takeLast(12)
        _providerLatencyHistory.value = current
    }

    fun setTab(tab: NavigationTab) {
        _currentTab.value = tab
    }

    fun setAccentTheme(theme: OmniAccentTheme) {
        _accentTheme.value = theme
    }

    fun setUsageTimeframe(timeframe: UsageTimeframe) {
        _usageTimeframe.value = timeframe
    }

    fun setProviderSearch(query: String) {
        _providerSearchQuery.value = query
    }

    fun setCategoryFilter(category: ProviderCategory?) {
        _selectedCategory.value = if (_selectedCategory.value == category) null else category
    }

    fun openEditProvider(provider: Provider) {
        _editingProvider.value = provider
    }

    fun closeEditProvider() {
        _editingProvider.value = null
    }

    fun saveProviderKey(providerId: String, key: String) {
        repository.updateProviderApiKey(providerId, key)
        closeEditProvider()
    }

    fun openRateLimitEditor(provider: Provider) {
        _editingRateLimitProvider.value = provider
    }

    fun closeRateLimitEditor() {
        _editingRateLimitProvider.value = null
    }

    fun saveProviderRateLimits(
        providerId: String,
        rpmLimit: Int,
        tpmLimit: Int,
        dailyTokenCap: Int,
        burstThresholdPercent: Int
    ) {
        repository.updateProviderRateLimits(
            providerId = providerId,
            rpmLimit = rpmLimit,
            tpmLimit = tpmLimit,
            dailyTokenCap = dailyTokenCap,
            burstThresholdPercent = burstThresholdPercent
        )
        closeRateLimitEditor()
    }

    fun suggestedUsageCsvFilename(): String {
        val tfSlug = when (_usageTimeframe.value) {
            UsageTimeframe.DAYS_7 -> "7d"
            UsageTimeframe.DAYS_30 -> "30d"
            UsageTimeframe.DAYS_90 -> "90d"
        }
        val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "omniroute-usage-$tfSlug-$dateStamp.csv"
    }

    fun buildUsageCsvContent(): String {
        val snapshot = apiUsageSnapshot.value
        val logs = telemetryLogs.value
        val providerMap = providers.value.associateBy { it.id }
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val exportedAt = isoFormatter.format(Date())

        fun csvCell(value: Any?): String {
            val raw = value?.toString().orEmpty()
            return if (raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')) {
                "\"${raw.replace("\"", "\"\"")}\""
            } else {
                raw
            }
        }

        fun row(vararg cols: Any?): String = cols.joinToString(",") { csvCell(it) }

        val sb = StringBuilder()
        sb.appendLine("# OmniRoute API Usage Telemetry & Cost Analytics Export")
        sb.appendLine(row("Section", "Metric", "Value", "Notes"))
        sb.appendLine(row("Summary", "Exported At (UTC)", exportedAt, "OmniRoute Android"))
        sb.appendLine(row("Summary", "Timeframe", snapshot.timeframe.label, ""))
        sb.appendLine(row("Summary", "Total Tokens Saved", snapshot.totalTokensSaved, "RTK + Caveman compression"))
        sb.appendLine(row("Summary", "Total Routed Requests", snapshot.totalRequests, ""))
        sb.appendLine(row("Summary", "Estimated Cost Saved (USD)", String.format(Locale.US, "%.2f", snapshot.estCostSavedUsd), "Equivalent commercial API spend"))
        sb.appendLine(row("Summary", "Avg Compression (%)", String.format(Locale.US, "%.1f", snapshot.avgCompressionPercent), ""))
        sb.appendLine(row("Summary", "Free-Tier Routed (%)", String.format(Locale.US, "%.1f", snapshot.freeTierRoutedPercent), ""))
        sb.appendLine()

        sb.appendLine("# Provider Cost, Traffic & Rate-Limit Analytics")
        sb.appendLine(
            row(
                "Provider",
                "Code",
                "Requests",
                "Traffic Share (%)",
                "Tokens Processed",
                "Tokens Saved",
                "Efficiency (%)",
                "Avg Latency (ms)",
                "Est Cost Saved (USD)",
                "RPM Limit",
                "TPM Limit",
                "Daily Token Cap",
                "Burst Failover (%)"
            )
        )
        snapshot.providerShares.forEach { share ->
            val cfg = providerMap[share.providerId]
            sb.appendLine(
                row(
                    share.providerName,
                    share.shortCode,
                    share.requests,
                    String.format(Locale.US, "%.1f", share.sharePercent),
                    share.tokensProcessed,
                    share.tokensSaved,
                    share.efficiencyPercent,
                    share.avgLatencyMs,
                    String.format(Locale.US, "%.2f", share.estCostSavedUsd),
                    cfg?.rpmLimit ?: "",
                    cfg?.tpmLimit ?: "",
                    cfg?.dailyTokenCap ?: "",
                    cfg?.burstThresholdPercent ?: ""
                )
            )
        }
        sb.appendLine()

        sb.appendLine("# Period Token Savings Breakdown")
        sb.appendLine(
            row(
                "Period",
                "RTK Saved (%)",
                "Cache Hit (%)",
                "Free Routed (%)",
                "Total Tokens Saved",
                "Total Requests"
            )
        )
        snapshot.barGroups.forEach { grp ->
            sb.appendLine(
                row(
                    grp.label,
                    String.format(Locale.US, "%.1f", grp.rtkSavedPercent),
                    String.format(Locale.US, "%.1f", grp.cacheHitPercent),
                    String.format(Locale.US, "%.1f", grp.freeRoutedPercent),
                    grp.totalTokensSaved,
                    grp.totalRequests
                )
            )
        }
        sb.appendLine()

        sb.appendLine("# Live Telemetry Request Logs")
        sb.appendLine(
            row(
                "Timestamp (UTC)",
                "Endpoint",
                "Provider",
                "Model",
                "Strategy",
                "Status Code",
                "Latency (ms)",
                "Prompt Tokens",
                "Completion Tokens",
                "Saved Tokens",
                "Circuit Breaker",
                "Fallback Triggered",
                "Client Agent"
            )
        )
        logs.forEach { log ->
            sb.appendLine(
                row(
                    isoFormatter.format(Date(log.timestampMs)),
                    log.endpoint,
                    log.provider,
                    log.model,
                    log.strategy,
                    log.statusCode,
                    log.latencyMs,
                    log.promptTokens,
                    log.completionTokens,
                    log.savedTokens,
                    log.circuitBreaker.name,
                    if (log.fallbackTriggered) "YES" else "NO",
                    log.clientAgent
                )
            )
        }
        return sb.toString()
    }

    fun toggleLivePacketStream() {
        val nextEnabled = !_livePacketStreamEnabled.value
        _livePacketStreamEnabled.value = nextEnabled
        if (nextEnabled) {
            _frozenDashboardLogs.value = null
            _frozenDashboardProviders.value = null
            _pendingStreamEventsCount.value = 0
            _lastDashboardRefreshMs.value = System.currentTimeMillis()
        } else {
            _frozenDashboardLogs.value = telemetryLogs.value
            _frozenDashboardProviders.value = providers.value
            _pendingStreamEventsCount.value = 0
        }
    }

    fun cycleTelemetryRefreshInterval() {
        _telemetryRefreshIntervalSec.value = when (_telemetryRefreshIntervalSec.value) {
            3 -> 10
            10 -> 30
            else -> 3
        }
    }

    private fun computeSystemHealth(
        providerList: List<Provider>,
        logs: List<TelemetryLog>
    ): SystemHealthSummary {
        if (providerList.isEmpty()) {
            return SystemHealthSummary()
        }
        val activePool = providerList.filter { it.isConfigured }.ifEmpty { providerList }
        val closedCount = activePool.count { it.circuitState == CircuitState.CLOSED }
        val halfOpenCount = activePool.count { it.circuitState == CircuitState.HALF_OPEN }
        val openCount = activePool.count { it.circuitState == CircuitState.OPEN }

        val uptimePoints = activePool.map { prov ->
            val base = when (prov.circuitState) {
                CircuitState.CLOSED -> 100.0
                CircuitState.HALF_OPEN -> 60.0
                CircuitState.OPEN -> 15.0
            }
            if (prov.circuitState == CircuitState.CLOSED && prov.latencyMs > 500) {
                (base - 15.0).coerceAtLeast(0.0)
            } else {
                base
            }
        }
        val providerUptime = uptimePoints.average()

        val recentLogs = logs.take(20)
        val recentTripCount = recentLogs.count {
            it.circuitBreaker == CircuitState.OPEN || it.statusCode == 429 || it.fallbackTriggered
        }
        val stabilityScore = if (recentLogs.isEmpty()) {
            val openRatio = openCount.toDouble() / activePool.size.coerceAtLeast(1)
            val halfRatio = halfOpenCount.toDouble() / activePool.size.coerceAtLeast(1)
            (100.0 - openRatio * 60.0 - halfRatio * 25.0).coerceIn(0.0, 100.0)
        } else {
            val n = recentLogs.size.toDouble()
            val openLogRatio = recentLogs.count { it.circuitBreaker == CircuitState.OPEN } / n
            val rate429Ratio = recentLogs.count { it.statusCode == 429 || it.fallbackTriggered } / n
            val httpErrRatio = recentLogs.count { it.statusCode >= 400 && it.statusCode != 429 } / n
            (100.0 - openLogRatio * 45.0 - rate429Ratio * 25.0 - httpErrRatio * 30.0).coerceIn(0.0, 100.0)
        }

        val score = ((providerUptime * 0.55) + (stabilityScore * 0.45))
            .toInt()
            .coerceIn(0, 100)
        val label = when {
            score >= 90 -> "Optimal"
            score >= 70 -> "Degraded"
            else -> "Critical"
        }

        return SystemHealthSummary(
            scorePercent = score,
            statusLabel = label,
            activeCount = activePool.size,
            closedCount = closedCount,
            openCount = openCount,
            halfOpenCount = halfOpenCount,
            recentTripCount = recentTripCount,
            providerUptimePercent = providerUptime.toInt().coerceIn(0, 100)
        )
    }

    fun suggestedUsageJsonFilename(): String {
        val tfSlug = when (_usageTimeframe.value) {
            UsageTimeframe.DAYS_7 -> "7d"
            UsageTimeframe.DAYS_30 -> "30d"
            UsageTimeframe.DAYS_90 -> "90d"
        }
        val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "omniroute-usage-backup-$tfSlug-$dateStamp.json"
    }

    fun buildUsageJsonContent(): String {
        val snapshot = apiUsageSnapshot.value
        val logs = telemetryLogs.value
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val sb = StringBuilder()
        sb.appendLine("{")
        sb.appendLine("  \"exportedAtUtc\": \"${isoFormatter.format(Date())}\",")
        sb.appendLine("  \"timeframe\": \"${snapshot.timeframe.name}\",")
        sb.appendLine("  \"summary\": {")
        sb.appendLine("    \"totalTokensSaved\": ${snapshot.totalTokensSaved},")
        sb.appendLine("    \"totalRequests\": ${snapshot.totalRequests},")
        sb.appendLine("    \"estCostSavedUsd\": ${String.format(Locale.US, "%.2f", snapshot.estCostSavedUsd)},")
        sb.appendLine("    \"avgCompressionPercent\": ${snapshot.avgCompressionPercent},")
        sb.appendLine("    \"freeTierRoutedPercent\": ${snapshot.freeTierRoutedPercent}")
        sb.appendLine("  },")
        sb.appendLine("  \"providerShares\": [")
        snapshot.providerShares.forEachIndexed { idx, share ->
            sb.appendLine("    {")
            sb.appendLine("      \"providerId\": \"${share.providerId}\",")
            sb.appendLine("      \"providerName\": \"${share.providerName}\",")
            sb.appendLine("      \"requests\": ${share.requests},")
            sb.appendLine("      \"tokensSaved\": ${share.tokensSaved},")
            sb.appendLine("      \"sharePercent\": ${share.sharePercent},")
            sb.appendLine("      \"avgLatencyMs\": ${share.avgLatencyMs}")
            sb.appendLine("    }${if (idx < snapshot.providerShares.lastIndex) "," else ""}")
        }
        sb.appendLine("  ],")
        sb.appendLine("  \"telemetryLogs\": [")
        logs.forEachIndexed { idx, log ->
            sb.appendLine("    {")
            sb.appendLine("      \"id\": \"${log.id}\",")
            sb.appendLine("      \"provider\": \"${log.provider}\",")
            sb.appendLine("      \"model\": \"${log.model}\",")
            sb.appendLine("      \"statusCode\": ${log.statusCode},")
            sb.appendLine("      \"latencyMs\": ${log.latencyMs},")
            sb.appendLine("      \"savedTokens\": ${log.savedTokens}")
            sb.appendLine("    }${if (idx < logs.lastIndex) "," else ""}")
        }
        sb.appendLine("  ]")
        sb.appendLine("}")
        return sb.toString()
    }

    fun suggestedRawTelemetryCsvFilename(): String {
        val dateStamp = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date())
        return "omniroute-raw-telemetry-$dateStamp.csv"
    }

    fun suggestedInspectorBatchCsvFilename(scopeSlug: String): String {
        val safeScope = scopeSlug.lowercase(Locale.US).replace(Regex("[^a-z0-9_-]"), "-")
        val dateStamp = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date())
        return "omniroute-audit-$safeScope-$dateStamp.csv"
    }

    fun suggestedInspectorBatchJsonFilename(scopeSlug: String): String {
        val safeScope = scopeSlug.lowercase(Locale.US).replace(Regex("[^a-z0-9_-]"), "-")
        val dateStamp = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date())
        return "omniroute-audit-$safeScope-$dateStamp.json"
    }

    fun computeTelemetryAnomalyFlag(log: TelemetryLog): String = when {
        log.circuitBreaker == CircuitState.OPEN -> "CIRCUIT_OPEN"
        log.statusCode == 429 || log.fallbackTriggered -> "FAILOVER_429"
        log.statusCode >= 400 -> "HTTP_ERROR"
        log.latencyMs > 300 -> "HIGH_LATENCY"
        else -> "NOMINAL"
    }

    private fun escapeJsonString(raw: String): String {
        val out = StringBuilder(raw.length + 8)
        for (ch in raw) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20) {
                    out.append(String.format(Locale.US, "\\u%04x", ch.code))
                } else {
                    out.append(ch)
                }
            }
        }
        return out.toString()
    }

    fun buildRawTelemetryCsvContent(): String =
        buildRawTelemetryCsvContentForLogs(telemetryLogs.value)

    fun buildRawTelemetryCsvContentForLogs(targetLogs: List<TelemetryLog>): String {
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        fun csvCell(value: Any?): String {
            val raw = value?.toString().orEmpty()
            return if (raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')) {
                "\"${raw.replace("\"", "\"\"")}\""
            } else {
                raw
            }
        }

        fun row(vararg cols: Any?): String = cols.joinToString(",") { csvCell(it) }

        val sb = StringBuilder()
        sb.appendLine(
            row(
                "id",
                "timestamp_utc",
                "endpoint",
                "provider",
                "model",
                "strategy",
                "status_code",
                "latency_ms",
                "prompt_tokens",
                "completion_tokens",
                "saved_tokens",
                "circuit_breaker",
                "fallback_triggered",
                "anomaly_flag",
                "client_agent"
            )
        )
        targetLogs.forEach { log ->
            sb.appendLine(
                row(
                    log.id,
                    isoFormatter.format(Date(log.timestampMs)),
                    log.endpoint,
                    log.provider,
                    log.model,
                    log.strategy,
                    log.statusCode,
                    log.latencyMs,
                    log.promptTokens,
                    log.completionTokens,
                    log.savedTokens,
                    log.circuitBreaker.name,
                    log.fallbackTriggered,
                    computeTelemetryAnomalyFlag(log),
                    log.clientAgent
                )
            )
        }
        return sb.toString()
    }

    fun buildRawTelemetryJsonContent(
        targetLogs: List<TelemetryLog>,
        filterSummary: String = "all"
    ): String {
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val exportedAt = isoFormatter.format(Date())
        val status200 = targetLogs.count { it.statusCode == 200 }
        val errorOrFailover = targetLogs.count { it.statusCode >= 400 || it.fallbackTriggered }
        val openCircuitCount = targetLogs.count { it.circuitBreaker == CircuitState.OPEN }
        val highLatencyCount = targetLogs.count { it.latencyMs > 300 }
        val avgLatency = if (targetLogs.isNotEmpty()) targetLogs.map { it.latencyMs }.average().toInt() else 0
        val totalPrompt = targetLogs.sumOf { it.promptTokens.toLong() }
        val totalCompletion = targetLogs.sumOf { it.completionTokens.toLong() }
        val totalSaved = targetLogs.sumOf { it.savedTokens.toLong() }
        val providersIncluded = targetLogs.map { it.provider }.distinct().sorted()

        val sb = StringBuilder()
        sb.appendLine("{")
        sb.appendLine("  \"schemaVersion\": \"1.0\",")
        sb.appendLine("  \"exportedAtUtc\": \"${escapeJsonString(exportedAt)}\",")
        sb.appendLine("  \"auditContext\": {")
        sb.appendLine("    \"client\": \"OmniRoute-Android/1.0\",")
        sb.appendLine("    \"filterScope\": \"${escapeJsonString(filterSummary)}\",")
        sb.appendLine("    \"totalRecords\": ${targetLogs.size},")
        sb.appendLine("    \"status200Count\": $status200,")
        sb.appendLine("    \"errorOrFailoverCount\": $errorOrFailover,")
        sb.appendLine("    \"openCircuitEvents\": $openCircuitCount,")
        sb.appendLine("    \"highLatencyEvents\": $highLatencyCount,")
        sb.appendLine("    \"avgLatencyMs\": $avgLatency,")
        sb.appendLine("    \"totalPromptTokens\": $totalPrompt,")
        sb.appendLine("    \"totalCompletionTokens\": $totalCompletion,")
        sb.appendLine("    \"totalSavedTokens\": $totalSaved,")
        sb.append("    \"providersIncluded\": [")
        sb.append(providersIncluded.joinToString(", ") { "\"${escapeJsonString(it)}\"" })
        sb.appendLine("],")
        sb.appendLine("    \"securityNotes\": \"Zero raw API keys or credentials included in export payload.\"")
        sb.appendLine("  },")
        sb.appendLine("  \"records\": [")
        targetLogs.forEachIndexed { idx, log ->
            val anomaly = computeTelemetryAnomalyFlag(log)
            sb.appendLine("    {")
            sb.appendLine("      \"id\": \"${escapeJsonString(log.id)}\",")
            sb.appendLine("      \"timestampUtc\": \"${escapeJsonString(isoFormatter.format(Date(log.timestampMs)))}\",")
            sb.appendLine("      \"endpoint\": \"${escapeJsonString(log.endpoint)}\",")
            sb.appendLine("      \"provider\": \"${escapeJsonString(log.provider)}\",")
            sb.appendLine("      \"model\": \"${escapeJsonString(log.model)}\",")
            sb.appendLine("      \"strategy\": \"${escapeJsonString(log.strategy)}\",")
            sb.appendLine("      \"statusCode\": ${log.statusCode},")
            sb.appendLine("      \"latencyMs\": ${log.latencyMs},")
            sb.appendLine("      \"promptTokens\": ${log.promptTokens},")
            sb.appendLine("      \"completionTokens\": ${log.completionTokens},")
            sb.appendLine("      \"savedTokens\": ${log.savedTokens},")
            sb.appendLine("      \"circuitBreaker\": \"${escapeJsonString(log.circuitBreaker.name)}\",")
            sb.appendLine("      \"fallbackTriggered\": ${log.fallbackTriggered},")
            sb.appendLine("      \"anomalyFlag\": \"${escapeJsonString(anomaly)}\",")
            sb.appendLine("      \"clientAgent\": \"${escapeJsonString(log.clientAgent)}\"")
            sb.appendLine("    }${if (idx < targetLogs.lastIndex) "," else ""}")
        }
        sb.appendLine("  ]")
        sb.appendLine("}")
        return sb.toString()
    }

    fun testProvider(providerId: String) {
        repository.testProviderConnection(providerId)
    }

    fun toggleAutoPing() {
        val next = !_autoPingEnabled.value
        _autoPingEnabled.value = next
        if (next) {
            _autoPingCountdownSec.value = 60
        }
    }

    fun pingAllActiveProviders() {
        if (_isPingingAll.value) return
        viewModelScope.launch {
            _isPingingAll.value = true
            try {
                val all = providers.value
                val targets = all.filter { it.isConfigured }.ifEmpty { all }
                targets.forEach { provider ->
                    repository.testProviderConnection(provider.id)
                    delay(120L)
                }
                _lastAutoPingTimestampMs.value = System.currentTimeMillis()
            } finally {
                _autoPingCountdownSec.value = 60
                _isPingingAll.value = false
            }
        }
    }

    fun setActiveCombo(combo: Combo) {
        repository.setActiveCombo(combo)
    }

    fun openCreateCombo() {
        _isCreateComboOpen.value = true
    }

    fun closeCreateCombo() {
        _isCreateComboOpen.value = false
    }

    fun createCombo(name: String, desc: String, strategy: ComboStrategy, targets: List<ComboTarget>) {
        repository.addCustomCombo(name, desc, strategy, targets)
        closeCreateCombo()
    }

    fun toggleSimulate429() {
        repository.toggleSimulate429()
    }

    fun toggleCompression() {
        repository.setCompressionEnabled(!compressionEnabled.value)
    }

    fun resetCircuitBreakers() {
        repository.resetCircuitBreakers()
    }

    fun toggleCircuitAlertSound() {
        _circuitAlertSoundEnabled.value = !_circuitAlertSoundEnabled.value
    }

    fun previewCircuitAlertSound() {
        circuitAlertPlayer.playCircuitTripAlert(force = true)
    }

    fun saveWebhookConfig(rawUrl: String?, platform: WebhookPlatform, enabled: Boolean) {
        val manager = webhookAlertManager ?: return
        manager.saveConfig(rawUrl, platform, enabled)
            .onSuccess { updated -> _webhookState.value = updated }
            .onFailure { err ->
                _webhookState.value = _webhookState.value.copy(
                    lastStatusMessage = err.message ?: "Unable to save webhook URL.",
                    lastStatusIsError = true
                )
            }
    }

    fun toggleWebhookAlertsEnabled() {
        val manager = webhookAlertManager ?: return
        val current = _webhookState.value
        if (!current.hasConfiguredUrl) {
            _webhookState.value = current.copy(
                lastStatusMessage = "Save a valid Discord or Slack webhook URL first.",
                lastStatusIsError = true
            )
            return
        }
        val next = manager.setEnabled(!current.enabled)
        _webhookState.value = next.copy(
            lastStatusMessage = if (next.enabled) "Webhook trip alerts enabled." else "Webhook trip alerts paused.",
            lastStatusIsError = false
        )
    }

    fun clearWebhookConfig() {
        val manager = webhookAlertManager ?: return
        _webhookState.value = manager.clearConfig()
    }

    fun sendTestWebhookAlert(draftUrl: String? = null, draftPlatform: WebhookPlatform? = null) {
        val manager = webhookAlertManager ?: return
        if (_isTestingWebhook.value) return
        viewModelScope.launch {
            _isTestingWebhook.value = true
            try {
                when (val result = manager.sendTestAlert(draftUrl, draftPlatform)) {
                    is WebhookDeliveryResult.Success -> {
                        _webhookState.value = _webhookState.value.copy(
                            lastStatusMessage = result.message,
                            lastStatusIsError = false
                        )
                    }
                    is WebhookDeliveryResult.Failure -> {
                        _webhookState.value = _webhookState.value.copy(
                            lastStatusMessage = result.message,
                            lastStatusIsError = true
                        )
                    }
                }
            } finally {
                _isTestingWebhook.value = false
            }
        }
    }

    fun suggestedSecurityAuditPdfFilename(): String = SecurityAuditPdfExporter.suggestedFilename()

    fun writeSecurityAuditPdf(outputStream: OutputStream, operatorEmail: String?) {
        SecurityAuditPdfExporter.writeAuditPdf(
            outputStream = outputStream,
            providers = providers.value,
            telemetryLogs = telemetryLogs.value,
            operatorEmail = operatorEmail
        )
    }

    fun setPromptInput(text: String) {
        _promptInput.value = text
    }

    fun sendPrompt() {
        val text = _promptInput.value.trim()
        if (text.isNotBlank() && !isGenerating.value) {
            _promptInput.value = ""
            viewModelScope.launch {
                repository.executeChat(text)
            }
        }
    }

    fun clearChat() {
        repository.clearChat()
    }

    private val _isPruningLogs = MutableStateFlow(false)
    val isPruningLogs: StateFlow<Boolean> = _isPruningLogs.asStateFlow()

    suspend fun countLogsOlderThanDays(days: Int): Result<Int> =
        repository.countLogsOlderThanDays(days)

    fun pruneLogsOlderThanDays(days: Int, onComplete: (Result<Int>) -> Unit) {
        if (_isPruningLogs.value) return
        viewModelScope.launch {
            _isPruningLogs.value = true
            try {
                onComplete(repository.pruneLogsOlderThanDays(days))
            } finally {
                _isPruningLogs.value = false
            }
        }
    }

    fun selectTelemetry(log: TelemetryLog?) {
        _selectedTelemetry.value = log
    }

    fun detachCloudSync() {
        repository.close()
    }

    override fun onCleared() {
        super.onCleared()
        circuitAlertPlayer.release()
        repository.close()
    }

    private fun buildUsageSnapshot(
        logs: List<TelemetryLog>,
        providerList: List<Provider>,
        timeframe: UsageTimeframe
    ): ApiUsageSnapshot {
        val liveSaved = logs.sumOf { it.savedTokens.toLong() }
        val liveRequests = logs.size
        val liveGeminiReqs = logs.count { it.provider.contains("Gemini", ignoreCase = true) }
        val liveMistralReqs = logs.count { it.provider.contains("Mistral", ignoreCase = true) }
        val liveGroqReqs = logs.count { it.provider.contains("Groq", ignoreCase = true) }
        val liveDeepSeekReqs = logs.count { it.provider.contains("DeepSeek", ignoreCase = true) }

        val geminiLatency = providerList.find { it.id == "gemini" }?.latencyMs ?: 178
        val mistralLatency = providerList.find { it.id == "mistral" }?.latencyMs ?: 208
        val groqLatency = providerList.find { it.id == "groq" }?.latencyMs ?: 94
        val deepSeekLatency = providerList.find { it.id == "deepseek" }?.latencyMs ?: 312

        val providerPerformance = buildProviderPerformanceMetrics(logs, providerList)

        return when (timeframe) {
            UsageTimeframe.DAYS_7 -> {
                val baseSaved = 3_420_000L + liveSaved
                val totalReqs = 11_480 + liveRequests
                val gemReqs = 4_120 + liveGeminiReqs
                val misReqs = 3_240 + liveMistralReqs
                val grqReqs = 2_490 + liveGroqReqs
                val dskReqs = 1_630 + liveDeepSeekReqs
                val sumReqs = (gemReqs + misReqs + grqReqs + dskReqs).coerceAtLeast(1).toFloat()

                ApiUsageSnapshot(
                    timeframe = timeframe,
                    totalTokensSaved = baseSaved,
                    totalRequests = totalReqs,
                    estCostSavedUsd = 96.40 + (liveSaved * 0.0000028),
                    avgCompressionPercent = 88.6f,
                    freeTierRoutedPercent = 94.8f,
                    sparklines = listOf(
                        UsageSparklineMetric(
                            id = "rtk_savings",
                            title = "RTK Compression",
                            footerLabel = "Avg Saved / Req",
                            footerValue = "298 tok",
                            deltaText = "3.89%",
                            isPositiveTrend = true,
                            points = listOf(58f, 74f, 62f, 48f, 65f, 88f, 78f, 52f, 70f, 84f, 68f, 92f)
                        ),
                        UsageSparklineMetric(
                            id = "free_share",
                            title = "Free Pool Route",
                            footerLabel = "Zero-Cost Quota",
                            footerValue = "94.8%",
                            deltaText = "1.78%",
                            isPositiveTrend = true,
                            points = listOf(72f, 80f, 68f, 64f, 75f, 70f, 62f, 79f, 91f, 84f, 78f, 89f)
                        ),
                        UsageSparklineMetric(
                            id = "latency",
                            title = "Route Latency",
                            footerLabel = "Median TTFT",
                            footerValue = "138 ms",
                            deltaText = "1.47%",
                            isPositiveTrend = false,
                            points = listOf(64f, 52f, 44f, 60f, 78f, 72f, 86f, 69f, 64f, 74f, 81f, 66f)
                        )
                    ),
                    barGroups = listOf(
                        TokenSavingsBarGroup("Mon–Tue", 84f, 61f, 76f, 940_000L, 3_120),
                        TokenSavingsBarGroup("Wed–Thu", 68f, 82f, 64f, 1_180_000L, 3_890),
                        TokenSavingsBarGroup("Fri–Sun", 79f, 67f, 88f, 1_300_000L + liveSaved, 4_470 + liveRequests)
                    ),
                    providerShares = listOf(
                        ProviderTrafficShare(
                            providerId = "gemini",
                            providerName = "Google Gemini",
                            shortCode = "GEM",
                            requests = gemReqs,
                            tokensProcessed = 1_480_000L,
                            tokensSaved = 1_240_000L,
                            sharePercent = (gemReqs / sumReqs) * 100f,
                            efficiencyPercent = 91,
                            avgLatencyMs = geminiLatency,
                            estCostSavedUsd = 38.20,
                            insightSummary = "Gemini 2.5 Flash absorbed ${(gemReqs * 100 / sumReqs).toInt()}% of traffic on the 60M free pool with 91% compression efficiency and zero 429 dropouts."
                        ),
                        ProviderTrafficShare(
                            providerId = "mistral",
                            providerName = "Mistral AI",
                            shortCode = "MIS",
                            requests = misReqs,
                            tokensProcessed = 1_190_000L,
                            tokensSaved = 995_000L,
                            sharePercent = (misReqs / sumReqs) * 100f,
                            efficiencyPercent = 87,
                            avgLatencyMs = mistralLatency,
                            estCostSavedUsd = 27.90,
                            insightSummary = "Mistral Large 3 serves as the primary 1B-token free tier backbone, handling long-context coding and summarization with steady throughput."
                        ),
                        ProviderTrafficShare(
                            providerId = "groq",
                            providerName = "Groq LPU",
                            shortCode = "GRQ",
                            requests = grqReqs,
                            tokensProcessed = 810_000L,
                            tokensSaved = 690_000L,
                            sharePercent = (grqReqs / sumReqs) * 100f,
                            efficiencyPercent = 69,
                            avgLatencyMs = groqLatency,
                            estCostSavedUsd = 18.40,
                            insightSummary = "Groq LPU delivers ultra-fast sub-100ms burst routing and seamless 429 auto-failover whenever primary free pools hit per-minute RPM caps."
                        ),
                        ProviderTrafficShare(
                            providerId = "deepseek",
                            providerName = "DeepSeek AI",
                            shortCode = "DSK",
                            requests = dskReqs,
                            tokensProcessed = 620_000L,
                            tokensSaved = 495_000L,
                            sharePercent = (dskReqs / sumReqs) * 100f,
                            efficiencyPercent = 76,
                            avgLatencyMs = deepSeekLatency,
                            estCostSavedUsd = 11.90,
                            insightSummary = "DeepSeek R1 handles specialized multi-step reasoning tasks under Auto-Combo 13-factor scoring while RTK trims redundant reasoning context."
                        )
                    ),
                    providerPerformance = providerPerformance,
                    overallSummary = "RTK + Caveman compression saved 3.42M tokens over the last 7 days while 94.8% of traffic stayed inside zero-cost free pools with automatic 429 failover."
                )
            }

            UsageTimeframe.DAYS_30 -> {
                val baseSaved = 14_820_000L + liveSaved
                val totalReqs = 48_920 + liveRequests
                val gemReqs = 17_610 + liveGeminiReqs
                val misReqs = 13_700 + liveMistralReqs
                val grqReqs = 10_270 + liveGroqReqs
                val dskReqs = 7_340 + liveDeepSeekReqs
                val sumReqs = (gemReqs + misReqs + grqReqs + dskReqs).coerceAtLeast(1).toFloat()

                ApiUsageSnapshot(
                    timeframe = timeframe,
                    totalTokensSaved = baseSaved,
                    totalRequests = totalReqs,
                    estCostSavedUsd = 412.60 + (liveSaved * 0.0000028),
                    avgCompressionPercent = 89.3f,
                    freeTierRoutedPercent = 94.2f,
                    sparklines = listOf(
                        UsageSparklineMetric(
                            id = "rtk_savings",
                            title = "RTK Compression",
                            footerLabel = "Avg Saved / Req",
                            footerValue = "303 tok",
                            deltaText = "4.12%",
                            isPositiveTrend = true,
                            points = listOf(45f, 82f, 54f, 40f, 62f, 88f, 70f, 44f, 60f, 85f, 76f, 94f)
                        ),
                        UsageSparklineMetric(
                            id = "free_share",
                            title = "Free Pool Route",
                            footerLabel = "Zero-Cost Quota",
                            footerValue = "94.2%",
                            deltaText = "2.18%",
                            isPositiveTrend = true,
                            points = listOf(66f, 78f, 60f, 52f, 68f, 74f, 58f, 82f, 88f, 79f, 85f, 92f)
                        ),
                        UsageSparklineMetric(
                            id = "latency",
                            title = "Route Latency",
                            footerLabel = "Median TTFT",
                            footerValue = "142 ms",
                            deltaText = "1.84%",
                            isPositiveTrend = false,
                            points = listOf(52f, 48f, 62f, 75f, 68f, 84f, 64f, 56f, 70f, 82f, 74f, 61f)
                        )
                    ),
                    barGroups = listOf(
                        TokenSavingsBarGroup("Oct", 89f, 64f, 79f, 4_540_000L, 14_820),
                        TokenSavingsBarGroup("Nov", 62f, 86f, 69f, 4_960_000L, 16_410),
                        TokenSavingsBarGroup("Dec", 77f, 66f, 88f, 5_320_000L + liveSaved, 17_690 + liveRequests)
                    ),
                    providerShares = listOf(
                        ProviderTrafficShare(
                            providerId = "gemini",
                            providerName = "Google Gemini",
                            shortCode = "GEM",
                            requests = gemReqs,
                            tokensProcessed = 6_210_000L,
                            tokensSaved = 5_340_000L,
                            sharePercent = (gemReqs / sumReqs) * 100f,
                            efficiencyPercent = 89,
                            avgLatencyMs = geminiLatency,
                            estCostSavedUsd = 154.80,
                            insightSummary = "Google Gemini leads monthly volume at 36% traffic share with an 89% token efficiency score across 1M-context prompts and multimodal payloads."
                        ),
                        ProviderTrafficShare(
                            providerId = "mistral",
                            providerName = "Mistral AI",
                            shortCode = "MIS",
                            requests = misReqs,
                            tokensProcessed = 4_920_000L,
                            tokensSaved = 4_180_000L,
                            sharePercent = (misReqs / sumReqs) * 100f,
                            efficiencyPercent = 67,
                            avgLatencyMs = mistralLatency,
                            estCostSavedUsd = 118.40,
                            insightSummary = "Mistral Large 3 carries 28% of monthly requests inside its 1B-token free tier pool, keeping paid commercial fallback near zero."
                        ),
                        ProviderTrafficShare(
                            providerId = "groq",
                            providerName = "Groq LPU",
                            shortCode = "GRQ",
                            requests = grqReqs,
                            tokensProcessed = 3_410_000L,
                            tokensSaved = 2_980_000L,
                            sharePercent = (grqReqs / sumReqs) * 100f,
                            efficiencyPercent = 37,
                            avgLatencyMs = groqLatency,
                            estCostSavedUsd = 82.90,
                            insightSummary = "Groq LPU serves 21% of traffic with 94ms median latency and handles 100% of instant burst failovers during upstream 429 rate-limit windows."
                        ),
                        ProviderTrafficShare(
                            providerId = "deepseek",
                            providerName = "DeepSeek AI",
                            shortCode = "DSK",
                            requests = dskReqs,
                            tokensProcessed = 2_650_000L,
                            tokensSaved = 2_320_000L,
                            sharePercent = (dskReqs / sumReqs) * 100f,
                            efficiencyPercent = 61,
                            avgLatencyMs = deepSeekLatency,
                            estCostSavedUsd = 56.50,
                            insightSummary = "DeepSeek R1 routes 15% of complex architectural and debugging prompts, saving 2.32M tokens through Caveman prompt compression."
                        )
                    ),
                    providerPerformance = providerPerformance,
                    overallSummary = "OmniRoute balanced 48.9K requests across 4 primary free pools with 89.3% RTK token compression, avoiding $412.60 in equivalent commercial API spend."
                )
            }

            UsageTimeframe.DAYS_90 -> {
                val baseSaved = 42_650_000L + liveSaved
                val totalReqs = 138_400 + liveRequests
                val gemReqs = 48_440 + liveGeminiReqs
                val misReqs = 41_520 + liveMistralReqs
                val grqReqs = 29_060 + liveGroqReqs
                val dskReqs = 19_380 + liveDeepSeekReqs
                val sumReqs = (gemReqs + misReqs + grqReqs + dskReqs).coerceAtLeast(1).toFloat()

                ApiUsageSnapshot(
                    timeframe = timeframe,
                    totalTokensSaved = baseSaved,
                    totalRequests = totalReqs,
                    estCostSavedUsd = 1_194.20 + (liveSaved * 0.0000028),
                    avgCompressionPercent = 90.1f,
                    freeTierRoutedPercent = 95.6f,
                    sparklines = listOf(
                        UsageSparklineMetric(
                            id = "rtk_savings",
                            title = "RTK Compression",
                            footerLabel = "Avg Saved / Req",
                            footerValue = "308 tok",
                            deltaText = "6.45%",
                            isPositiveTrend = true,
                            points = listOf(42f, 58f, 64f, 60f, 71f, 76f, 82f, 79f, 86f, 88f, 91f, 95f)
                        ),
                        UsageSparklineMetric(
                            id = "free_share",
                            title = "Free Pool Route",
                            footerLabel = "Zero-Cost Quota",
                            footerValue = "95.6%",
                            deltaText = "3.42%",
                            isPositiveTrend = true,
                            points = listOf(68f, 72f, 70f, 76f, 80f, 78f, 84f, 88f, 86f, 92f, 94f, 96f)
                        ),
                        UsageSparklineMetric(
                            id = "latency",
                            title = "Route Latency",
                            footerLabel = "Median TTFT",
                            footerValue = "146 ms",
                            deltaText = "2.91%",
                            isPositiveTrend = false,
                            points = listOf(84f, 78f, 72f, 76f, 68f, 64f, 70f, 62f, 58f, 60f, 54f, 52f)
                        )
                    ),
                    barGroups = listOf(
                        TokenSavingsBarGroup("Q1 M1", 81f, 62f, 74f, 12_900_000L, 42_100),
                        TokenSavingsBarGroup("Q1 M2", 86f, 74f, 83f, 14_350_000L, 46_800),
                        TokenSavingsBarGroup("Q1 M3", 91f, 79f, 94f, 15_400_000L + liveSaved, 49_500 + liveRequests)
                    ),
                    providerShares = listOf(
                        ProviderTrafficShare(
                            providerId = "gemini",
                            providerName = "Google Gemini",
                            shortCode = "GEM",
                            requests = gemReqs,
                            tokensProcessed = 18_420_000L,
                            tokensSaved = 15_890_000L,
                            sharePercent = (gemReqs / sumReqs) * 100f,
                            efficiencyPercent = 93,
                            avgLatencyMs = geminiLatency,
                            estCostSavedUsd = 442.10,
                            insightSummary = "Quarterly leader with 35% of routed traffic and 93% sustained compression efficiency across high-context developer sessions."
                        ),
                        ProviderTrafficShare(
                            providerId = "mistral",
                            providerName = "Mistral AI",
                            shortCode = "MIS",
                            requests = misReqs,
                            tokensProcessed = 14_980_000L,
                            tokensSaved = 12_740_000L,
                            sharePercent = (misReqs / sumReqs) * 100f,
                            efficiencyPercent = 78,
                            avgLatencyMs = mistralLatency,
                            estCostSavedUsd = 358.50,
                            insightSummary = "Mistral's 1B/mo free pool absorbed 30% of quarterly volume with high reliability and zero billing overhead."
                        ),
                        ProviderTrafficShare(
                            providerId = "groq",
                            providerName = "Groq LPU",
                            shortCode = "GRQ",
                            requests = grqReqs,
                            tokensProcessed = 9_840_000L,
                            tokensSaved = 8_310_000L,
                            sharePercent = (grqReqs / sumReqs) * 100f,
                            efficiencyPercent = 54,
                            avgLatencyMs = groqLatency,
                            estCostSavedUsd = 234.80,
                            insightSummary = "Groq LPU served 21% of quarterly bursts at 380+ tok/s, absorbing all temporary rate-limit spikes cleanly."
                        ),
                        ProviderTrafficShare(
                            providerId = "deepseek",
                            providerName = "DeepSeek AI",
                            shortCode = "DSK",
                            requests = dskReqs,
                            tokensProcessed = 6_910_000L,
                            tokensSaved = 5_710_000L,
                            sharePercent = (dskReqs / sumReqs) * 100f,
                            efficiencyPercent = 72,
                            avgLatencyMs = deepSeekLatency,
                            estCostSavedUsd = 158.80,
                            insightSummary = "DeepSeek R1 handled 14% of deep reasoning queries over the quarter with strong cache reuse and minimal token overhead."
                        )
                    ),
                    providerPerformance = providerPerformance,
                    overallSummary = "Over the last 90 days, OmniRoute compressed 42.65M tokens (90.1% avg) across 138.4K requests—saving an estimated $1,194.20 with 95.6% free-tier routing."
                )
            }
        }
    }

    private fun buildProviderPerformanceMetrics(
        logs: List<TelemetryLog>,
        providerList: List<Provider>
    ): List<ProviderPerformanceMetric> {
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

        val source = providerList.ifEmpty {
            listOf(
                Provider("gemini", "Google Gemini", ProviderCategory.FREE_TIER, "", isConfigured = true, latencyMs = 178),
                Provider("mistral", "Mistral AI", ProviderCategory.FREE_TIER, "", isConfigured = true, latencyMs = 208),
                Provider("groq", "Groq LPU", ProviderCategory.FREE_TIER, "", isConfigured = true, latencyMs = 94),
                Provider("deepseek", "DeepSeek AI", ProviderCategory.OPEN_SOURCE, "", isConfigured = true, latencyMs = 312)
            )
        }

        val activeProviders = source.filter { it.isConfigured }.ifEmpty { source }

        return activeProviders.map { prov ->
            val matchingLogs = logs.filter {
                it.provider.contains(prov.name.substringBefore(" "), ignoreCase = true) ||
                    it.provider.contains(prov.id, ignoreCase = true)
            }
            val avgLatency = if (matchingLogs.isNotEmpty()) {
                matchingLogs.map { it.latencyMs }.average().toInt().coerceAtLeast(20)
            } else {
                prov.latencyMs.coerceAtLeast(20)
            }
            val baseTps = baselineThroughput[prov.id] ?: 125
            val liveTps = if (matchingLogs.isNotEmpty()) {
                val samples = matchingLogs.map { log ->
                    val secs = (log.latencyMs.coerceAtLeast(40)) / 1000.0
                    (log.completionTokens / secs).toInt().coerceIn(45, 520)
                }
                ((samples.average() * 0.65) + (baseTps * 0.35)).toInt()
            } else {
                baseTps
            }

            ProviderPerformanceMetric(
                providerId = prov.id,
                providerName = prov.name,
                shortCode = shortCodes[prov.id] ?: prov.name.take(3).uppercase(Locale.US),
                latencyMs = avgLatency,
                throughputTps = liveTps,
                rpmLimit = prov.rpmLimit,
                tpmLimit = prov.tpmLimit,
                circuitState = prov.circuitState,
                isConfigured = prov.isConfigured
            )
        }
    }
}

