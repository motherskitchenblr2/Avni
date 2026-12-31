package com.example.omniroute.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import com.example.omniroute.data.model.TelemetryLog
import com.example.omniroute.ui.OmniRouteViewModel
import com.example.omniroute.ui.components.TelemetryDetailDialog
import com.example.omniroute.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class InspectorAuditFilter(val label: String, val slug: String) {
    ALL("All", "all"),
    SECURITY_AUDIT("Security Audit", "security-audit"),
    FAILOVER("Failovers", "failovers"),
    ERRORS("4xx/5xx", "errors"),
    HIGH_LATENCY(">300ms", "high-latency"),
    CIRCUIT_OPEN("Circuit Open", "circuit-open")
}

private fun TelemetryLog.isSecurityAuditEvent(viewModel: OmniRouteViewModel): Boolean {
    return statusCode == 401 ||
        statusCode == 403 ||
        statusCode == 429 ||
        circuitBreaker == CircuitState.OPEN ||
        fallbackTriggered ||
        viewModel.computeTelemetryAnomalyFlag(this) != "NOMINAL"
}

private enum class InspectorStatusTab(val label: String, val slug: String) {
    ALL("All", "all"),
    OK_200("200 OK", "200-ok"),
    RATE_429("429 Rate Limited", "429-rate-limited"),
    ERRORS("Errors", "errors")
}

private fun TelemetryLog.matchesStatusTab(tab: InspectorStatusTab): Boolean = when (tab) {
    InspectorStatusTab.ALL -> true
    InspectorStatusTab.OK_200 -> statusCode == 200 && !fallbackTriggered
    InspectorStatusTab.RATE_429 -> statusCode == 429 || fallbackTriggered
    InspectorStatusTab.ERRORS -> statusCode >= 400
}

