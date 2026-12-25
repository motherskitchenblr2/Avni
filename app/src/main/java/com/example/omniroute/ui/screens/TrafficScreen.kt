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
    FAILOVER("Failovers", "failovers"),
    ERRORS("4xx/5xx", "errors"),
    HIGH_LATENCY(">300ms", "high-latency"),
    CIRCUIT_OPEN("Circuit Open", "circuit-open")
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

    val scopeAndSearchLogs = remember(logs, activeFilter, searchQuery) {
        val trimmedQuery = searchQuery.trim()
        logs.filter { log ->
            val matchesScope = when (activeFilter) {
                InspectorAuditFilter.ALL -> true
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

    val pendingExportLogs by rememberUpdatedState(exportTargetLogs)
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

    selectedLog?.let { log ->
        TelemetryDetailDialog(
            log = log,
            onDismiss = { viewModel.selectTelemetry(null) }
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
                        FilterChip(
                            selected = isSelected,
                            onClick = { activeFilter = filter },
                            label = {
                                Text(
                                    filter.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OmniCyan.copy(alpha = 0.22f),
                                selectedLabelColor = OmniCyan,
                                containerColor = OmniSurface,
                                labelColor = OmniTextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = OmniBorder,
                                selectedBorderColor = OmniCyan.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("inspector_filter_${filter.slug}")
                        )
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
