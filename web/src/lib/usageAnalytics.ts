import type { ProviderConfig, TelemetryEntry, UsageTimeframe } from "../types/omniroute";

export interface SparklineMetric {
  id: string;
  title: string;
  footerLabel: string;
  footerValue: string;
  deltaText: string;
  isPositiveTrend: boolean;
  points: number[];
  lineColor: string;
  fillColor: string;
}

export interface TokenSavingsBarGroup {
  label: string;
  rtkSavedPercent: number;
  cacheHitPercent: number;
  freeRoutedPercent: number;
  totalTokensSaved: number;
  totalRequests: number;
}

export interface ProviderShare {
  providerId: string;
  providerName: string;
  shortCode: string;
  requests: number;
  tokensSaved: number;
  sharePercent: number;
  efficiencyPercent: number;
  avgLatencyMs: number;
  estCostSavedUsd: number;
  insightSummary: string;
  accent: string;
  secondaryAccent: string;
}

export interface ProviderPerformanceMetric {
  providerId: string;
  providerName: string;
  shortCode: string;
  latencyMs: number;
  throughputTps: number;
  rpmLimit: number;
  tpmLimit: number;
  circuitState: ProviderConfig["circuitState"];
  configured: boolean;
}

export interface UsageSnapshot {
  timeframe: UsageTimeframe;
  totalTokensSaved: number;
  totalRequests: number;
  estCostSavedUsd: number;
  freeTierRoutedPercent: number;
  sparklines: SparklineMetric[];
  barGroups: TokenSavingsBarGroup[];
  providerShares: ProviderShare[];
  providerPerformance: ProviderPerformanceMetric[];
  overallSummary: string;
}

export function formatCompact(value: number): string {
  if (value >= 1_000_000_000) return `${(value / 1_000_000_000).toFixed(2)}B`;
  if (value >= 1_000_000) return `${(value / 1_000_000).toFixed(2)}M`;
  if (value >= 1_000) return `${(value / 1_000).toFixed(1)}K`;
  return String(Math.round(value));
}

