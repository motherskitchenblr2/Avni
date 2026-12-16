package com.example.omniroute.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CircuitState {
    CLOSED,
    HALF_OPEN,
    OPEN;

    companion object {
        fun fromStringSafe(raw: String?): CircuitState =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CLOSED
    }
}

enum class ProviderCategory(val label: String) {
    FREE_TIER("Free Tier"),
    COMMERCIAL("Commercial"),
    OPEN_SOURCE("Open Source"),
    LOCAL("Local / Edge");

    companion object {
        fun fromStringSafe(raw: String?): ProviderCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FREE_TIER
    }
}

data class LlmModel(
    val id: String,
    val name: String,
    val contextWindow: String = "128K",
    val isFree: Boolean = true
)

data class Provider(
    val id: String,
    val name: String,
    val category: ProviderCategory,
    val description: String,
    val apiKey: String = "",
    val keyMask: String = "",
    val isConfigured: Boolean = false,
    val circuitState: CircuitState = CircuitState.CLOSED,
    val latencyMs: Int = 150,
    val freeTokensQuota: String = "Free Pool",
    val rpmLimit: Int = 60,
    val tpmLimit: Int = 500_000,
    val dailyTokenCap: Int = 5_000_000,
    val burstThresholdPercent: Int = 85,
    val models: List<LlmModel> = emptyList()
)

enum class ComboStrategy(val label: String, val shortDesc: String) {
    PRIORITY("Priority Fallback", "Routes sequentially down the ordered failover chain"),
    WEIGHTED("Weighted Distribution", "Splits traffic proportionally by target weight"),
    FILL_FIRST("Fill-First Quota", "Exhausts primary free pool before advancing"),
    ROUND_ROBIN("Round Robin", "Cycles evenly across all healthy providers"),
    P2C("Power of Two Choices", "Samples two healthy nodes and picks lower latency"),
    RANDOM("Uniform Random", "Randomly distributes load across active targets"),
    LEAST_USED("Least Used", "Prioritizes targets with the lowest request count"),
    COST_OPTIMIZED("Cost Optimized", "Routes to zero-cost and lowest $/1M models first"),
    RESET_AWARE("Reset-Aware", "Prioritizes pools closest to quota reset windows"),
    RESET_WINDOW("Reset Window", "Balances bursts inside rolling RPM/TPM windows"),
    HEADROOM("Max Headroom", "Selects provider with largest remaining free quota"),
    STRICT_RANDOM("Strict Random", "Stateless random split without sticky caching"),
    AUTO("Auto-Combo (13-Factor)", "Scores latency, quota, cost, cache, and reliability"),
    LKGP("Last Known Good", "Sticks to last healthy provider until failure"),
    CONTEXT_OPTIMIZED("Context Optimized", "Matches prompt size to 1M+ context windows"),
    CACHE_OPTIMIZED("Cache Optimized", "Maximizes prompt prefix cache hit ratio"),
    CONTEXT_RELAY("Context Relay", "Hands off long threads across providers seamlessly"),
    FUSION("Fusion Panel", "Fans out in parallel and synthesizes via judge model"),
    PIPELINE("Multi-Stage Pipeline", "Chains draft, critique, and refine models");

