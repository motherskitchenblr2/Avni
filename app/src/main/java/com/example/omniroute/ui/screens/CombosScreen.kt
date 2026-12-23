package com.example.omniroute.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.omniroute.data.model.Combo
import com.example.omniroute.data.model.ComboStrategy
import com.example.omniroute.ui.OmniRouteViewModel
import com.example.omniroute.ui.components.CreateComboDialog
import com.example.omniroute.ui.components.OmniCard
import com.example.omniroute.ui.theme.*
import java.util.Locale

@Composable
fun CombosScreen(
    viewModel: OmniRouteViewModel,
    modifier: Modifier = Modifier
) {
    val combos by viewModel.combos.collectAsState()
    val activeCombo by viewModel.activeCombo.collectAsState()
    val providers by viewModel.providers.collectAsState()
    val isCreateComboOpen by viewModel.isCreateComboOpen.collectAsState()

    var showStrategyGuide by remember { mutableStateOf(false) }

    if (isCreateComboOpen) {
        CreateComboDialog(
            providers = providers,
            onDismiss = { viewModel.closeCreateCombo() },
            onCreate = { name, desc, strategy, targets ->
                viewModel.createCombo(name, desc, strategy, targets)
            }
        )
    }

    Scaffold(
        containerColor = OmniBg,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { viewModel.openCreateCombo() },
                containerColor = OmniPurple,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("fab_create_combo")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create Custom Combo")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Model Combos", style = MaterialTheme.typography.headlineLarge, color = OmniTextPrimary)
                        Text("19 routing strategies with transparent auto-fallback", color = OmniTextSecondary, fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = { showStrategyGuide = !showStrategyGuide },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OmniCyan),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (showStrategyGuide) "Hide Guide" else "19 Strategies", fontSize = 11.sp)
                    }
                }
            }

            // Strategy Guide Expandable Section
            if (showStrategyGuide) {
                item {
                    Surface(
                        color = OmniSurfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, OmniBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("19 Supported Routing Strategies", color = OmniCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            ComboStrategy.values().forEach { strategy ->
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Text(strategy.label, color = OmniTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    Text(strategy.shortDesc, color = OmniTextMuted, fontSize = 11.sp)
                                }
                                if (strategy != ComboStrategy.values().last()) {
                                    HorizontalDivider(color = OmniBorder.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 2.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Strategy Cost Estimation Tool
            item {
                ComboStrategyCostEstimatorCard(
                    activeStrategy = activeCombo?.strategy ?: ComboStrategy.PRIORITY,
                    combos = combos,
                    onActivateCombo = { viewModel.setActiveCombo(it) }
                )
            }

            // Combos List
            items(combos, key = { it.id }) { combo ->
                val isActive = combo.id == activeCombo?.id
                ComboItemCard(
                    combo = combo,
                    isActive = isActive,
                    onActivate = { viewModel.setActiveCombo(combo) }
                )
            }
        }
    }
}

@Composable
private fun ComboItemCard(
    combo: Combo,
    isActive: Boolean,
    onActivate: () -> Unit
) {
    Surface(
        color = OmniSurface,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) OmniPurple else OmniBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(combo.name, color = OmniTextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        if (isActive) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = OmniPurple.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    "ACTIVE GATEWAY",
                                    color = OmniPurple,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(combo.strategy.label, color = OmniCyan, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                if (!isActive) {
                    Button(
                        onClick = onActivate,
                        colors = ButtonDefaults.buttonColors(containerColor = OmniSurfaceVariant, contentColor = OmniTextPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("btn_activate_combo_${combo.id}")
                    ) {
                        Text("Set Active", fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(combo.description, color = OmniTextSecondary, fontSize = 12.sp)

            Spacer(modifier = Modifier.height(12.dp))
            Text("Failover & Routing Targets (${combo.targets.size} models):", color = OmniTextMuted, fontSize = 11.sp)
            Spacer(modifier = Modifier.height(6.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                combo.targets.forEachIndexed { idx, target ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(OmniSurfaceVariant)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = if (idx == 0) OmniCyan.copy(alpha = 0.2f) else OmniBorder,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    if (idx == 0) "PRIMARY" else "FALLBACK #$idx",
                                    color = if (idx == 0) OmniCyan else OmniTextMuted,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(target.providerName, color = OmniTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }

                        Text(target.modelId, color = OmniTextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Timeout: ${combo.timeoutMs / 1000}s · Retries: ${combo.retryCount}", color = OmniTextMuted, fontSize = 11.sp)
                Text("Failover on: 429, 500, 502, 503, 504", color = OmniTextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

private data class StrategyCostProfile(
    val strategy: ComboStrategy,
    val costMultiplier: Float, // relative to paid baseline before compression
    val freePoolCoveragePct: Int,
    val cacheHitDiscountPct: Int,
    val avgLatencyMs: Int,
    val note: String
)

private data class CommercialBaselineTier(
    val label: String,
    val inputUsdPer1M: Float,
    val outputUsdPer1M: Float
)

private data class TokenMixPreset(
    val label: String,
    val inputFraction: Float
)

private val StrategyCostProfiles = listOf(
    StrategyCostProfile(ComboStrategy.COST_OPTIMIZED, 0.06f, 94, 18, 182, "Zero-cost first; minimal paid overflow"),
    StrategyCostProfile(ComboStrategy.FILL_FIRST, 0.08f, 92, 15, 194, "Drains primary free pool before advancing"),
    StrategyCostProfile(ComboStrategy.AUTO, 0.14f, 86, 26, 146, "13-factor balance of cost, cache & speed"),
    StrategyCostProfile(ComboStrategy.CACHE_OPTIMIZED, 0.16f, 78, 45, 162, "Maximizes prefix cache hit discounts"),
    StrategyCostProfile(ComboStrategy.PRIORITY, 0.18f, 82, 12, 178, "Ordered failover; low cost on primary pool"),
    StrategyCostProfile(ComboStrategy.ROUND_ROBIN, 0.24f, 74, 10, 168, "Even spread across active gateway nodes"),
    StrategyCostProfile(ComboStrategy.P2C, 0.28f, 68, 14, 108, "Fastest two-node pick for low TTFT"),
    StrategyCostProfile(ComboStrategy.WEIGHTED, 0.30f, 66, 12, 154, "Proportional split tuned to SLA weights"),
    StrategyCostProfile(ComboStrategy.PIPELINE, 1.42f, 34, 10, 412, "Draft → critique → refine multi-pass chain"),
    StrategyCostProfile(ComboStrategy.FUSION, 2.25f, 22, 8, 495, "Parallel panel fan-out + judge synthesis")
)

private val CommercialBaselines = listOf(
    CommercialBaselineTier("GPT-4o / Sonnet", 3.00f, 15.00f),
    CommercialBaselineTier("Frontier Reasoning", 15.00f, 60.00f),
    CommercialBaselineTier("Flash Commercial", 0.75f, 3.00f)
)

private val TokenMixPresets = listOf(
    TokenMixPreset("70/30 Balanced", 0.70f),
    TokenMixPreset("85/15 Prompt", 0.85f),
    TokenMixPreset("50/50 Chat", 0.50f)
)

private fun estimateStrategyMonthlyUsd(
    monthlyTokens: Float,
    baseline: CommercialBaselineTier,
    inputFraction: Float,
    profile: StrategyCostProfile,
    rtkCompressionEnabled: Boolean
): Float {
    val outputFraction = 1f - inputFraction
    val blendedRatePer1M = (baseline.inputUsdPer1M * inputFraction) + (baseline.outputUsdPer1M * outputFraction)
    val compressionFactor = if (rtkCompressionEnabled) (1f - (0.62f * inputFraction)) else 1f
    val cacheFactor = 1f - (profile.cacheHitDiscountPct / 100f) * inputFraction
    val rawCost = (monthlyTokens / 1_000_000f) * blendedRatePer1M
    return (rawCost * profile.costMultiplier * compressionFactor * cacheFactor).coerceAtLeast(0f)
}

@Composable
private fun ComboStrategyCostEstimatorCard(
    activeStrategy: ComboStrategy,
    combos: List<Combo>,
    onActivateCombo: (Combo) -> Unit
) {
    var expanded by remember { mutableStateOf(true) }
    var monthlyTokens by remember { mutableFloatStateOf(20_000_000f) }
    var selectedBaselineIdx by remember { mutableIntStateOf(0) }
    var selectedMixIdx by remember { mutableIntStateOf(0) }
    var rtkEnabled by remember { mutableStateOf(true) }
    var selectedStrategy by remember(activeStrategy) {
        mutableStateOf(
            StrategyCostProfiles.firstOrNull { it.strategy == activeStrategy }?.strategy
                ?: ComboStrategy.AUTO
        )
    }

    val baseline = CommercialBaselines[selectedBaselineIdx]
    val mix = TokenMixPresets[selectedMixIdx]
    val selectedProfile = StrategyCostProfiles.firstOrNull { it.strategy == selectedStrategy }
        ?: StrategyCostProfiles.first()

    val blendedBaselinePer1M = (baseline.inputUsdPer1M * mix.inputFraction) +
        (baseline.outputUsdPer1M * (1f - mix.inputFraction))
    val baselineMonthlyUsd = (monthlyTokens / 1_000_000f) * blendedBaselinePer1M

    val projectedStrategyUsd = estimateStrategyMonthlyUsd(
        monthlyTokens = monthlyTokens,
        baseline = baseline,
        inputFraction = mix.inputFraction,
        profile = selectedProfile,
        rtkCompressionEnabled = rtkEnabled
    )
    val monthlySavingsUsd = baselineMonthlyUsd - projectedStrategyUsd
    val savingsPercent = if (baselineMonthlyUsd > 0f) {
        ((monthlySavingsUsd / baselineMonthlyUsd) * 100f)
    } else {
        0f
    }

    val comparisonRows = remember(monthlyTokens, baseline, mix, rtkEnabled, selectedStrategy) {
        val core = StrategyCostProfiles
            .sortedBy {
                estimateStrategyMonthlyUsd(monthlyTokens, baseline, mix.inputFraction, it, rtkEnabled)
            }
        val top = core.take(5).toMutableList()
        val chosen = StrategyCostProfiles.firstOrNull { it.strategy == selectedStrategy }
        if (chosen != null && top.none { it.strategy == chosen.strategy }) {
            top.add(chosen)
        }
        top.map { profile ->
            profile to estimateStrategyMonthlyUsd(monthlyTokens, baseline, mix.inputFraction, profile, rtkEnabled)
        }
    }
    val maxComparisonCost = remember(comparisonRows, baselineMonthlyUsd) {
        comparisonRows.maxOfOrNull { it.second }?.coerceAtLeast(baselineMonthlyUsd * 0.25f)?.coerceAtLeast(1f) ?: 1f
    }
    val matchingCombo = remember(combos, selectedStrategy) {
        combos.firstOrNull { it.strategy == selectedStrategy }
    }

    OmniCard(
        borderColor = OmniGreen.copy(alpha = 0.55f),
        modifier = Modifier.testTag("combos_cost_estimator_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .testTag("combos_cost_estimator_toggle"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.Calculate,
                        contentDescription = null,
                        tint = OmniGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        "Strategy Cost Estimator",
                        color = OmniTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    "Project monthly spend & savings across routing strategies",
                    color = OmniTextMuted,
                    fontSize = 11.sp
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = if (monthlySavingsUsd >= 0f) OmniGreen.copy(alpha = 0.16f) else OmniRed.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (monthlySavingsUsd >= 0f) {
                            String.format(Locale.US, "-%.0f%%", savingsPercent)
                        } else {
                            String.format(Locale.US, "+%.0f%%", -savingsPercent)
                        },
                        color = if (monthlySavingsUsd >= 0f) OmniGreen else OmniRed,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse estimator" else "Expand estimator",
                    tint = OmniTextSecondary
                )
            }
        }

        if (!expanded) return@OmniCard

        Spacer(modifier = Modifier.height(12.dp))

        // Baseline Tier Picker
        Text("Compare vs. Commercial Baseline", color = OmniTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CommercialBaselines.forEachIndexed { idx, tier ->
                val selected = idx == selectedBaselineIdx
                Surface(
                    color = if (selected) OmniSurfaceElevated else OmniCardDeep,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (selected) OmniCyan else OmniBorder),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { selectedBaselineIdx = idx }
                        .testTag("combo_baseline_$idx")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            tier.label,
                            color = if (selected) OmniCyan else OmniTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            String.format(Locale.US, "$%.2f in / $%.2f out", tier.inputUsdPer1M, tier.outputUsdPer1M),
                            color = OmniTextMuted,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Monthly Token Volume Slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Monthly Token Volume", color = OmniTextSecondary, fontSize = 12.sp)
            Text(
                String.format(Locale.US, "%.1fM tok/mo", monthlyTokens / 1_000_000f),
                color = OmniCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
        Slider(
            value = monthlyTokens,
            onValueChange = { monthlyTokens = it },
            valueRange = 1_000_000f..100_000_000f,
            steps = 98,
            colors = SliderDefaults.colors(
                thumbColor = OmniCyan,
                activeTrackColor = OmniCyan,
                inactiveTrackColor = OmniSurfaceVariant
            ),
            modifier = Modifier.testTag("combo_cost_volume_slider")
        )

        // Input/Output Mix + RTK Compression Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TokenMixPresets.forEachIndexed { idx, preset ->
                val selected = idx == selectedMixIdx
                FilterChip(
                    selected = selected,
                    onClick = { selectedMixIdx = idx },
                    label = { Text(preset.label, fontSize = 10.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OmniPurple.copy(alpha = 0.22f),
                        selectedLabelColor = OmniPurple,
                        containerColor = OmniCardDeep,
                        labelColor = OmniTextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = OmniBorder,
                        selectedBorderColor = OmniPurple.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("combo_mix_$idx")
                )
            }

            FilterChip(
                selected = rtkEnabled,
                onClick = { rtkEnabled = !rtkEnabled },
                label = {
                    Text(
                        if (rtkEnabled) "RTK Compression ON" else "RTK OFF",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (rtkEnabled) Icons.Default.Compress else Icons.Default.UnfoldMore,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = OmniGreen.copy(alpha = 0.2f),
                    selectedLabelColor = OmniGreen,
                    selectedLeadingIconColor = OmniGreen,
                    containerColor = OmniCardDeep,
                    labelColor = OmniTextMuted
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("combo_cost_rtk_toggle")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Routing Strategy Picker
        Text("Select Routing Strategy", color = OmniTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StrategyCostProfiles.forEach { profile ->
                val selected = profile.strategy == selectedStrategy
                FilterChip(
                    selected = selected,
                    onClick = { selectedStrategy = profile.strategy },
                    label = {
                        Text(
                            profile.strategy.label.substringBefore(" ("),
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OmniCyan.copy(alpha = 0.22f),
                        selectedLabelColor = OmniCyan,
                        containerColor = OmniCardDeep,
                        labelColor = OmniTextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = OmniBorder,
                        selectedBorderColor = OmniCyan.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("combo_strategy_chip_${profile.strategy.name.lowercase(Locale.US)}")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Projection KPI Summary Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = OmniCardDeep,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, OmniRed.copy(alpha = 0.4f)),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Commercial Baseline", color = OmniTextMuted, fontSize = 10.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        String.format(Locale.US, "$%.2f/mo", baselineMonthlyUsd),
                        color = OmniRed,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        String.format(Locale.US, "$%.2f blended/1M", blendedBaselinePer1M),
                        color = OmniTextMuted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Surface(
                color = OmniCardDeep,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (monthlySavingsUsd >= 0f) OmniGreen.copy(alpha = 0.6f) else OmniYellow.copy(alpha = 0.6f)),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(selectedStrategy.label.substringBefore(" ("), color = OmniTextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        String.format(Locale.US, "$%.2f/mo", projectedStrategyUsd),
                        color = if (monthlySavingsUsd >= 0f) OmniGreen else OmniYellow,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = if (monthlySavingsUsd >= 0f) {
                            String.format(Locale.US, "Save $%.0f/yr", monthlySavingsUsd * 12f)
                        } else {
                            String.format(Locale.US, "+$%.0f/yr multi-model", -monthlySavingsUsd * 12f)
                        },
                        color = OmniCyan,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Strategy Telemetry Meta Strip
        Surface(
            color = OmniSurfaceVariant.copy(alpha = 0.55f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(selectedProfile.note, color = OmniTextSecondary, fontSize = 11.sp)
                    Text(
                        "Free Pool: ${selectedProfile.freePoolCoveragePct}% · Avg TTFT: ${selectedProfile.avgLatencyMs}ms · Cache: -${selectedProfile.cacheHitDiscountPct}%",
                        color = OmniCyan,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                if (matchingCombo != null && matchingCombo.strategy != activeStrategy) {
                    TextButton(
                        onClick = { onActivateCombo(matchingCombo) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("combo_apply_estimated_strategy")
                    ) {
                        Text("Activate", color = OmniPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = OmniBorder.copy(alpha = 0.6f))
        Spacer(modifier = Modifier.height(10.dp))

        // Side-by-side Strategy Cost Comparison Bars
        Text(
            "Projected Spend Comparison (tap any strategy)",
            color = OmniTextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            comparisonRows.forEach { (profile, costUsd) ->
                val isSelected = profile.strategy == selectedStrategy
                val ratio = (costUsd / maxComparisonCost).coerceIn(0.04f, 1f)
                val barColors = when {
                    costUsd > baselineMonthlyUsd -> listOf(OmniOrange, OmniRed)
                    isSelected -> listOf(OmniCyan, OmniGreen)
                    else -> listOf(OmniPurple.copy(alpha = 0.7f), OmniCyan.copy(alpha = 0.6f))
                }
                val rowSavingsPct = if (baselineMonthlyUsd > 0f) {
                    ((baselineMonthlyUsd - costUsd) / baselineMonthlyUsd) * 100f
                } else 0f

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) OmniSurfaceVariant.copy(alpha = 0.75f) else Color.Transparent)
                        .clickable { selectedStrategy = profile.strategy }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("combo_compare_${profile.strategy.name.lowercase(Locale.US)}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(OmniCyan)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                profile.strategy.label.substringBefore(" ("),
                                color = if (isSelected) OmniCyan else OmniTextPrimary,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = String.format(
                                Locale.US,
                                "$%.2f/mo (%s%.0f%%)",
                                costUsd,
                                if (rowSavingsPct >= 0f) "-" else "+",
                                kotlin.math.abs(rowSavingsPct)
                            ),
                            color = if (rowSavingsPct >= 0f) OmniGreen else OmniRed,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(OmniCardDeep)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(ratio)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Brush.horizontalGradient(barColors))
                        )
                    }
                }
            }
        }
    }
}

