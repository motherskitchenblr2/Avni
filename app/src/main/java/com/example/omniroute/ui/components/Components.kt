package com.example.omniroute.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.omniroute.data.model.*
import com.example.omniroute.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun OmniCard(
    modifier: Modifier = Modifier,
    borderColor: Color = OmniBorder,
    glowColor: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(OmniSurface)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(borderColor.copy(alpha = 0.8f), borderColor.copy(alpha = 0.2f))
                ),
                shape = RoundedCornerShape(16.dp)
            )
            .padding(16.dp)
    ) {
        Column(content = content)
    }
}

@Composable
fun CircuitBadge(state: CircuitState, modifier: Modifier = Modifier) {
    val (bgColor, textColor, icon) = when (state) {
        CircuitState.CLOSED -> Triple(OmniGreen.copy(alpha = 0.15f), OmniGreen, Icons.Default.CheckCircle)
        CircuitState.HALF_OPEN -> Triple(OmniYellow.copy(alpha = 0.15f), OmniYellow, Icons.Default.Sync)
        CircuitState.OPEN -> Triple(OmniRed.copy(alpha = 0.15f), OmniRed, Icons.Default.Warning)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(12.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = when (state) {
                CircuitState.CLOSED -> "CLOSED"
                CircuitState.HALF_OPEN -> "HALF-OPEN"
                CircuitState.OPEN -> "OPEN (TRIPPED)"
            },
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
fun StatItem(
    title: String,
    value: String,
    accentColor: Color = OmniCyan,
    subValue: String? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(OmniSurfaceVariant)
            .padding(12.dp)
    ) {
        Text(title, color = OmniTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            value,
            color = accentColor,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        if (subValue != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(subValue, color = OmniTextSecondary, fontSize = 10.sp)
        }
    }
}

@Composable
fun EditApiKeyDialog(
    provider: Provider,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var keyText by remember { mutableStateOf(provider.apiKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OmniSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VpnKey, contentDescription = null, tint = OmniCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Configure ${provider.name}", color = OmniTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column {
                Text(
                    "Enter API Key or Bearer Token for ${provider.name}. All keys are encrypted at rest locally.",
                    color = OmniTextSecondary,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = keyText,
                    onValueChange = { keyText = it },
                    label = { Text("API Key / Bearer Token") },
                    placeholder = { Text("sk-or-v1-...") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = OmniTextPrimary,
                        unfocusedTextColor = OmniTextPrimary,
                        focusedBorderColor = OmniCyan,
                        unfocusedBorderColor = OmniBorder,
                        focusedLabelColor = OmniCyan,
                        unfocusedLabelColor = OmniTextMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Free tier limit: ${provider.freeTokensQuota}",
                    color = OmniGreen,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(keyText.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = OmniCyan, contentColor = OmniBg)
            ) {
                Text("Save Key", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = OmniTextMuted)
            }
        }
    )
}

@Composable
fun EditRateLimitDialog(
    provider: Provider,
    onDismiss: () -> Unit,
    onSave: (rpmLimit: Int, tpmLimit: Int, dailyTokenCap: Int, burstThresholdPercent: Int) -> Unit
) {
    var rpmText by remember(provider.id) { mutableStateOf(provider.rpmLimit.toString()) }
    var tpmText by remember(provider.id) { mutableStateOf(provider.tpmLimit.toString()) }
    var dailyCapText by remember(provider.id) { mutableStateOf(provider.dailyTokenCap.toString()) }
    var burstPct by remember(provider.id) { mutableFloatStateOf(provider.burstThresholdPercent.toFloat().coerceIn(50f, 100f)) }

    val parsedRpm = rpmText.trim().toIntOrNull()
    val parsedTpm = tpmText.trim().toIntOrNull()
    val parsedDaily = dailyCapText.trim().toIntOrNull()

    val rpmError = parsedRpm == null || parsedRpm !in 1..100_000
    val tpmError = parsedTpm == null || parsedTpm !in 1_000..100_000_000
    val dailyError = parsedDaily == null || parsedDaily !in 10_000..1_000_000_000
    val isValid = !rpmError && !tpmError && !dailyError

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = OmniTextPrimary,
        unfocusedTextColor = OmniTextPrimary,
        focusedBorderColor = OmniCyan,
        unfocusedBorderColor = OmniBorder,
        errorBorderColor = OmniRed,
        focusedLabelColor = OmniCyan,
        unfocusedLabelColor = OmniTextMuted
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OmniSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = OmniCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        "Rate-Limit Thresholds",
                        color = OmniTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        provider.name,
                        color = OmniCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Set per-provider caps to proactively shift traffic before upstream HTTP 429 rate limits trip the circuit breaker.",
                    color = OmniTextSecondary,
                    fontSize = 12.sp
                )

                OutlinedTextField(
                    value = rpmText,
                    onValueChange = { next -> rpmText = next.filter { it.isDigit() } },
                    label = { Text("Requests / Minute (RPM)") },
                    supportingText = {
                        Text(
                            if (rpmError) "Must be between 1 and 100,000" else "Range: 1 – 100,000 req/min",
                            color = if (rpmError) OmniRed else OmniTextMuted,
                            fontSize = 11.sp
                        )
                    },
                    isError = rpmError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rate_limit_rpm_input")
                )

                OutlinedTextField(
                    value = tpmText,
                    onValueChange = { next -> tpmText = next.filter { it.isDigit() } },
                    label = { Text("Tokens / Minute (TPM)") },
                    supportingText = {
                        Text(
                            if (tpmError) "Must be between 1,000 and 100,000,000" else "Range: 1,000 – 100M tok/min",
                            color = if (tpmError) OmniRed else OmniTextMuted,
                            fontSize = 11.sp
                        )
                    },
                    isError = tpmError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rate_limit_tpm_input")
                )

                OutlinedTextField(
                    value = dailyCapText,
                    onValueChange = { next -> dailyCapText = next.filter { it.isDigit() } },
                    label = { Text("Daily Token Cap") },
                    supportingText = {
                        Text(
                            if (dailyError) "Must be between 10,000 and 1,000,000,000" else "Range: 10,000 – 1B tok/day",
                            color = if (dailyError) OmniRed else OmniTextMuted,
                            fontSize = 11.sp
                        )
                    },
                    isError = dailyError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rate_limit_daily_input")
                )

                Surface(
                    color = OmniSurfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Soft-Failover Burst Trigger",
                                color = OmniTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${burstPct.roundToInt()}%",
                                color = OmniCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Slider(
                            value = burstPct,
                            onValueChange = { burstPct = it },
                            valueRange = 50f..100f,
                            steps = 9,
                            colors = SliderDefaults.colors(
                                thumbColor = OmniCyan,
                                activeTrackColor = OmniCyan,
                                inactiveTrackColor = OmniBorder
                            ),
                            modifier = Modifier.testTag("rate_limit_burst_slider")
                        )
                        Text(
                            "Pre-emptively failover to backup pool when utilization reaches ${burstPct.roundToInt()}% of threshold.",
                            color = OmniTextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedRpm != null && parsedTpm != null && parsedDaily != null) {
                        onSave(parsedRpm, parsedTpm, parsedDaily, burstPct.roundToInt())
                    }
                },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(containerColor = OmniCyan, contentColor = OmniBg),
                modifier = Modifier.testTag("rate_limit_save_btn")
            ) {
                Text("Save Thresholds", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = OmniTextMuted)
            }
        }
    )
}