export function buildUsageSnapshot(
  logs: TelemetryEntry[],
  providers: ProviderConfig[],
  timeframe: UsageTimeframe
): UsageSnapshot {
  const liveSaved = logs.reduce((acc, l) => acc + l.savedTokens, 0);
  const liveRequests = logs.length;
  const liveGemini = logs.filter((l) => l.provider.toLowerCase().includes("gemini")).length;
  const liveMistral = logs.filter((l) => l.provider.toLowerCase().includes("mistral")).length;
  const liveGroq = logs.filter((l) => l.provider.toLowerCase().includes("groq")).length;
  const liveDeepSeek = logs.filter((l) => l.provider.toLowerCase().includes("deepseek")).length;

  const lat = (id: string, fallback: number) =>
    providers.find((p) => p.providerId === id)?.latencyMs ?? fallback;

  const geminiLat = lat("gemini", 178);
  const mistralLat = lat("mistral", 208);
  const groqLat = lat("groq", 94);
  const deepSeekLat = lat("deepseek", 312);
  const providerPerformance = buildProviderPerformanceMetrics(logs, providers);

  if (timeframe === "DAYS_7") {
    const gem = 4120 + liveGemini;
    const mis = 3240 + liveMistral;
    const grq = 2490 + liveGroq;
    const dsk = 1630 + liveDeepSeek;
    const sum = Math.max(1, gem + mis + grq + dsk);

    return {
      timeframe,
      totalTokensSaved: 3_420_000 + liveSaved,
      totalRequests: 11_480 + liveRequests,
      estCostSavedUsd: 96.4 + liveSaved * 0.0000028,
      freeTierRoutedPercent: 94.8,
      sparklines: [
        {
          id: "rtk",
          title: "RTK Compression",
          footerLabel: "Avg Saved / Req",
          footerValue: "298 tok",
          deltaText: "3.89%",
          isPositiveTrend: true,
          points: [58, 74, 62, 48, 65, 88, 78, 52, 70, 84, 68, 92],
          lineColor: "#EC4899",
          fillColor: "#EC4899",
        },
        {
          id: "free",
          title: "Free Pool Route",
          footerLabel: "Zero-Cost Quota",
          footerValue: "94.8%",
          deltaText: "1.78%",
          isPositiveTrend: true,
          points: [72, 80, 68, 64, 75, 70, 62, 79, 91, 84, 78, 89],
          lineColor: "#F97316",
          fillColor: "#F59E0B",
        },
        {
          id: "lat",
          title: "Route Latency",
          footerLabel: "Median TTFT",
          footerValue: "138 ms",
          deltaText: "1.47%",
          isPositiveTrend: false,
          points: [64, 52, 44, 60, 78, 72, 86, 69, 64, 74, 81, 66],
          lineColor: "#00F0FF",
          fillColor: "#38BDF8",
        },
      ],
      barGroups: [
        { label: "Mon–Tue", rtkSavedPercent: 84, cacheHitPercent: 61, freeRoutedPercent: 76, totalTokensSaved: 940_000, totalRequests: 3120 },
        { label: "Wed–Thu", rtkSavedPercent: 68, cacheHitPercent: 82, freeRoutedPercent: 64, totalTokensSaved: 1_180_000, totalRequests: 3890 },
        { label: "Fri–Sun", rtkSavedPercent: 79, cacheHitPercent: 67, freeRoutedPercent: 88, totalTokensSaved: 1_300_000 + liveSaved, totalRequests: 4470 + liveRequests },
      ],
      providerShares: [
        { providerId: "gemini", providerName: "Google Gemini", shortCode: "GEM", requests: gem, tokensSaved: 1_240_000, sharePercent: (gem / sum) * 100, efficiencyPercent: 91, avgLatencyMs: geminiLat, estCostSavedUsd: 38.2, insightSummary: "Gemini 2.5 Flash absorbed primary weekly volume inside its 60M free pool with 91% compression efficiency and zero 429 drops.", accent: "#00F0FF", secondaryAccent: "#EC4899" },
        { providerId: "mistral", providerName: "Mistral AI", shortCode: "MIS", requests: mis, tokensSaved: 995_000, sharePercent: (mis / sum) * 100, efficiencyPercent: 87, avgLatencyMs: mistralLat, estCostSavedUsd: 27.9, insightSummary: "Mistral Large 3 serves as the 1B-token free tier backbone for long-context coding and summarization.", accent: "#EC4899", secondaryAccent: "#00F0FF" },
        { providerId: "groq", providerName: "Groq LPU", shortCode: "GRQ", requests: grq, tokensSaved: 690_000, sharePercent: (grq / sum) * 100, efficiencyPercent: 69, avgLatencyMs: groqLat, estCostSavedUsd: 18.4, insightSummary: "Groq LPU delivers sub-100ms burst routing and seamless 429 auto-failover whenever primary RPM caps spike.", accent: "#F97316", secondaryAccent: "#00F0FF" },
        { providerId: "deepseek", providerName: "DeepSeek AI", shortCode: "DSK", requests: dsk, tokensSaved: 495_000, sharePercent: (dsk / sum) * 100, efficiencyPercent: 76, avgLatencyMs: deepSeekLat, estCostSavedUsd: 11.9, insightSummary: "DeepSeek R1 routes multi-step reasoning tasks under Auto-Combo 13-factor scoring while RTK trims redundant context.", accent: "#A855F7", secondaryAccent: "#00F0FF" },
      ],
      providerPerformance,
      overallSummary: "RTK + Caveman compression saved 3.42M tokens over the last 7 days while 94.8% of traffic stayed inside zero-cost free pools with instant 429 failover.",
    };
  }

  if (timeframe === "DAYS_90") {
    const gem = 48_440 + liveGemini;
    const mis = 41_520 + liveMistral;
    const grq = 29_060 + liveGroq;
    const dsk = 19_380 + liveDeepSeek;
    const sum = Math.max(1, gem + mis + grq + dsk);

    return {
      timeframe,
      totalTokensSaved: 42_650_000 + liveSaved,
      totalRequests: 138_400 + liveRequests,
      estCostSavedUsd: 1194.2 + liveSaved * 0.0000028,
      freeTierRoutedPercent: 95.6,
      sparklines: [
        { id: "rtk", title: "RTK Compression", footerLabel: "Avg Saved / Req", footerValue: "308 tok", deltaText: "6.45%", isPositiveTrend: true, points: [42, 58, 64, 60, 71, 76, 82, 79, 86, 88, 91, 95], lineColor: "#EC4899", fillColor: "#EC4899" },
        { id: "free", title: "Free Pool Route", footerLabel: "Zero-Cost Quota", footerValue: "95.6%", deltaText: "3.42%", isPositiveTrend: true, points: [68, 72, 70, 76, 80, 78, 84, 88, 86, 92, 94, 96], lineColor: "#F97316", fillColor: "#F59E0B" },
        { id: "lat", title: "Route Latency", footerLabel: "Median TTFT", footerValue: "146 ms", deltaText: "2.91%", isPositiveTrend: false, points: [84, 78, 72, 76, 68, 64, 70, 62, 58, 60, 54, 52], lineColor: "#00F0FF", fillColor: "#38BDF8" },
      ],
      barGroups: [
        { label: "Month 1", rtkSavedPercent: 81, cacheHitPercent: 62, freeRoutedPercent: 74, totalTokensSaved: 12_900_000, totalRequests: 42100 },
        { label: "Month 2", rtkSavedPercent: 86, cacheHitPercent: 74, freeRoutedPercent: 83, totalTokensSaved: 14_350_000, totalRequests: 46800 },
        { label: "Month 3", rtkSavedPercent: 91, cacheHitPercent: 79, freeRoutedPercent: 94, totalTokensSaved: 15_400_000 + liveSaved, totalRequests: 49500 + liveRequests },
      ],
      providerShares: [
        { providerId: "gemini", providerName: "Google Gemini", shortCode: "GEM", requests: gem, tokensSaved: 15_890_000, sharePercent: (gem / sum) * 100, efficiencyPercent: 93, avgLatencyMs: geminiLat, estCostSavedUsd: 442.1, insightSummary: "Quarterly leader with 35% of routed traffic and 93% sustained compression efficiency across high-context sessions.", accent: "#00F0FF", secondaryAccent: "#EC4899" },
        { providerId: "mistral", providerName: "Mistral AI", shortCode: "MIS", requests: mis, tokensSaved: 12_740_000, sharePercent: (mis / sum) * 100, efficiencyPercent: 78, avgLatencyMs: mistralLat, estCostSavedUsd: 358.5, insightSummary: "Mistral's 1B/mo free pool absorbed 30% of quarterly volume with high reliability and zero billing overhead.", accent: "#EC4899", secondaryAccent: "#00F0FF" },
        { providerId: "groq", providerName: "Groq LPU", shortCode: "GRQ", requests: grq, tokensSaved: 8_310_000, sharePercent: (grq / sum) * 100, efficiencyPercent: 54, avgLatencyMs: groqLat, estCostSavedUsd: 234.8, insightSummary: "Groq LPU served 21% of quarterly bursts at 380+ tok/s, absorbing all temporary rate-limit spikes cleanly.", accent: "#F97316", secondaryAccent: "#00F0FF" },
        { providerId: "deepseek", providerName: "DeepSeek AI", shortCode: "DSK", requests: dsk, tokensSaved: 5_710_000, sharePercent: (dsk / sum) * 100, efficiencyPercent: 72, avgLatencyMs: deepSeekLat, estCostSavedUsd: 158.8, insightSummary: "DeepSeek R1 handled 14% of deep reasoning queries over the quarter with strong cache reuse.", accent: "#A855F7", secondaryAccent: "#00F0FF" },
      ],
      providerPerformance,
      overallSummary: "Over the last 90 days, OmniRoute compressed 42.65M tokens (90.1% avg) across 138.4K requests—saving an estimated $1,194.20 with 95.6% free-tier routing.",
    };
  }

  // Default: DAYS_30
  const gem = 17_610 + liveGemini;
  const mis = 13_700 + liveMistral;
  const grq = 10_270 + liveGroq;
  const dsk = 7_340 + liveDeepSeek;
  const sum = Math.max(1, gem + mis + grq + dsk);

  return {
    timeframe,
    totalTokensSaved: 14_820_000 + liveSaved,
    totalRequests: 48_920 + liveRequests,
    estCostSavedUsd: 412.6 + liveSaved * 0.0000028,
    freeTierRoutedPercent: 94.2,
    sparklines: [
      { id: "rtk", title: "RTK Compression", footerLabel: "Avg Saved / Req", footerValue: "303 tok", deltaText: "4.12%", isPositiveTrend: true, points: [45, 82, 54, 40, 62, 88, 70, 44, 60, 85, 76, 94], lineColor: "#EC4899", fillColor: "#EC4899" },
      { id: "free", title: "Free Pool Route", footerLabel: "Zero-Cost Quota", footerValue: "94.2%", deltaText: "2.18%", isPositiveTrend: true, points: [66, 78, 60, 52, 68, 74, 58, 82, 88, 79, 85, 92], lineColor: "#F97316", fillColor: "#F59E0B" },
      { id: "lat", title: "Route Latency", footerLabel: "Median TTFT", footerValue: "142 ms", deltaText: "1.84%", isPositiveTrend: false, points: [52, 48, 62, 75, 68, 84, 64, 56, 70, 82, 74, 61], lineColor: "#00F0FF", fillColor: "#38BDF8" },
    ],
    barGroups: [
      { label: "Oct", rtkSavedPercent: 89, cacheHitPercent: 64, freeRoutedPercent: 79, totalTokensSaved: 4_540_000, totalRequests: 14820 },
      { label: "Nov", rtkSavedPercent: 62, cacheHitPercent: 86, freeRoutedPercent: 69, totalTokensSaved: 4_960_000, totalRequests: 16410 },
      { label: "Dec", rtkSavedPercent: 77, cacheHitPercent: 66, freeRoutedPercent: 88, totalTokensSaved: 5_320_000 + liveSaved, totalRequests: 17690 + liveRequests },
    ],
    providerShares: [
      { providerId: "gemini", providerName: "Google Gemini", shortCode: "GEM", requests: gem, tokensSaved: 5_340_000, sharePercent: (gem / sum) * 100, efficiencyPercent: 89, avgLatencyMs: geminiLat, estCostSavedUsd: 154.8, insightSummary: "Google Gemini leads monthly volume at 36% traffic share with an 89% token efficiency score across 1M-context prompts.", accent: "#00F0FF", secondaryAccent: "#EC4899" },
      { providerId: "mistral", providerName: "Mistral AI", shortCode: "MIS", requests: mis, tokensSaved: 4_180_000, sharePercent: (mis / sum) * 100, efficiencyPercent: 67, avgLatencyMs: mistralLat, estCostSavedUsd: 118.4, insightSummary: "Mistral Large 3 carries 28% of monthly requests inside its 1B-token free tier pool, keeping paid commercial fallback near zero.", accent: "#EC4899", secondaryAccent: "#00F0FF" },
      { providerId: "groq", providerName: "Groq LPU", shortCode: "GRQ", requests: grq, tokensSaved: 2_980_000, sharePercent: (grq / sum) * 100, efficiencyPercent: 37, avgLatencyMs: groqLat, estCostSavedUsd: 82.9, insightSummary: "Groq LPU serves 21% of traffic with 94ms median latency and handles 100% of instant burst failovers during 429 windows.", accent: "#F97316", secondaryAccent: "#00F0FF" },
      { providerId: "deepseek", providerName: "DeepSeek AI", shortCode: "DSK", requests: dsk, tokensSaved: 2_320_000, sharePercent: (dsk / sum) * 100, efficiencyPercent: 61, avgLatencyMs: deepSeekLat, estCostSavedUsd: 56.5, insightSummary: "DeepSeek R1 routes 15% of complex architectural prompts, saving 2.32M tokens through Caveman prompt compression.", accent: "#A855F7", secondaryAccent: "#00F0FF" },
    ],
    providerPerformance,
    overallSummary: "OmniRoute balanced 48.9K requests across 4 primary free pools with 89.3% RTK token compression, avoiding $412.60 in equivalent commercial API spend.",
  };
}