    companion object {
        fun fromStringSafe(raw: String?): ComboStrategy =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

data class ComboTarget(
    val providerId: String,
    val providerName: String,
    val modelId: String,
    val priority: Int = 1
)

data class Combo(
    val id: String,
    val name: String,
    val description: String,
    val strategy: ComboStrategy,
    val targets: List<ComboTarget>,
    val retryCount: Int = 3,
    val timeoutMs: Int = 15000,
    val isDefault: Boolean = false
)

data class ChatMessage(
    val id: String,
    val role: String,
    val content: String,
    val providerUsed: String? = null,
    val modelUsed: String? = null,
    val latencyMs: Int? = null,
    val tokensPerSec: Double? = null,
    val originalTokens: Int? = null,
    val compressedTokens: Int? = null,
    val compressionRatio: Double? = null,
    val fallbackOccurred: Boolean = false,
    val fallbackReason: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

data class TelemetryLog(
    val id: String,
    val endpoint: String,
    val model: String,
    val provider: String,
    val strategy: String,
    val statusCode: Int,
    val latencyMs: Int,
    val promptTokens: Int,
    val completionTokens: Int,
    val savedTokens: Int,
    val circuitBreaker: CircuitState,
    val fallbackTriggered: Boolean,
    val clientAgent: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class FreeTierPool(
    val id: String,
    val providerName: String,
    val poolName: String,
    val quotaString: String,
    val resetTimer: String,
    val usagePercent: Float
)

enum class UsageTimeframe(val label: String) {
    DAYS_7("7 Days"),
    DAYS_30("30 Days"),
    DAYS_90("90 Days")
}

data class UsageSparklineMetric(
    val id: String,
    val title: String,
    val footerLabel: String,
    val footerValue: String,
    val deltaText: String,
    val isPositiveTrend: Boolean,
    val points: List<Float>
)

data class TokenSavingsBarGroup(
    val label: String,
    val rtkSavedPercent: Float,
    val cacheHitPercent: Float,
    val freeRoutedPercent: Float,
    val totalTokensSaved: Long,
    val totalRequests: Int
)

data class ProviderTrafficShare(
    val providerId: String,
    val providerName: String,
    val shortCode: String,
    val requests: Int,
    val tokensProcessed: Long,
    val tokensSaved: Long,
    val sharePercent: Float,
    val efficiencyPercent: Int,
    val avgLatencyMs: Int,
    val estCostSavedUsd: Double,
    val insightSummary: String
)

data class ProviderPerformanceMetric(
    val providerId: String,
    val providerName: String,
    val shortCode: String,
    val latencyMs: Int,
    val throughputTps: Int,
    val rpmLimit: Int,
    val tpmLimit: Int,
    val circuitState: CircuitState,
    val isConfigured: Boolean
)

data class ApiUsageSnapshot(
    val timeframe: UsageTimeframe,
    val totalTokensSaved: Long,
    val totalRequests: Int,
    val estCostSavedUsd: Double,
    val avgCompressionPercent: Float,
    val freeTierRoutedPercent: Float,
    val sparklines: List<UsageSparklineMetric>,
    val barGroups: List<TokenSavingsBarGroup>,
    val providerShares: List<ProviderTrafficShare>,
    val providerPerformance: List<ProviderPerformanceMetric>,
    val overallSummary: String
)

// =============================================================================
// Firestore DTOs (@Keep + @IgnoreExtraProperties + default values for R8 safety)
// =============================================================================

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val activeComboId: String = "combo-free-waterfall",
    val compressionEnabled: Boolean = true,
    val simulate429: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProviderConfigDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val providerId: String = "",
    val name: String = "",
    val category: String = "FREE_TIER",
    val description: String = "",
    val configured: Boolean = false,
    val keyMask: String? = null,
    val circuitState: String = "CLOSED",
    val latencyMs: Int = 150,
    val freeTokensQuota: String = "",
    val rpmLimit: Int? = null,
    val tpmLimit: Int? = null,
    val dailyTokenCap: Int? = null,
    val burstThresholdPercent: Int? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ComboConfigDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val strategy: String = "PRIORITY",
    val targets: List<Map<String, Any>> = emptyList(),
    val retryCount: Int = 3,
    val timeoutMs: Int = 15000,
    val defaultCombo: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TelemetryEntryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val endpoint: String = "/v1/chat/completions",
    val model: String = "",
    val provider: String = "",
    val strategy: String = "",
    val statusCode: Int = 200,
    val latencyMs: Int = 0,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val savedTokens: Int = 0,
    val circuitBreaker: String = "CLOSED",
    val fallbackTriggered: Boolean = false,
    val clientAgent: String = "OmniRoute-Android/1.0",
    @ServerTimestamp val createdAt: Timestamp? = null
)

sealed interface CloudSyncState {
    data object Connecting : CloudSyncState
    data object Synced : CloudSyncState
    data class Error(val message: String) : CloudSyncState
}