@Composable
fun CreateComboDialog(
    providers: List<Provider>,
    onDismiss: () -> Unit,
    onCreate: (String, String, ComboStrategy, List<ComboTarget>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var selectedStrategy by remember { mutableStateOf(ComboStrategy.AUTO) }
    var expandedStrategy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OmniSurface,
        title = {
            Text("Create Custom Combo", color = OmniTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Combo Name") },
                    placeholder = { Text("e.g. My Fast Combo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description") },
                    placeholder = { Text("Fallback from model A to model B") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text("Routing Strategy", color = OmniTextSecondary, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Box {
                    OutlinedButton(
                        onClick = { expandedStrategy = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OmniCyan)
                    ) {
                        Text(selectedStrategy.label)
                    }
                    DropdownMenu(
                        expanded = expandedStrategy,
                        onDismissRequest = { expandedStrategy = false },
                        modifier = Modifier.background(OmniSurface)
                    ) {
                        ComboStrategy.values().forEach { strategy ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(strategy.label, color = OmniTextPrimary, fontWeight = FontWeight.Bold)
                                        Text(strategy.shortDesc, color = OmniTextMuted, fontSize = 11.sp)
                                    }
                                },
                                onClick = {
                                    selectedStrategy = strategy
                                    expandedStrategy = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        val targets = listOf(
                            ComboTarget("gemini", "Google Gemini", "gemini-2.5-flash", priority = 1),
                            ComboTarget("groq", "Groq LPU", "llama-3.3-70b-versatile", priority = 2)
                        )
                        onCreate(name, desc, selectedStrategy, targets)
                    }
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = OmniPurple, contentColor = Color.White)
            ) {
                Text("Create Combo", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = OmniTextMuted)
            }
        }
    )
}

@Composable
fun TelemetryDetailDialog(
    log: TelemetryLog,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OmniSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Analytics, contentDescription = null, tint = OmniCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Telemetry Request Trace", color = OmniTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(log.endpoint, color = OmniCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Surface(
                        color = if (log.statusCode == 200) OmniGreen.copy(alpha = 0.2f) else OmniRed.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "${log.statusCode} OK",
                            color = if (log.statusCode == 200) OmniGreen else OmniRed,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                HorizontalDivider(color = OmniBorder)
                Spacer(modifier = Modifier.height(12.dp))

                TraceRow("Target Model", log.model)
                TraceRow("Dispatched Provider", log.provider)
                TraceRow("Combo Strategy", log.strategy)
                TraceRow("Upstream Latency", "${log.latencyMs} ms")
                TraceRow("Prompt Tokens", "${log.promptTokens} tok")
                TraceRow("Completion Tokens", "${log.completionTokens} tok")
                TraceRow("RTK Tokens Saved", "${log.savedTokens} tok (-${if (log.promptTokens > 0) ((log.savedTokens * 100) / (log.promptTokens + log.savedTokens)) else 0}%)")
                TraceRow("Circuit State", log.circuitBreaker.name)
                TraceRow("Auto-Fallback Triggered", if (log.fallbackTriggered) "YES (429 -> Failover)" else "NO (Direct hit)")
                TraceRow("Client Agent", log.clientAgent)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = OmniCyan, contentColor = OmniBg)) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun TraceRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = OmniTextMuted, fontSize = 12.sp)
        Text(value, color = OmniTextPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun AccentThemePickerCard(
    selectedTheme: OmniAccentTheme,
    onSelectTheme: (OmniAccentTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = OmniCardDeep,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = selectedTheme.primary.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("accent_theme_picker_card")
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = "Accent Theme Picker",
                        tint = selectedTheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Accent Theme",
                        color = OmniTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = selectedTheme.label,
                    color = selectedTheme.primary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OmniAccentTheme.entries.forEach { theme ->
                    val isSelected = theme == selectedTheme
                    Surface(
                        onClick = { onSelectTheme(theme) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) theme.primary.copy(alpha = 0.16f) else OmniSurface,
                        border = androidx.compose.foundation.BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) theme.primary else OmniBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("accent_picker_${theme.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(theme.primary)
                                    .border(
                                        width = if (isSelected) 1.5.dp else 0.dp,
                                        color = if (isSelected) OmniTextPrimary else Color.Transparent,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "${theme.label} selected",
                                        tint = OmniBg,
                                        modifier = Modifier.size(9.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = theme.shortLabel,
                                color = if (isSelected) theme.primary else OmniTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