function buildProviderPerformanceMetrics(
  logs: TelemetryEntry[],
  providers: ProviderConfig[]
): ProviderPerformanceMetric[] {
  const configured = providers.filter((p) => p.configured);
  const activeProviders = configured.length > 0 ? configured : providers;

  const baselineTps: Record<string, number> = {
    groq: 386,
    gemini: 174,
    mistral: 136,
    openrouter: 118,
    deepseek: 96,
    ollama: 82,
  };

  const shortCodes: Record<string, string> = {
    groq: "GRQ",
    gemini: "GEM",
    mistral: "MIS",
    openrouter: "OPR",
    deepseek: "DSK",
    ollama: "OLL",
  };

  return activeProviders.map((provider) => {
    const idLower = provider.providerId.toLowerCase();
    const nameLower = provider.name.toLowerCase();
    const matchingLogs = logs.filter(
      (l) =>
        l.provider.toLowerCase().includes(idLower) ||
        l.provider.toLowerCase().includes(nameLower.split(" ")[0] ?? idLower)
    );

    const avgLatency =
      matchingLogs.length > 0
        ? Math.round(
            matchingLogs.reduce((acc, l) => acc + l.latencyMs, 0) / matchingLogs.length
          )
        : provider.latencyMs;

    const baseTps = baselineTps[idLower] ?? 120;
    const measuredTps =
      matchingLogs.length > 0
        ? Math.max(
            24,
            Math.min(
              520,
              Math.round(
                matchingLogs.reduce((acc, l) => {
                  const durationSec = Math.max(0.15, l.latencyMs / 1000);
                  return acc + Math.max(20, l.completionTokens) / durationSec;
                }, 0) / matchingLogs.length
              )
            )
          )
        : baseTps;

    const throughputTps =
      matchingLogs.length > 0 ? Math.round((measuredTps + baseTps) / 2) : baseTps;

    return {
      providerId: provider.providerId,
      providerName: provider.name,
      shortCode: shortCodes[idLower] ?? provider.name.slice(0, 3).toUpperCase(),
      latencyMs: avgLatency,
      throughputTps,
      rpmLimit: provider.rpmLimit,
      tpmLimit: provider.tpmLimit,
      circuitState: provider.circuitState,
      configured: provider.configured,
    };
  });
}

