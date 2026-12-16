export type CircuitState = "CLOSED" | "HALF_OPEN" | "OPEN";

export type ProviderCategory = "FREE_TIER" | "COMMERCIAL" | "OPEN_SOURCE" | "LOCAL";

export type UsageTimeframe = "DAYS_7" | "DAYS_30" | "DAYS_90";

export type NavTab = "dashboard" | "usage" | "providers" | "combos" | "playground" | "inspector";

export interface ProviderRateLimits {
  rpmLimit: number;
  tpmLimit: number;
  dailyTokenCap: number;
  burstThresholdPercent: number;
}

export interface ProviderConfig extends ProviderRateLimits {
  id: string;
  userId: string;
  providerId: string;
  name: string;
  category: ProviderCategory;
  description: string;
  configured: boolean;
  keyMask?: string;
  circuitState: CircuitState;
  latencyMs: number;
  freeTokensQuota: string;
  models: { id: string; name: string; contextWindow: string }[];
}

export interface ComboTarget {
  providerId: string;
  providerName: string;
  modelId: string;
  priority: number;
}

export interface ComboConfig {
  id: string;
  userId: string;
  name: string;
  description: string;
  strategy: string;
  targets: ComboTarget[];
  retryCount: number;
  timeoutMs: number;
  defaultCombo: boolean;
}

export interface TelemetryEntry {
  id: string;
  userId: string;
  endpoint: string;
  model: string;
  provider: string;
  strategy: string;
  statusCode: number;
  latencyMs: number;
  promptTokens: number;
  completionTokens: number;
  savedTokens: number;
  circuitBreaker: CircuitState;
  fallbackTriggered: boolean;
  clientAgent: string;
  createdAtMs: number;
}

export interface UserWorkspace {
  userId: string;
  displayName: string;
  email?: string;
  activeComboId: string;
  compressionEnabled: boolean;
  simulate429: boolean;
}

export interface ChatMessage {
  id: string;
  role: "user" | "assistant";
  content: string;
  providerUsed?: string;
  modelUsed?: string;
  latencyMs?: number;
  tokensPerSec?: number;
  originalTokens?: number;
  compressedTokens?: number;
  compressionRatio?: number;
  fallbackOccurred?: boolean;
  fallbackReason?: string;
}

export interface StrategyMeta {
  id: string;
  label: string;
  shortDesc: string;
}

export const COMBO_STRATEGIES: StrategyMeta[] = [
  { id: "PRIORITY", label: "Priority Fallback", shortDesc: "Routes sequentially down the ordered failover chain" },
  { id: "WEIGHTED", label: "Weighted Distribution", shortDesc: "Splits traffic proportionally by target weight" },
  { id: "FILL_FIRST", label: "Fill-First Quota", shortDesc: "Exhausts primary free pool before advancing" },
  { id: "ROUND_ROBIN", label: "Round Robin", shortDesc: "Cycles evenly across all healthy providers" },
  { id: "P2C", label: "Power of Two Choices", shortDesc: "Samples two healthy nodes and picks lower latency" },
  { id: "RANDOM", label: "Uniform Random", shortDesc: "Randomly distributes load across active targets" },
  { id: "LEAST_USED", label: "Least Used", shortDesc: "Prioritizes targets with the lowest request count" },
  { id: "COST_OPTIMIZED", label: "Cost Optimized", shortDesc: "Routes to zero-cost and lowest $/1M models first" },
  { id: "RESET_AWARE", label: "Reset-Aware", shortDesc: "Prioritizes pools closest to quota reset windows" },
  { id: "RESET_WINDOW", label: "Reset Window", shortDesc: "Balances bursts inside rolling RPM/TPM windows" },
  { id: "HEADROOM", label: "Max Headroom", shortDesc: "Selects provider with largest remaining free quota" },
  { id: "STRICT_RANDOM", label: "Strict Random", shortDesc: "Stateless random split without sticky caching" },
  { id: "AUTO", label: "Auto-Combo (13-Factor)", shortDesc: "Scores latency, quota, cost, cache, and reliability" },
  { id: "LKGP", label: "Last Known Good", shortDesc: "Sticks to last healthy provider until failure" },
  { id: "CONTEXT_OPTIMIZED", label: "Context Optimized", shortDesc: "Matches prompt size to 1M+ context windows" },
  { id: "CACHE_OPTIMIZED", label: "Cache Optimized", shortDesc: "Maximizes prompt prefix cache hit ratio" },
  { id: "CONTEXT_RELAY", label: "Context Relay", shortDesc: "Hands off long threads across providers seamlessly" },
  { id: "FUSION", label: "Fusion Panel", shortDesc: "Fans out in parallel and synthesizes via judge model" },
  { id: "PIPELINE", label: "Multi-Stage Pipeline", shortDesc: "Chains draft, critique, and refine models" },
];

export const FREE_TIER_POOLS = [
  { id: "pool-mistral", providerName: "Mistral AI", poolName: "La Plateforme Experiment Free", quotaString: "1B tok/mo", resetTimer: "14d 06h", usagePercent: 14 },
  { id: "pool-gemini", providerName: "Google Gemini", poolName: "AI Studio Free Tier", quotaString: "60M tok/mo", resetTimer: "18h 22m", usagePercent: 24 },
  { id: "pool-groq", providerName: "Groq LPU", poolName: "Developer Free RPM Pool", quotaString: "14.4K req/day", resetTimer: "05h 10m", usagePercent: 31 },
  { id: "pool-deepseek", providerName: "DeepSeek AI", poolName: "Community Reasoning Pool", quotaString: "5M tok/mo", resetTimer: "11d 02h", usagePercent: 18 },
];

export const STRATEGY_LABEL_MAP: Record<string, string> = Object.fromEntries(
  COMBO_STRATEGIES.map((s) => [s.id, s.label])
);