@Composable
fun TrafficScreen(
    viewModel: OmniRouteViewModel,
    modifier: Modifier = Modifier
) {
    val logs by viewModel.telemetryLogs.collectAsState()
    val selectedLog by viewModel.selectedTelemetry.collectAsState()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportStatusMessage by remember { mutableStateOf<String?>(null) }
    var exportStatusIsError by remember { mutableStateOf(false) }

    var activeFilter by remember { mutableStateOf(InspectorAuditFilter.ALL) }
    var activeStatusTab by remember { mutableStateOf(InspectorStatusTab.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var batchSelectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val isPruningLogs by viewModel.isPruningLogs.collectAsState()
    var retentionDays by remember { mutableIntStateOf(30) }
    var showPruneDialog by remember { mutableStateOf(false) }
    var isCountingPrune by remember { mutableStateOf(false) }
    var prunePreviewCount by remember { mutableIntStateOf(0) }
    var pruneLocalPreviewCount by remember { mutableIntStateOf(0) }
    var pruneCountError by remember { mutableStateOf<String?>(null) }

    fun openRetentionPreview(days: Int) {
        retentionDays = days
        val cutoffMs = System.currentTimeMillis() - days * 86_400_000L
        pruneLocalPreviewCount = logs.count { it.timestampMs < cutoffMs }
        prunePreviewCount = pruneLocalPreviewCount
        pruneCountError = null
        isCountingPrune = true
        showPruneDialog = true
        scope.launch {
            viewModel.countLogsOlderThanDays(days)
                .onSuccess { count ->
                    prunePreviewCount = count
                    pruneCountError = null
                }
                .onFailure { err ->
                    pruneCountError = "Showing local estimate (${err.localizedMessage ?: "cloud check unavailable"})."
                }
            isCountingPrune = false
        }
    }

    val scopeAndSearchLogs = remember(logs, activeFilter, searchQuery) {
        val trimmedQuery = searchQuery.trim()
        logs.filter { log ->
            val matchesScope = when (activeFilter) {
                InspectorAuditFilter.ALL -> true
                InspectorAuditFilter.SECURITY_AUDIT -> log.isSecurityAuditEvent(viewModel)
                InspectorAuditFilter.FAILOVER -> log.fallbackTriggered || log.statusCode == 429
                InspectorAuditFilter.ERRORS -> log.statusCode >= 400
                InspectorAuditFilter.HIGH_LATENCY -> log.latencyMs > 300
                InspectorAuditFilter.CIRCUIT_OPEN -> log.circuitBreaker == CircuitState.OPEN
            }
            val matchesSearch = trimmedQuery.isEmpty() ||
                log.statusCode.toString().contains(trimmedQuery) ||
                log.provider.contains(trimmedQuery, ignoreCase = true)
            matchesScope && matchesSearch
        }
    }

    val statusTabCounts = remember(scopeAndSearchLogs) {
        InspectorStatusTab.entries.associateWith { tab ->
            scopeAndSearchLogs.count { it.matchesStatusTab(tab) }
        }
    }

    val filteredLogs = remember(scopeAndSearchLogs, activeStatusTab) {
        scopeAndSearchLogs.filter { it.matchesStatusTab(activeStatusTab) }
    }

    // Keep selection valid if logs are deleted or filtered out
    val validSelectedIds = remember(selectedIds, filteredLogs) {
        val visibleIds = filteredLogs.mapTo(mutableSetOf()) { it.id }
        selectedIds.intersect(visibleIds)
    }

    val exportTargetLogs = remember(filteredLogs, validSelectedIds, batchSelectMode) {
        if (batchSelectMode && validSelectedIds.isNotEmpty()) {
            filteredLogs.filter { it.id in validSelectedIds }
        } else {
            filteredLogs
        }
    }

    val anomalyCount = remember(exportTargetLogs) {
        exportTargetLogs.count {
            it.circuitBreaker == CircuitState.OPEN || it.fallbackTriggered || it.statusCode >= 400 || it.latencyMs > 300
        }
    }
    val failoverCount = remember(exportTargetLogs) {
        exportTargetLogs.count { it.fallbackTriggered || it.statusCode == 429 }
    }

    val exportScopeLabel = remember(activeFilter, activeStatusTab, validSelectedIds, batchSelectMode) {
        when {
            batchSelectMode && validSelectedIds.isNotEmpty() -> "selected-${validSelectedIds.size}"
            activeStatusTab != InspectorStatusTab.ALL && activeFilter != InspectorAuditFilter.ALL ->
                "${activeFilter.slug}-${activeStatusTab.slug}"
            activeStatusTab != InspectorStatusTab.ALL -> activeStatusTab.slug
            else -> activeFilter.slug
        }
    }

    val complianceExportLogs = remember(logs, searchQuery) {
        val trimmedQuery = searchQuery.trim()
        logs.filter { log ->
            log.isSecurityAuditEvent(viewModel) && (
                trimmedQuery.isEmpty() ||
                    log.statusCode.toString().contains(trimmedQuery) ||
                    log.provider.contains(trimmedQuery, ignoreCase = true)
            )
        }
    }

    val pendingExportLogs by rememberUpdatedState(exportTargetLogs)
    val pendingComplianceLogs by rememberUpdatedState(complianceExportLogs)
    val pendingScopeLabel by rememberUpdatedState(exportScopeLabel)

    val rawCsvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val batch = pendingExportLogs
            val scopeText = pendingScopeLabel
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val csv = viewModel.buildRawTelemetryCsvContentForLogs(batch)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csv.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: error("Unable to open output stream for selected file")
                    }
                }
                result.onSuccess {
                    exportStatusIsError = false
                    exportStatusMessage = "Batch CSV exported: ${batch.size} logs ($scopeText) with anomaly flags."
                }.onFailure { err ->
                    exportStatusIsError = true
                    exportStatusMessage = "Batch CSV export failed: ${err.localizedMessage ?: "unknown error"}"
                }
            }
        }
    }

    val rawJsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val batch = pendingExportLogs
            val scopeText = pendingScopeLabel
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = viewModel.buildRawTelemetryJsonContent(
                            targetLogs = batch,
                            filterSummary = scopeText
                        )
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: error("Unable to open output stream for selected file")
                    }
                }
                result.onSuccess {
                    exportStatusIsError = false
                    exportStatusMessage = "Batch JSON audit exported: ${batch.size} logs ($scopeText) with security metadata."
                }.onFailure { err ->
                    exportStatusIsError = true
                    exportStatusMessage = "Batch JSON export failed: ${err.localizedMessage ?: "unknown error"}"
                }
            }
        }
    }

    val complianceCsvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val batch = pendingComplianceLogs
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val csv = viewModel.buildRawTelemetryCsvContentForLogs(batch)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csv.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: error("Unable to open output stream for selected file")
                    }
                }
                result.onSuccess {
                    exportStatusIsError = false
                    exportStatusMessage = "Compliance CSV exported: ${batch.size} filtered security events."
                }.onFailure { err ->
                    exportStatusIsError = true
                    exportStatusMessage = "Compliance CSV export failed: ${err.localizedMessage ?: "unknown error"}"
                }
            }
        }
    }

    selectedLog?.let { log ->
        TelemetryDetailDialog(
            log = log,
            onDismiss = { viewModel.selectTelemetry(null) }
        )
    }

    if (showPruneDialog) {
        AlertDialog(
            onDismissRequest = { if (!isPruningLogs) showPruneDialog = false },
            containerColor = OmniSurface,
            titleContentColor = OmniTextPrimary,
            textContentColor = OmniTextSecondary,
            icon = {
                Icon(
                    imageVector = Icons.Default.AutoDelete,
                    contentDescription = null,
                    tint = if (prunePreviewCount > 0) OmniRed else OmniTextMuted
                )
            },
            title = {
                Text(
                    text = "Prune Logs Older Than $retentionDays Days",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isCountingPrune) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = OmniCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Checking local state & Firestore...",
                                color = OmniTextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        Surface(
                            color = OmniCardDeep,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (prunePreviewCount > 0) OmniRed.copy(alpha = 0.45f) else OmniBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "$prunePreviewCount log${if (prunePreviewCount == 1) "" else "s"} will be deleted",
                                    color = if (prunePreviewCount > 0) OmniRed else OmniGreen,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = if (prunePreviewCount == pruneLocalPreviewCount) {
                                        "Includes all matching entries synced in Firestore."
                                    } else {
                                        "$pruneLocalPreviewCount loaded locally · ${prunePreviewCount - pruneLocalPreviewCount} archived in Firestore."
                                    },
                                    color = OmniTextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        if (pruneCountError != null) {
                            Text(
                                text = pruneCountError.orEmpty(),
                                color = OmniYellow,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = if (prunePreviewCount > 0) {
                                "This action permanently removes telemetry logs older than $retentionDays days from local state and Firestore. Recent logs are untouched."
                            } else {
                                "No raw telemetry logs are older than $retentionDays days. Nothing needs to be removed."
                            },
                            color = OmniTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPruneDialog = false },
                    enabled = !isPruningLogs,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("retention_cancel_btn")
                ) {
                    Text("Cancel", color = OmniTextSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.pruneLogsOlderThanDays(retentionDays) { result ->
                            showPruneDialog = false
                            selectedIds = emptySet()
                            result.onSuccess { deleted ->
                                exportStatusIsError = false
                                exportStatusMessage = "Pruned $deleted telemetry log${if (deleted == 1) "" else "s"} older than $retentionDays days."
                            }.onFailure { err ->
                                exportStatusIsError = true
                                exportStatusMessage = "Retention cleanup failed: ${err.localizedMessage ?: "unknown error"}"
                            }
                        }
                    },
                    enabled = !isCountingPrune && !isPruningLogs && prunePreviewCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OmniRed,
                        contentColor = Color.White,
                        disabledContainerColor = OmniSurfaceVariant,
                        disabledContentColor = OmniTextMuted
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("retention_confirm_delete_btn")
                ) {
                    if (isPruningLogs) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pruning...")
                    } else {
                        Text("Delete $prunePreviewCount", fontWeight = FontWeight.Bold)
                    }
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Traffic Inspector", style = MaterialTheme.typography.headlineLarge, color = OmniTextPrimary)
                Text("Live request logs, failover events & security auditing", color = OmniTextSecondary, fontSize = 13.sp)
            }

            Surface(
                color = OmniGreen.copy(alpha = 0.15f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(OmniGreen)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${logs.size} LOGS", color = OmniGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // CSV / JSON Batch Export & Security Audit Toolbar
        Surface(
            color = OmniCardDeep,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, OmniBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("inspector_batch_export_toolbar")
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Security,
                            contentDescription = "Audit Export Toolbar",
                            tint = OmniCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                "Batch Audit Export",
                                color = OmniTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${exportTargetLogs.size} ready · $failoverCount failover · $anomalyCount flagged",
                                color = OmniTextMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            batchSelectMode = !batchSelectMode
                            if (!batchSelectMode) selectedIds = emptySet()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("inspector_batch_select_toggle")
                    ) {
                        Icon(
                            imageVector = if (batchSelectMode) Icons.Default.CheckBox else Icons.Default.Checklist,
                            contentDescription = null,
                            tint = if (batchSelectMode) OmniPurple else OmniTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (batchSelectMode) "Done" else "Select Batch",
                            color = if (batchSelectMode) OmniPurple else OmniTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Instant Quick-Filter Search (HTTP Status Code & Provider Name)
                val accentColor = MaterialTheme.colorScheme.primary
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            "Filter by HTTP status (e.g. 200, 429) or provider...",
                            fontSize = 12.sp,
                            color = OmniTextMuted
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Quick filter telemetry logs",
                            tint = if (searchQuery.isNotBlank()) accentColor else OmniTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("inspector_quick_search_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear search filter",
                                    tint = OmniTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = OmniTextPrimary,
                        unfocusedTextColor = OmniTextPrimary,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = OmniBorder,
                        focusedContainerColor = OmniSurface,
                        unfocusedContainerColor = OmniSurface
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inspector_quick_search_input")
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Audit Scope Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InspectorAuditFilter.entries.forEach { filter ->
                        val isSelected = activeFilter == filter
                        val isCompliance = filter == InspectorAuditFilter.SECURITY_AUDIT
                        val chipColor = if (isCompliance) OmniYellow else OmniCyan
                        FilterChip(
                            selected = isSelected,
                            onClick = { activeFilter = filter },
                            leadingIcon = if (isCompliance) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = if (isSelected) OmniYellow else OmniTextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    filter.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = chipColor.copy(alpha = 0.22f),
                                selectedLabelColor = chipColor,
                                containerColor = OmniSurface,
                                labelColor = OmniTextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = if (isCompliance) OmniYellow.copy(alpha = 0.35f) else OmniBorder,
                                selectedBorderColor = chipColor.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("inspector_filter_${filter.slug}")
                        )
                    }
                }

                if (activeFilter == InspectorAuditFilter.SECURITY_AUDIT) {
                    val authDenials = exportTargetLogs.count { it.statusCode == 401 || it.statusCode == 403 }
                    val rateLimits = exportTargetLogs.count { it.statusCode == 429 }
                    val circuitTrips = exportTargetLogs.count { it.circuitBreaker == CircuitState.OPEN }
                    val failovers = exportTargetLogs.count { it.fallbackTriggered }
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = OmniYellow.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OmniYellow.copy(alpha = 0.38f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inspector_security_audit_summary")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = "Compliance audit scope active",
                                tint = OmniYellow,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Compliance subset · 401/403: $authDenials · 429: $rateLimits · Trips: $circuitTrips · Failovers: $failovers",
                                color = OmniYellow,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Multi-select batch controls bar
                if (batchSelectMode && filteredLogs.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${validSelectedIds.size} of ${filteredLogs.size} selected",
                            color = OmniPurple,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { selectedIds = filteredLogs.mapTo(mutableSetOf()) { it.id } },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("inspector_select_all_btn")
                            ) {
                                Text("Select All", color = OmniCyan, fontSize = 11.sp)
                            }
                            TextButton(
                                onClick = { selectedIds = emptySet() },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("inspector_clear_selection_btn")
                            ) {
                                Text("Clear", color = OmniTextMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Dual CSV & JSON Batch Export Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            rawCsvExportLauncher.launch(viewModel.suggestedInspectorBatchCsvFilename(exportScopeLabel))
                        },
                        enabled = exportTargetLogs.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OmniCyan.copy(alpha = 0.16f),
                            contentColor = OmniCyan,
                            disabledContainerColor = OmniSurface,
                            disabledContentColor = OmniTextMuted
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (exportTargetLogs.isNotEmpty()) OmniCyan.copy(alpha = 0.55f) else OmniBorder
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("inspector_export_csv_btn")
                    ) {
                        Icon(
                            Icons.Default.FileDownload,
                            contentDescription = "Export Batch Telemetry CSV",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Batch CSV (${exportTargetLogs.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = {
                            rawJsonExportLauncher.launch(viewModel.suggestedInspectorBatchJsonFilename(exportScopeLabel))
                        },
                        enabled = exportTargetLogs.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OmniPurple.copy(alpha = 0.18f),
                            contentColor = OmniPurple,
                            disabledContainerColor = OmniSurface,
                            disabledContentColor = OmniTextMuted
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (exportTargetLogs.isNotEmpty()) OmniPurple.copy(alpha = 0.6f) else OmniBorder
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("inspector_export_json_btn")
                    ) {
                        Icon(
                            Icons.Default.DataObject,
                            contentDescription = "Export Batch Telemetry JSON",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Batch JSON (${exportTargetLogs.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // One-Tap Compliance CSV Quick-Action Button
                OutlinedButton(
                    onClick = {
                        complianceCsvExportLauncher.launch(
                            viewModel.suggestedInspectorBatchCsvFilename("compliance-audit")
                        )
                    },
                    enabled = complianceExportLogs.isNotEmpty(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = OmniYellow,
                        disabledContentColor = OmniTextMuted
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (complianceExportLogs.isNotEmpty()) OmniYellow.copy(alpha = 0.6f) else OmniBorder
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("inspector_quick_compliance_csv_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = "Quick export filtered compliance logs to CSV",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Quick Export Compliance CSV (${complianceExportLogs.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Log Retention Cleanup Utility (7 / 30 / 90 days)
        Surface(
            color = OmniCardDeep,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, OmniBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("inspector_retention_cleanup_card")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            imageVector = Icons.Default.AutoDelete,
                            contentDescription = "Log Retention Cleanup",
                            tint = OmniOrange,
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                text = "Log Retention Cleanup",
                                color = OmniTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Prune logs older than $retentionDays days (local + Firestore)",
                                color = OmniTextMuted,
                                fontSize = 10.sp
                            )
                        }
                    }

                    Button(
                        onClick = { openRetentionPreview(retentionDays) },
                        enabled = !isPruningLogs,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OmniOrange.copy(alpha = 0.16f),
                            contentColor = OmniOrange
                        ),
                        border = BorderStroke(1.dp, OmniOrange.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("inspector_retention_prune_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Preview", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(7, 30, 90).forEach { days ->
                        val selected = retentionDays == days
                        Surface(
                            color = if (selected) OmniOrange.copy(alpha = 0.2f) else OmniSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) OmniOrange.copy(alpha = 0.7f) else OmniBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { retentionDays = days }
                                .testTag("inspector_retention_${days}d_chip")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(
                                    text = "> $days days",
                                    color = if (selected) OmniOrange else OmniTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }

        if (exportStatusMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            val accent = if (exportStatusIsError) OmniRed else OmniGreen
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inspector_csv_status_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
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
                            text = exportStatusMessage.orEmpty(),
                            color = OmniTextPrimary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(
                        onClick = { exportStatusMessage = null },
                        modifier = Modifier.testTag("inspector_dismiss_export_banner")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Dismiss export notice",
                            tint = OmniTextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Quick Status Filter Tabs directly above the telemetry log stream
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("inspector_status_tabs_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InspectorStatusTab.entries.forEach { tab ->
                val isSelected = activeStatusTab == tab
                val count = statusTabCounts[tab] ?: 0
                val tabColor = when (tab) {
                    InspectorStatusTab.ALL -> MaterialTheme.colorScheme.primary
                    InspectorStatusTab.OK_200 -> OmniGreen
                    InspectorStatusTab.RATE_429 -> OmniYellow
                    InspectorStatusTab.ERRORS -> OmniRed
                }
                Surface(
                    color = if (isSelected) tabColor.copy(alpha = 0.2f) else OmniSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) tabColor.copy(alpha = 0.7f) else OmniBorder
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { activeStatusTab = tab }
                        .testTag("inspector_status_tab_${tab.slug}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tab.label,
                            color = if (isSelected) tabColor else OmniTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                        Surface(
                            color = if (isSelected) tabColor.copy(alpha = 0.25f) else OmniCardDeep,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "$count",
                                color = if (isSelected) tabColor else OmniTextMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (logs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Analytics, contentDescription = null, tint = OmniTextMuted, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("No Traffic Recorded Yet", color = OmniTextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Send a prompt in the Playground to see real-time logs", color = OmniTextMuted, fontSize = 13.sp)
                }
            }
        } else if (filteredLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.FilterListOff, contentDescription = null, tint = OmniTextMuted, modifier = Modifier.size(42.dp))
                    Spacer(modifier = Modifier.height(10.dp))
                    val emptyLabel = buildString {
                        append("No logs match '${activeStatusTab.label}'")
                        if (activeFilter != InspectorAuditFilter.ALL) {
                            append(" · '${activeFilter.label}'")
                        }
                        if (searchQuery.isNotBlank()) {
                            append(" · '${searchQuery.trim()}'")
                        }
                    }
                    Text(emptyLabel, color = OmniTextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            activeFilter = InspectorAuditFilter.ALL
                            activeStatusTab = InspectorStatusTab.ALL
                            searchQuery = ""
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("inspector_reset_filters_btn")
                    ) {
                        Text(
                            text = "Reset Filters",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredLogs, key = { it.id }) { log ->
                    val isSelected = log.id in validSelectedIds
                    TelemetryItemCard(
                        log = log,
                        batchSelectMode = batchSelectMode,
                        isSelected = isSelected,
                        onToggleSelect = {
                            selectedIds = if (isSelected) selectedIds - log.id else selectedIds + log.id
                        },
                        onClick = {
                            if (batchSelectMode) {
                                selectedIds = if (isSelected) selectedIds - log.id else selectedIds + log.id
                            } else {
                                viewModel.selectTelemetry(log)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryItemCard(
    log: TelemetryLog,
    batchSelectMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        color = if (isSelected) OmniSurfaceElevated else OmniSurface,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = when {
                isSelected -> OmniPurple
                log.fallbackTriggered -> OmniRed.copy(alpha = 0.5f)
                else -> OmniBorder
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("telemetry_item_${log.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (batchSelectMode) 4.dp else 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (batchSelectMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = OmniPurple,
                        uncheckedColor = OmniTextMuted,
                        checkmarkColor = Color.White
                    ),
                    modifier = Modifier.testTag("telemetry_checkbox_${log.id}")
                )
            }
            Column(modifier = Modifier.weight(1f).padding(end = if (batchSelectMode) 8.dp else 0.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = if (log.statusCode == 200) OmniGreen.copy(alpha = 0.2f) else OmniRed.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "${log.statusCode}",
                            color = if (log.statusCode == 200) OmniGreen else OmniRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        log.endpoint,
                        color = OmniTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Text(
                    "${log.latencyMs} ms",
                    color = OmniCyan,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(log.provider, color = OmniTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(" · ${log.model}", color = OmniTextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }

                if (log.fallbackTriggered) {
                    Surface(
                        color = OmniRed.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ElectricBolt, contentDescription = null, tint = OmniRed, modifier = Modifier.size(10.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("FAILOVER", color = OmniRed, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Text(
                        "Saved ${log.savedTokens} tok",
                        color = OmniGreen,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            }
        }
    }
}