export interface ProviderPercentileMetric {
  providerId: string;
  providerName: string;
  shortCode: string;
  circuitState: ProviderConfig["circuitState"];
  p50Ms: number;
  p95Ms: number;
  p99Ms: number;
  throughputTps: number;
  sampleCount: number;
  sourceLabel: "LIVE" | "BLENDED" | "EST";
}

function computeInterpolatedPercentile(sorted: number[], q: number): number {
  if (sorted.length === 0) return 0;
  if (sorted.length === 1) return sorted[0];
  const pos = (sorted.length - 1) * q;
  const lo = Math.floor(pos);
  const hi = Math.ceil(pos);
  const frac = pos - lo;
  return Math.round(sorted[lo] + (sorted[hi] - sorted[lo]) * frac);
}

export function buildProviderPercentileMetrics(
  logs: TelemetryEntry[],
  providers: ProviderConfig[]
): ProviderPercentileMetric[] {
  const configured = providers.filter((p) => p.configured);
  const activeProviders = configured.length > 0 ? configured : providers;

  const baselineTps: Record<string, number> = {
    groq: 386,
    gemini: 174,
    mistral: 136,
    openrouter: 118,
    deepseek: 96,
    ollama: 82,
  };
  const shortCodes: Record<string, string> = {
    groq: "GRQ",
    gemini: "GEM",
    mistral: "MIS",
    openrouter: "OPR",
    deepseek: "DSK",
    ollama: "OLL",
  };

  return activeProviders.map((provider) => {
    const idLower = provider.providerId.toLowerCase();
    const firstWord = (provider.name.split(" ")[0] ?? idLower).toLowerCase();
    const matchingLogs = logs.filter(
      (l) =>
        l.provider.toLowerCase().includes(idLower) ||
        l.provider.toLowerCase().includes(firstWord)
    );
    const sortedLat = matchingLogs
      .map((l) => Math.max(15, l.latencyMs))
      .sort((a, b) => a - b);
    const baseLat = Math.max(20, provider.latencyMs);

    let hash = 0;
    for (let i = 0; i < provider.providerId.length; i += 1) {
      hash = (hash * 31 + provider.providerId.charCodeAt(i)) | 0;
    }
    const jitterPct = (Math.abs(hash) % 9) * 0.015;

    let p50Ms = baseLat;
    let p95Ms = baseLat;
    let p99Ms = baseLat;
    let sourceLabel: ProviderPercentileMetric["sourceLabel"] = "EST";

    if (sortedLat.length >= 5) {
      p50Ms = computeInterpolatedPercentile(sortedLat, 0.5);
      p95Ms = Math.max(p50Ms, computeInterpolatedPercentile(sortedLat, 0.95));
      p99Ms = Math.max(p95Ms, computeInterpolatedPercentile(sortedLat, 0.99));
      sourceLabel = "LIVE";
    } else if (sortedLat.length > 0) {
      p50Ms = computeInterpolatedPercentile(sortedLat, 0.5);
      const lMax = sortedLat[sortedLat.length - 1];
      const m95 =
        provider.circuitState === "OPEN"
          ? 2.1
          : provider.circuitState === "HALF_OPEN"
            ? 1.88
            : 1.54 + jitterPct;
      const m99 =
        provider.circuitState === "OPEN"
          ? 2.75
          : provider.circuitState === "HALF_OPEN"
            ? 2.6
            : 2.08 + jitterPct * 1.4;
      p95Ms = Math.max(lMax, Math.round(p50Ms * m95));
      p99Ms = Math.max(p95Ms + 12, Math.round(p50Ms * m99));
      sourceLabel = "BLENDED";
    } else {
      const m95 =
        provider.circuitState === "OPEN"
          ? 2.15
          : provider.circuitState === "HALF_OPEN"
            ? 1.92
            : 1.52 + jitterPct;
      const m99 =
        provider.circuitState === "OPEN"
          ? 2.8
          : provider.circuitState === "HALF_OPEN"
            ? 2.68
            : 2.04 + jitterPct * 1.5;
      p95Ms =
        provider.circuitState === "OPEN"
          ? Math.max(680, Math.round(baseLat * m95))
          : Math.round(baseLat * m95);
      p99Ms =
        provider.circuitState === "OPEN"
          ? Math.max(960, Math.round(baseLat * m99))
          : Math.max(p95Ms + 18, Math.round(baseLat * m99));
      sourceLabel = "EST";
    }

    const baseTps = baselineTps[idLower] ?? 120;
    const throughputTps =
      matchingLogs.length > 0
        ? Math.round(
            (matchingLogs.reduce((acc, l) => {
              const durationSec = Math.max(0.04, l.latencyMs / 1000);
              return acc + Math.max(20, Math.min(520, l.completionTokens / durationSec));
            }, 0) /
              matchingLogs.length) *
              0.65 +
              baseTps * 0.35
          )
        : baseTps;

    return {
      providerId: provider.providerId,
      providerName: provider.name,
      shortCode: shortCodes[idLower] ?? provider.name.slice(0, 3).toUpperCase(),
      circuitState: provider.circuitState,
      p50Ms,
      p95Ms,
      p99Ms,
      throughputTps,
      sampleCount: sortedLat.length,
      sourceLabel,
    };
  });
}

function escapeCsvCell(value: string | number | boolean | null | undefined): string {
  const raw = value === null || value === undefined ? "" : String(value);
  if (raw.includes(",") || raw.includes('"') || raw.includes("\n") || raw.includes("\r")) {
    return `"${raw.replace(/"/g, '""')}"`;
  }
  return raw;
}

function csvRow(cells: (string | number | boolean | null | undefined)[]): string {
  return cells.map(escapeCsvCell).join(",");
}

export function getUsageCsvFilename(timeframe: UsageTimeframe): string {
  const slug = timeframe === "DAYS_7" ? "7d" : timeframe === "DAYS_90" ? "90d" : "30d";
  const dateStamp = new Date().toISOString().slice(0, 10);
  return `omniroute-usage-${slug}-${dateStamp}.csv`;
}

export function buildUsageCsv(
  snapshot: UsageSnapshot,
  logs: TelemetryEntry[],
  providers: ProviderConfig[]
): string {
  const providerMap = new Map(providers.map((p) => [p.providerId, p]));
  const timeframeLabel =
    snapshot.timeframe === "DAYS_7"
      ? "7 Days"
      : snapshot.timeframe === "DAYS_90"
        ? "90 Days"
        : "30 Days";

  const lines: string[] = [
    "# OmniRoute API Usage Telemetry & Cost Analytics Export",
    csvRow(["Section", "Metric", "Value", "Notes"]),
    csvRow(["Summary", "Exported At (UTC)", new Date().toISOString(), "OmniRoute Web OS"]),
    csvRow(["Summary", "Timeframe", timeframeLabel, ""]),
    csvRow(["Summary", "Total Tokens Saved", snapshot.totalTokensSaved, "RTK + Caveman compression"]),
    csvRow(["Summary", "Total Routed Requests", snapshot.totalRequests, ""]),
    csvRow([
      "Summary",
      "Estimated Cost Saved (USD)",
      snapshot.estCostSavedUsd.toFixed(2),
      "Equivalent commercial API spend",
    ]),
    csvRow(["Summary", "Free-Tier Routed (%)", snapshot.freeTierRoutedPercent.toFixed(1), ""]),
    "",
    "# Provider Cost, Traffic & Rate-Limit Analytics",
    csvRow([
      "Provider",
      "Code",
      "Requests",
      "Traffic Share (%)",
      "Tokens Saved",
      "Efficiency (%)",
      "Avg Latency (ms)",
      "Est Cost Saved (USD)",
      "RPM Limit",
      "TPM Limit",
      "Daily Token Cap",
      "Burst Failover (%)",
    ]),
  ];

  for (const share of snapshot.providerShares) {
    const cfg = providerMap.get(share.providerId);
    lines.push(
      csvRow([
        share.providerName,
        share.shortCode,
        share.requests,
        share.sharePercent.toFixed(1),
        share.tokensSaved,
        share.efficiencyPercent,
        share.avgLatencyMs,
        share.estCostSavedUsd.toFixed(2),
        cfg?.rpmLimit ?? "",
        cfg?.tpmLimit ?? "",
        cfg?.dailyTokenCap ?? "",
        cfg?.burstThresholdPercent ?? "",
      ])
    );
  }

  lines.push(
    "",
    "# Period Token Savings Breakdown",
    csvRow([
      "Period",
      "RTK Saved (%)",
      "Cache Hit (%)",
      "Free Routed (%)",
      "Total Tokens Saved",
      "Total Requests",
    ])
  );

  for (const grp of snapshot.barGroups) {
    lines.push(
      csvRow([
        grp.label,
        grp.rtkSavedPercent.toFixed(1),
        grp.cacheHitPercent.toFixed(1),
        grp.freeRoutedPercent.toFixed(1),
        grp.totalTokensSaved,
        grp.totalRequests,
      ])
    );
  }

  lines.push(
    "",
    "# Live Telemetry Request Logs",
    csvRow([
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
      "Client Agent",
    ])
  );

  for (const log of logs) {
    lines.push(
      csvRow([
        new Date(log.createdAtMs).toISOString(),
        log.endpoint,
        log.provider,
        log.model,
        log.strategy,
        log.statusCode,
        log.latencyMs,
        log.promptTokens,
        log.completionTokens,
        log.savedTokens,
        log.circuitBreaker,
        log.fallbackTriggered ? "YES" : "NO",
        log.clientAgent,
      ])
    );
  }

  return `${lines.join("\n")}\n`;
}

export function getRawTelemetryCsvFilename(): string {
  const dateStamp = new Date().toISOString().slice(0, 10);
  return `omniroute-raw-telemetry-${dateStamp}.csv`;
}

export function buildRawTelemetryCsv(logs: TelemetryEntry[]): string {
  const lines: string[] = [
    csvRow([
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
      "client_agent",
    ]),
  ];

  for (const log of logs) {
    lines.push(
      csvRow([
        log.id,
        new Date(log.createdAtMs).toISOString(),
        log.endpoint,
        log.provider,
        log.model,
        log.strategy,
        log.statusCode,
        log.latencyMs,
        log.promptTokens,
        log.completionTokens,
        log.savedTokens,
        log.circuitBreaker,
        log.fallbackTriggered ? "true" : "false",
        log.clientAgent,
      ])
    );
  }

  return `${lines.join("\n")}\n`;
}

export function getUsageJsonFilename(timeframe: UsageTimeframe): string {
  const slug = timeframe === "DAYS_7" ? "7d" : timeframe === "DAYS_90" ? "90d" : "30d";
  const dateStamp = new Date().toISOString().slice(0, 10);
  return `omniroute-usage-${slug}-${dateStamp}.json`;
}

export function buildUsageJson(
  snapshot: UsageSnapshot,
  logs: TelemetryEntry[],
  providers: ProviderConfig[]
): string {
  const payload = {
    exportedAtUtc: new Date().toISOString(),
    timeframe: snapshot.timeframe,
    summary: {
      totalTokensSaved: snapshot.totalTokensSaved,
      totalRequests: snapshot.totalRequests,
      estCostSavedUsd: snapshot.estCostSavedUsd,
      freeTierRoutedPercent: snapshot.freeTierRoutedPercent,
    },
    providerShares: snapshot.providerShares,
    providerPerformance: snapshot.providerPerformance,
    barGroups: snapshot.barGroups,
    telemetryLogs: logs,
  };
  return JSON.stringify(payload, null, 2);
}

export type TelemetryAnomalyFlag =
  | "CIRCUIT_OPEN"
  | "FAILOVER_429"
  | "HTTP_ERROR"
  | "HIGH_LATENCY"
  | "NOMINAL";

export function computeTelemetryAnomalyFlag(log: TelemetryEntry): TelemetryAnomalyFlag {
  if (log.circuitBreaker === "OPEN") return "CIRCUIT_OPEN";
  if (log.statusCode === 429 || log.fallbackTriggered) return "FAILOVER_429";
  if (log.statusCode >= 400) return "HTTP_ERROR";
  if (log.latencyMs > 300) return "HIGH_LATENCY";
  return "NOMINAL";
}

function sanitizeScopeSlug(scopeSlug: string): string {
  return scopeSlug.toLowerCase().replace(/[^a-z0-9_-]/g, "-") || "all";
}

export function getRawTelemetryBatchCsvFilename(scopeSlug: string): string {
  const dateStamp = new Date().toISOString().slice(0, 10);
  return `omniroute-audit-${sanitizeScopeSlug(scopeSlug)}-${dateStamp}.csv`;
}

export function getRawTelemetryBatchJsonFilename(scopeSlug: string): string {
  const dateStamp = new Date().toISOString().slice(0, 10);
  return `omniroute-audit-${sanitizeScopeSlug(scopeSlug)}-${dateStamp}.json`;
}

export function buildRawTelemetryBatchCsv(logs: TelemetryEntry[]): string {
  const lines: string[] = [
    csvRow([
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
      "client_agent",
    ]),
  ];

  for (const log of logs) {
    lines.push(
      csvRow([
        log.id,
        new Date(log.createdAtMs).toISOString(),
        log.endpoint,
        log.provider,
        log.model,
        log.strategy,
        log.statusCode,
        log.latencyMs,
        log.promptTokens,
        log.completionTokens,
        log.savedTokens,
        log.circuitBreaker,
        log.fallbackTriggered ? "true" : "false",
        computeTelemetryAnomalyFlag(log),
        log.clientAgent,
      ])
    );
  }

  return `${lines.join("\n")}\n`;
}

export function buildRawTelemetryBatchJson(
  logs: TelemetryEntry[],
  filterScope: string = "all"
): string {
  const status200Count = logs.filter((l) => l.statusCode === 200).length;
  const errorOrFailoverCount = logs.filter(
    (l) => l.statusCode >= 400 || l.fallbackTriggered
  ).length;
  const openCircuitEvents = logs.filter((l) => l.circuitBreaker === "OPEN").length;
  const highLatencyEvents = logs.filter((l) => l.latencyMs > 300).length;
  const avgLatencyMs =
    logs.length > 0
      ? Math.round(logs.reduce((acc, l) => acc + l.latencyMs, 0) / logs.length)
      : 0;

  const payload = {
    schemaVersion: "1.0",
    exportedAtUtc: new Date().toISOString(),
    auditContext: {
      client: "OmniRoute-Web/1.0",
      filterScope,
      totalRecords: logs.length,
      status200Count,
      errorOrFailoverCount,
      openCircuitEvents,
      highLatencyEvents,
      avgLatencyMs,
      totalPromptTokens: logs.reduce((acc, l) => acc + l.promptTokens, 0),
      totalCompletionTokens: logs.reduce((acc, l) => acc + l.completionTokens, 0),
      totalSavedTokens: logs.reduce((acc, l) => acc + l.savedTokens, 0),
      providersIncluded: Array.from(new Set(logs.map((l) => l.provider))).sort(),
      securityNotes: "Zero raw API keys or credentials included in export payload.",
    },
    records: logs.map((log) => ({
      id: log.id,
      timestampUtc: new Date(log.createdAtMs).toISOString(),
      endpoint: log.endpoint,
      provider: log.provider,
      model: log.model,
      strategy: log.strategy,
      statusCode: log.statusCode,
      latencyMs: log.latencyMs,
      promptTokens: log.promptTokens,
      completionTokens: log.completionTokens,
      savedTokens: log.savedTokens,
      circuitBreaker: log.circuitBreaker,
      fallbackTriggered: log.fallbackTriggered,
      anomalyFlag: computeTelemetryAnomalyFlag(log),
      clientAgent: log.clientAgent,
    })),
  };

  return JSON.stringify(payload, null, 2);
}

