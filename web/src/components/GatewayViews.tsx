import { useState, useEffect, type FormEvent } from "react";
import {
  Activity,
  AlertTriangle,
  ArrowRight,
  BarChart3,
  Check,
  CheckCircle2,
  Cpu,
  Download,
  Gauge,
  KeyRound,
  Plus,
  RefreshCw,
  Search,
  Send,
  SlidersHorizontal,
  Trash2,
  Zap,
} from "lucide-react";
import { useCountUp } from "../hooks/useCountUp";
import {
  buildRawTelemetryCsv,
  getRawTelemetryCsvFilename,
} from "../lib/usageAnalytics";
import {
  COMBO_STRATEGIES,
  FREE_TIER_POOLS,
  STRATEGY_LABEL_MAP,
  type ChatMessage,
  type ComboConfig,
  type ComboTarget,
  type ProviderCategory,
  type ProviderConfig,
  type ProviderRateLimits,
  type TelemetryEntry,
  type UserWorkspace,
} from "../types/omniroute";

export function DashboardView({
  workspace,
  providers,
  activeCombo,
  logs,
  onToggle429,
  onResetCircuits,
  onNavigateUsage,
  onNavigatePlayground,
}: {
  workspace: UserWorkspace;
  providers: ProviderConfig[];
  activeCombo: ComboConfig | undefined;
  logs: TelemetryEntry[];
  onToggle429: () => void;
  onResetCircuits: () => void;
  onNavigateUsage: () => void;
  onNavigatePlayground: () => void;
}) {
  const totalSaved = logs.reduce((acc, l) => acc + l.savedTokens, 0);
  const openCircuits = providers.filter((p) => p.circuitState === "OPEN").length;
  const activeProviders = providers.filter((p) => p.configured);
  const latencyPool = activeProviders.length > 0 ? activeProviders : providers;
  const avgRouteTtft =
    latencyPool.length > 0
      ? Math.round(
          latencyPool.reduce((acc, p) => acc + p.latencyMs, 0) / latencyPool.length
        )
      : 142;

  const animatedBudgetBillions = useCountUp(1.53, 900);
  const animatedUsedMillions = useCountUp(197.8, 900);
  const animatedUsagePercent = useCountUp(12.9, 900);
  const animatedTokensSaved = useCountUp(totalSaved + 12450, 900);
  const animatedHealthyCount = useCountUp(
    openCircuits === 0 ? providers.length : openCircuits,
    700
  );
  const animatedAvgTtft = useCountUp(avgRouteTtft, 850);

  return (
    <div className="space-y-6">
      <div>
        <div className="flex items-center gap-2 text-xs font-bold tracking-wider text-[#10B981]">
          <span className="h-2 w-2 rounded-full bg-[#10B981] animate-pulse" />
          GATEWAY OPERATIONAL · FIREBASE FREE TIER SYNCED
        </div>
        <h1 className="text-2xl sm:text-3xl font-extrabold text-[#F1F5F9] mt-0.5">
          OmniRoute Gateway Overview
        </h1>
      </div>

      <LatencyThresholdAlertBanner
        providers={providers}
        onResetCircuits={onResetCircuits}
      />

      {/* Free Tokens Budget Card */}
      <div className="rounded-2xl bg-[#131927] border border-[#00F0FF]/50 p-6 shadow-lg shadow-[#00F0FF]/5">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <div className="text-xs font-bold text-[#64748B] tracking-wider">
              TOTAL FREE POOL BUDGET
            </div>
            <div className="text-3xl sm:text-4xl font-extrabold font-mono text-[#00F0FF] mt-1">
              ~{animatedBudgetBillions.toFixed(2)} Billion
            </div>
            <div className="text-xs text-[#94A3B8] mt-1">
              Free Tokens / Month (43 Pools / 516 Models)
            </div>
          </div>
          <span className="px-3 py-1 rounded-lg bg-[#00F0FF]/15 text-[#00F0FF] text-xs font-bold">
            Zero Cost
          </span>
        </div>

        <div className="mt-5">
          <div className="flex justify-between text-xs mb-1.5">
            <span className="text-[#94A3B8]">Monthly Usage Aggregation</span>
            <span className="font-mono text-[#F1F5F9]">
              {animatedUsedMillions.toFixed(1)}M / 1.53B ({animatedUsagePercent.toFixed(1)}%)
            </span>
          </div>
          <div className="h-2.5 rounded-full bg-[#1B2335] overflow-hidden">
            <div
              className="h-full rounded-full bg-gradient-to-r from-[#00F0FF] to-[#A855F7]"
              style={{ width: `${Math.min(100, animatedUsagePercent)}%` }}
            />
          </div>
        </div>
      </div>

      {/* Live Stats Row */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <KpiCard
          label="RTK TOKENS SAVED"
          value={`${Math.round(animatedTokensSaved).toLocaleString()} tok`}
          sub="~89.3% avg compression"
          accent="text-[#10B981]"
        />
        <KpiCard
          label="CIRCUIT HEALTH"
          value={
            openCircuits === 0
              ? `${Math.round(animatedHealthyCount)}/${providers.length} OK`
              : `${Math.round(animatedHealthyCount)} TRIPPED`
          }
          sub={openCircuits === 0 ? "All breakers closed" : "Auto-failover active"}
          accent={openCircuits === 0 ? "text-[#00F0FF]" : "text-[#EF4444]"}
        />
        <KpiCard
          label="AVG ROUTE TTFT"
          value={`${Math.round(animatedAvgTtft)} ms`}
          sub="Sub-second edge stream"
          accent="text-[#A855F7]"
        />
      </div>

      {/* Analytics Shortcut + 429 Failover Control */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <button
          type="button"
          onClick={onNavigateUsage}
          className="text-left rounded-2xl bg-[#131927] hover:bg-[#1B2335]/70 border border-[#EC4899]/40 p-5 flex items-center justify-between gap-4 transition cursor-pointer"
        >
          <div className="flex items-center gap-3.5">
            <div className="h-11 w-11 rounded-xl bg-[#00F0FF]/15 flex items-center justify-center shrink-0">
              <BarChart3 className="w-5 h-5 text-[#00F0FF]" />
            </div>
            <div>
              <div className="text-sm font-bold text-[#F1F5F9]">
                API Usage &amp; Traffic Analytics
              </div>
              <div className="text-xs text-[#94A3B8] mt-0.5">
                Open Dashboard analytics, sparklines, rose pie &amp; CSV export
              </div>
            </div>
          </div>
          <ArrowRight className="w-5 h-5 text-[#00F0FF] shrink-0" />
        </button>

        <div
          className={`rounded-2xl bg-[#131927] border p-5 ${
            workspace.simulate429 ? "border-[#EF4444]/60" : "border-[#243047]"
          }`}
        >
          <div className="flex items-center justify-between gap-4">
            <div>
              <div className="flex items-center gap-2 text-sm font-bold text-[#F1F5F9]">
                <Zap
                  className={`w-4 h-4 ${
                    workspace.simulate429 ? "text-[#EF4444]" : "text-[#F59E0B]"
                  }`}
                />
                Simulate Upstream 429 Rate Limit
              </div>
              <p className="text-xs text-[#94A3B8] mt-1">
                {workspace.simulate429
                  ? "Primary trips to OPEN and fails over cleanly (synced with Android)."
                  : "Test transparent failover to secondary provider without dropping requests."}
              </p>
            </div>
            <button
              type="button"
              onClick={onToggle429}
              className={`px-3.5 py-2 rounded-xl text-xs font-bold transition cursor-pointer shrink-0 ${
                workspace.simulate429
                  ? "bg-[#EF4444] text-white"
                  : "bg-[#1B2335] text-[#CBD5E1] border border-[#243047]"
              }`}
            >
              {workspace.simulate429 ? "429 ON" : "429 OFF"}
            </button>
          </div>

          {(openCircuits > 0 || workspace.simulate429) && (
            <button
              type="button"
              onClick={onResetCircuits}
              className="mt-3 w-full inline-flex items-center justify-center gap-2 rounded-xl border border-[#10B981]/50 text-[#10B981] hover:bg-[#10B981]/10 py-2 text-xs font-bold cursor-pointer"
            >
              <RefreshCw className="w-3.5 h-3.5" />
              Reset All Circuit Breakers to CLOSED
            </button>
          )}
        </div>
      </div>

      {/* Active Combo Card */}
      {activeCombo && (
        <div className="rounded-2xl bg-[#131927] border border-[#A855F7]/60 p-5">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <div>
              <div className="text-[11px] font-bold text-[#A855F7] tracking-wider">
                ACTIVE ROUTING COMBO
              </div>
              <h2 className="text-lg font-bold text-[#F1F5F9] mt-0.5">{activeCombo.name}</h2>
              <p className="text-xs text-[#94A3B8]">{activeCombo.description}</p>
            </div>
            <button
              type="button"
              onClick={onNavigatePlayground}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#A855F7] hover:bg-[#9333EA] text-white text-xs font-bold cursor-pointer"
            >
              Test in Playground <ArrowRight className="w-4 h-4" />
            </button>
          </div>

          <div className="mt-4 pt-4 border-t border-[#243047] grid grid-cols-1 sm:grid-cols-3 gap-2.5">
            {activeCombo.targets.map((t, idx) => (
              <div
                key={`${t.providerId}-${idx}`}
                className="rounded-xl bg-[#1B2335] px-3.5 py-2.5"
              >
                <div className="text-xs font-bold text-[#F1F5F9]">
                  #{idx + 1} {t.providerName}
                </div>
                <div className="text-[11px] font-mono text-[#00F0FF] mt-0.5">{t.modelId}</div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Free Tier Pools */}
      <div>
        <div className="flex items-center justify-between mb-3">
          <h2 className="text-base font-bold text-[#F1F5F9]">Free Tiers Pool Tracker</h2>
          <span className="text-xs text-[#64748B]">Shared across Web &amp; Android</span>
        </div>
        <div className="grid grid-cols-1 md:grid-cols-2 gap-3.5">
          {FREE_TIER_POOLS.map((pool) => (
            <FreePoolCard key={pool.id} pool={pool} />
          ))}
        </div>
      </div>
    </div>
  );
}

function FreePoolCard({ pool }: { pool: (typeof FREE_TIER_POOLS)[number] }) {
  const animatedUsage = useCountUp(pool.usagePercent, 850);
  return (
    <div className="rounded-xl bg-[#131927] border border-[#243047] p-4 space-y-2.5">
      <div className="flex items-center justify-between">
        <div>
          <div className="text-sm font-bold text-[#F1F5F9]">{pool.providerName}</div>
          <div className="text-xs text-[#64748B]">{pool.poolName}</div>
        </div>
        <span className="px-2 py-1 rounded-md bg-[#10B981]/15 text-[#10B981] text-[11px] font-mono font-bold">
          {pool.quotaString}
        </span>
      </div>
      <div className="flex justify-between text-[11px] text-[#94A3B8]">
        <span>Reset in: {pool.resetTimer}</span>
        <span className="font-mono">{Math.round(animatedUsage)}% utilized</span>
      </div>
      <div className="h-1.5 rounded-full bg-[#1B2335] overflow-hidden">
        <div
          className="h-full rounded-full bg-[#00F0FF]"
          style={{ width: `${Math.min(100, animatedUsage)}%` }}
        />
      </div>
    </div>
  );
}

export function ProvidersView({
  providers,
  onPing,
  onSaveKeyMask,
  onSaveRateLimits,
}: {
  providers: ProviderConfig[];
  onPing: (providerId: string) => void;
  onSaveKeyMask: (providerId: string, rawKey: string) => void;
  onSaveRateLimits: (providerId: string, limits: ProviderRateLimits) => void;
}) {
  const [search, setSearch] = useState("");
  const [category, setCategory] = useState<ProviderCategory | "ALL">("ALL");
  const [editing, setEditing] = useState<ProviderConfig | null>(null);
  const [keyInput, setKeyInput] = useState("");
  const [editingLimits, setEditingLimits] = useState<ProviderConfig | null>(null);
  const [rpmInput, setRpmInput] = useState("60");
  const [tpmInput, setTpmInput] = useState("500000");
  const [dailyCapInput, setDailyCapInput] = useState("5000000");
  const [burstInput, setBurstInput] = useState(85);

  const parsedRpm = Number(rpmInput);
  const parsedTpm = Number(tpmInput);
  const parsedDaily = Number(dailyCapInput);
  const rpmInvalid = !Number.isInteger(parsedRpm) || parsedRpm < 1 || parsedRpm > 100_000;
  const tpmInvalid = !Number.isInteger(parsedTpm) || parsedTpm < 1_000 || parsedTpm > 100_000_000;
  const dailyInvalid =
    !Number.isInteger(parsedDaily) || parsedDaily < 10_000 || parsedDaily > 1_000_000_000;
  const rateLimitsValid = !rpmInvalid && !tpmInvalid && !dailyInvalid;

  function openRateLimitsModal(p: ProviderConfig) {
    setEditingLimits(p);
    setRpmInput(String(p.rpmLimit));
    setTpmInput(String(p.tpmLimit));
    setDailyCapInput(String(p.dailyTokenCap));
    setBurstInput(p.burstThresholdPercent);
  }

  const filtered = providers.filter((p) => {
    const matchCat = category === "ALL" || p.category === category;
    const q = search.trim().toLowerCase();
    const matchQuery =
      !q ||
      p.name.toLowerCase().includes(q) ||
      p.models.some((m) => m.name.toLowerCase().includes(q));
    return matchCat && matchQuery;
  });

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-extrabold text-[#F1F5F9]">Provider Catalog</h1>
          <p className="text-xs text-[#94A3B8]">
            Manage free pools, circuit breaker states, and masked API key indicators
          </p>
        </div>
        <span className="px-3 py-1.5 rounded-xl bg-[#00F0FF]/15 text-[#00F0FF] text-xs font-bold">
          {filtered.length} Active Nodes
        </span>
      </div>

      <div className="flex flex-col sm:flex-row gap-3">
        <div className="relative flex-1">
          <Search className="w-4 h-4 text-[#64748B] absolute left-3.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search providers or models (Gemini, Groq, Mistral, Ollama)..."
            className="w-full rounded-xl bg-[#131927] border border-[#243047] pl-10 pr-4 py-2.5 text-sm text-[#F1F5F9] placeholder-[#64748B] focus:outline-none focus:border-[#00F0FF]"
          />
        </div>
        <div className="flex flex-wrap gap-2">
          {(
            [
              ["ALL", "All"],
              ["FREE_TIER", "Free Tier"],
              ["OPEN_SOURCE", "Open Source"],
              ["LOCAL", "Local"],
            ] as const
          ).map(([id, label]) => (
            <button
              key={id}
              type="button"
              onClick={() => setCategory(id)}
              className={`px-3 py-2 rounded-xl text-xs font-semibold cursor-pointer transition ${
                category === id
                  ? "bg-[#00F0FF] text-[#0B0F19]"
                  : "bg-[#131927] border border-[#243047] text-[#94A3B8] hover:text-[#F1F5F9]"
              }`}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {filtered.map((p) => (
          <div
            key={p.providerId}
            className={`rounded-2xl bg-[#131927] border p-5 flex flex-col justify-between gap-4 ${
              p.circuitState === "OPEN" ? "border-[#EF4444]/60" : "border-[#243047]"
            }`}
          >
            <div>
              <div className="flex items-start justify-between gap-2">
                <div>
                  <h3 className="text-base font-bold text-[#F1F5F9]">{p.name}</h3>
                  <div className="text-[11px] font-semibold text-[#00F0FF]">{p.category}</div>
                </div>
                <CircuitChip state={p.circuitState} />
              </div>

              <p className="text-xs text-[#94A3B8] mt-2">{p.description}</p>

              <div className="flex items-center justify-between mt-3 text-xs font-mono">
                <span className="text-[#10B981] font-bold">{p.latencyMs} ms</span>
                <span className="px-2 py-0.5 rounded bg-[#1B2335] text-[#CBD5E1]">
                  {p.freeTokensQuota}
                </span>
              </div>

              <div className="flex flex-wrap gap-1.5 mt-3">
                {p.models.map((m) => (
                  <span
                    key={m.id}
                    className="px-2 py-0.5 rounded bg-[#0E1320] border border-[#243047] text-[10px] font-mono text-[#CBD5E1]"
                  >
                    {m.name}
                  </span>
                ))}
              </div>

              {/* Rate-Limiting Threshold Summary */}
              <div className="mt-3 rounded-xl bg-[#0E1320] border border-[#243047]/80 px-3 py-2 flex flex-wrap items-center gap-x-2.5 gap-y-1 text-[11px] font-mono">
                <Gauge className="w-3.5 h-3.5 text-[#00F0FF] shrink-0" />
                <span className="text-[#F1F5F9] font-semibold">{formatRateCompact(p.rpmLimit)} RPM</span>
                <span className="text-[#64748B]">·</span>
                <span className="text-[#F1F5F9] font-semibold">{formatRateCompact(p.tpmLimit)} TPM</span>
                <span className="text-[#64748B]">·</span>
                <span className="text-[#94A3B8]">{formatRateCompact(p.dailyTokenCap)}/day</span>
                <span className="text-[#64748B]">·</span>
                <span className="text-[#F59E0B] font-semibold">Failover @ {p.burstThresholdPercent}%</span>
              </div>
            </div>

            <div className="pt-3 border-t border-[#243047] flex flex-wrap items-center justify-between gap-2">
              <span className="text-[11px] font-mono text-[#64748B]">
                {p.configured ? p.keyMask || "Configured" : "Not configured"}
              </span>
              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  onClick={() => openRateLimitsModal(p)}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[#A855F7]/50 text-[#A855F7] hover:bg-[#A855F7]/10 text-xs font-semibold cursor-pointer"
                >
                  <SlidersHorizontal className="w-3.5 h-3.5" />
                  Rate Limits
                </button>
                <button
                  type="button"
                  onClick={() => onPing(p.providerId)}
                  className="px-3 py-1.5 rounded-lg border border-[#00F0FF]/40 text-[#00F0FF] hover:bg-[#00F0FF]/10 text-xs font-semibold cursor-pointer"
                >
                  Ping
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setEditing(p);
                    setKeyInput("");
                  }}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[#1B2335] hover:bg-[#243047] text-[#F1F5F9] text-xs font-semibold cursor-pointer"
                >
                  <KeyRound className="w-3.5 h-3.5 text-[#00F0FF]" />
                  {p.configured ? "Manage Key" : "Set Key"}
                </button>
              </div>
            </div>
          </div>
        ))}
      </div>

      {editing && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-md rounded-2xl bg-[#131927] border border-[#243047] p-6 space-y-4">
            <h3 className="text-lg font-bold text-[#F1F5F9]">Configure {editing.name}</h3>
            <p className="text-xs text-[#94A3B8]">
              For zero-trust security, only a masked hint (e.g.{" "}
              <code className="text-[#00F0FF]">sk-••••4f2a</code>) is synced to Firestore—raw keys
              are never stored in cloud documents.
            </p>
            <input
              type="password"
              value={keyInput}
              onChange={(e) => setKeyInput(e.target.value)}
              placeholder="Paste API key (leave blank to clear)..."
              className="w-full rounded-xl bg-[#0E1320] border border-[#243047] px-3.5 py-2.5 text-sm text-[#F1F5F9] focus:outline-none focus:border-[#00F0FF]"
            />
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setEditing(null)}
                className="px-4 py-2 rounded-xl text-xs text-[#94A3B8] hover:text-[#F1F5F9] cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  onSaveKeyMask(editing.providerId, keyInput);
                  setEditing(null);
                }}
                className="px-4 py-2 rounded-xl bg-[#00F0FF] text-[#0B0F19] text-xs font-bold cursor-pointer"
              >
                Save &amp; Sync
              </button>
            </div>
          </div>
        </div>
      )}

      {editingLimits && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (!rateLimitsValid) return;
              onSaveRateLimits(editingLimits.providerId, {
                rpmLimit: parsedRpm,
                tpmLimit: parsedTpm,
                dailyTokenCap: parsedDaily,
                burstThresholdPercent: burstInput,
              });
              setEditingLimits(null);
            }}
            className="w-full max-w-md rounded-2xl bg-[#131927] border border-[#243047] p-6 space-y-4"
          >
            <div>
              <div className="text-[11px] font-bold tracking-wider text-[#00F0FF]">
                PER-PROVIDER RATE LIMITING
              </div>
              <h3 className="text-lg font-bold text-[#F1F5F9] mt-0.5">{editingLimits.name}</h3>
              <p className="text-xs text-[#94A3B8] mt-1">
                Configure RPM, TPM, daily token cap, and soft-failover burst trigger synced live to
                Firestore and Android.
              </p>
            </div>

            <div className="space-y-3">
              <div>
                <label className="block text-xs text-[#94A3B8] mb-1">
                  Requests / Minute (RPM)
                </label>
                <input
                  type="number"
                  min={1}
                  max={100000}
                  step={1}
                  value={rpmInput}
                  onChange={(e) => setRpmInput(e.target.value)}
                  className={`w-full rounded-xl bg-[#0E1320] border px-3.5 py-2 text-sm font-mono text-[#F1F5F9] focus:outline-none ${
                    rpmInvalid ? "border-[#EF4444]" : "border-[#243047] focus:border-[#00F0FF]"
                  }`}
                />
                <div className={`text-[11px] mt-1 ${rpmInvalid ? "text-[#EF4444]" : "text-[#64748B]"}`}>
                  {rpmInvalid ? "Must be an integer between 1 and 100,000" : "Range: 1 – 100,000 req/min"}
                </div>
              </div>

              <div>
                <label className="block text-xs text-[#94A3B8] mb-1">Tokens / Minute (TPM)</label>
                <input
                  type="number"
                  min={1000}
                  max={100000000}
                  step={1000}
                  value={tpmInput}
                  onChange={(e) => setTpmInput(e.target.value)}
                  className={`w-full rounded-xl bg-[#0E1320] border px-3.5 py-2 text-sm font-mono text-[#F1F5F9] focus:outline-none ${
                    tpmInvalid ? "border-[#EF4444]" : "border-[#243047] focus:border-[#00F0FF]"
                  }`}
                />
                <div className={`text-[11px] mt-1 ${tpmInvalid ? "text-[#EF4444]" : "text-[#64748B]"}`}>
                  {tpmInvalid ? "Must be an integer between 1,000 and 100,000,000" : "Range: 1,000 – 100M tok/min"}
                </div>
              </div>

              <div>
                <label className="block text-xs text-[#94A3B8] mb-1">Daily Token Cap</label>
                <input
                  type="number"
                  min={10000}
                  max={1000000000}
                  step={10000}
                  value={dailyCapInput}
                  onChange={(e) => setDailyCapInput(e.target.value)}
                  className={`w-full rounded-xl bg-[#0E1320] border px-3.5 py-2 text-sm font-mono text-[#F1F5F9] focus:outline-none ${
                    dailyInvalid ? "border-[#EF4444]" : "border-[#243047] focus:border-[#00F0FF]"
                  }`}
                />
                <div className={`text-[11px] mt-1 ${dailyInvalid ? "text-[#EF4444]" : "text-[#64748B]"}`}>
                  {dailyInvalid
                    ? "Must be an integer between 10,000 and 1,000,000,000"
                    : "Range: 10,000 – 1B tok/day"}
                </div>
              </div>

              <div className="rounded-xl bg-[#0E1320] border border-[#243047] p-3.5 space-y-2">
                <div className="flex items-center justify-between text-xs">
                  <span className="font-semibold text-[#F1F5F9]">Soft-Failover Burst Trigger</span>
                  <span className="font-mono font-bold text-[#00F0FF]">{burstInput}%</span>
                </div>
                <input
                  type="range"
                  min={50}
                  max={100}
                  step={5}
                  value={burstInput}
                  onChange={(e) => setBurstInput(Number(e.target.value))}
                  className="w-full accent-[#00F0FF] cursor-pointer"
                />
                <p className="text-[11px] text-[#64748B]">
                  Pre-emptively reroute traffic to backup pool at {burstInput}% utilization to avoid
                  upstream 429 penalties.
                </p>
              </div>
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setEditingLimits(null)}
                className="px-4 py-2 rounded-xl text-xs text-[#94A3B8] hover:text-[#F1F5F9] cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={!rateLimitsValid}
                className="px-4 py-2 rounded-xl bg-[#00F0FF] disabled:opacity-40 text-[#0B0F19] text-xs font-bold cursor-pointer"
              >
                Save Thresholds
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}

function formatRateCompact(value: number): string {
  if (value >= 1_000_000_000) return `${(value / 1_000_000_000).toFixed(1)}B`;
  if (value >= 1_000_000) {
    return value % 1_000_000 === 0
      ? `${value / 1_000_000}M`
      : `${(value / 1_000_000).toFixed(1)}M`;
  }
  if (value >= 1_000) {
    return value % 1_000 === 0 ? `${value / 1_000}K` : `${(value / 1_000).toFixed(1)}K`;
  }
  return String(value);
}

export function CombosView({
  combos,
  activeComboId,
  onActivate,
  onCreateCombo,
}: {
  combos: ComboConfig[];
  activeComboId: string;
  onActivate: (comboId: string) => void;
  onCreateCombo: (
    name: string,
    description: string,
    strategy: string,
    targets: ComboTarget[]
  ) => void;
}) {
  const [showGuide, setShowGuide] = useState(false);
  const [showModal, setShowModal] = useState(false);
  const [name, setName] = useState("");
  const [desc, setDesc] = useState("");
  const [strategy, setStrategy] = useState("AUTO");

  function handleCreate(e: FormEvent) {
    e.preventDefault();
    if (!name.trim()) return;
    onCreateCombo(name, desc, strategy, [
      { providerId: "gemini", providerName: "Google Gemini", modelId: "gemini-2.5-flash", priority: 1 },
      { providerId: "groq", providerName: "Groq LPU", modelId: "llama-3.3-70b-versatile", priority: 2 },
    ]);
    setName("");
    setDesc("");
    setShowModal(false);
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-extrabold text-[#F1F5F9]">Model Combos</h1>
          <p className="text-xs text-[#94A3B8]">
            19 routing strategies with instant multi-provider auto-fallback
          </p>
        </div>
        <div className="flex gap-2">
          <button
            type="button"
            onClick={() => setShowGuide((v) => !v)}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#131927] border border-[#243047] text-xs font-semibold text-[#00F0FF] cursor-pointer"
          >
            <SlidersHorizontal className="w-3.5 h-3.5" />
            {showGuide ? "Hide Guide" : "19 Strategies"}
          </button>
          <button
            type="button"
            onClick={() => setShowModal(true)}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#A855F7] hover:bg-[#9333EA] text-white text-xs font-bold cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            Create Combo
          </button>
        </div>
      </div>

      {showGuide && (
        <div className="rounded-2xl bg-[#131927] border border-[#243047] p-5 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
          {COMBO_STRATEGIES.map((s) => (
            <div key={s.id} className="rounded-xl bg-[#0E1320] border border-[#243047]/60 p-3">
              <div className="text-xs font-bold text-[#00F0FF]">{s.label}</div>
              <div className="text-[11px] text-[#94A3B8] mt-0.5">{s.shortDesc}</div>
            </div>
          ))}
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        {combos.map((combo) => {
          const isActive = combo.id === activeComboId;
          return (
            <div
              key={combo.id}
              className={`rounded-2xl bg-[#131927] border p-5 space-y-4 ${
                isActive ? "border-[#A855F7]" : "border-[#243047]"
              }`}
            >
              <div className="flex items-start justify-between gap-3">
                <div>
                  <div className="flex items-center gap-2">
                    <h3 className="text-base font-bold text-[#F1F5F9]">{combo.name}</h3>
                    {isActive && (
                      <span className="px-2 py-0.5 rounded bg-[#A855F7]/20 text-[#A855F7] text-[10px] font-bold">
                        ACTIVE
                      </span>
                    )}
                  </div>
                  <div className="text-xs font-medium text-[#00F0FF] mt-0.5">
                    {STRATEGY_LABEL_MAP[combo.strategy] ?? combo.strategy}
                  </div>
                </div>
                {!isActive && (
                  <button
                    type="button"
                    onClick={() => onActivate(combo.id)}
                    className="px-3 py-1.5 rounded-lg bg-[#1B2335] hover:bg-[#243047] text-xs font-semibold text-[#F1F5F9] cursor-pointer"
                  >
                    Set Active
                  </button>
                )}
              </div>

              <p className="text-xs text-[#94A3B8]">{combo.description}</p>

              <div className="space-y-2">
                {combo.targets.map((t, idx) => (
                  <div
                    key={`${t.providerId}-${idx}`}
                    className="rounded-lg bg-[#0E1320] px-3 py-2 flex items-center justify-between text-xs"
                  >
                    <div className="flex items-center gap-2">
                      <span
                        className={`px-1.5 py-0.5 rounded text-[10px] font-bold ${
                          idx === 0
                            ? "bg-[#00F0FF]/20 text-[#00F0FF]"
                            : "bg-[#243047] text-[#94A3B8]"
                        }`}
                      >
                        {idx === 0 ? "PRIMARY" : `FALLBACK #${idx}`}
                      </span>
                      <span className="font-semibold text-[#F1F5F9]">{t.providerName}</span>
                    </div>
                    <span className="font-mono text-[11px] text-[#94A3B8]">{t.modelId}</span>
                  </div>
                ))}
              </div>
            </div>
          );
        })}
      </div>

      {showModal && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <form
            onSubmit={handleCreate}
            className="w-full max-w-md rounded-2xl bg-[#131927] border border-[#243047] p-6 space-y-4"
          >
            <h3 className="text-lg font-bold text-[#F1F5F9]">Create Custom Combo</h3>
            <div>
              <label className="block text-xs text-[#94A3B8] mb-1">Combo Name</label>
              <input
                required
                maxLength={120}
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. Zero-Cost Coding Fastlane"
                className="w-full rounded-xl bg-[#0E1320] border border-[#243047] px-3.5 py-2.5 text-sm text-[#F1F5F9] focus:outline-none focus:border-[#00F0FF]"
              />
            </div>
            <div>
              <label className="block text-xs text-[#94A3B8] mb-1">Description</label>
              <input
                maxLength={300}
                value={desc}
                onChange={(e) => setDesc(e.target.value)}
                placeholder="Primary Gemini Flash with instant Groq fallback"
                className="w-full rounded-xl bg-[#0E1320] border border-[#243047] px-3.5 py-2.5 text-sm text-[#F1F5F9] focus:outline-none focus:border-[#00F0FF]"
              />
            </div>
            <div>
              <label className="block text-xs text-[#94A3B8] mb-1">Routing Strategy</label>
              <select
                value={strategy}
                onChange={(e) => setStrategy(e.target.value)}
                className="w-full rounded-xl bg-[#0E1320] border border-[#243047] px-3.5 py-2.5 text-sm text-[#F1F5F9] focus:outline-none focus:border-[#00F0FF]"
              >
                {COMBO_STRATEGIES.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.label}
                  </option>
                ))}
              </select>
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setShowModal(false)}
                className="px-4 py-2 rounded-xl text-xs text-[#94A3B8] cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="submit"
                className="px-4 py-2 rounded-xl bg-[#A855F7] text-white text-xs font-bold cursor-pointer"
              >
                Create &amp; Sync
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}

export function PlaygroundView({
  workspace,
  activeCombo,
  messages,
  sending,
  onToggleCompression,
  onToggle429,
  onSendPrompt,
  onClearChat,
}: {
  workspace: UserWorkspace;
  activeCombo: ComboConfig | undefined;
  messages: ChatMessage[];
  sending: boolean;
  onToggleCompression: () => void;
  onToggle429: () => void;
  onSendPrompt: (text: string) => void;
  onClearChat: () => void;
}) {
  const [input, setInput] = useState("");

  function submit(e: FormEvent) {
    e.preventDefault();
    if (!input.trim() || sending) return;
    onSendPrompt(input.trim());
    setInput("");
  }

  return (
    <div className="flex flex-col h-[calc(100vh-8rem)] rounded-2xl bg-[#131927] border border-[#243047] overflow-hidden">
      <div className="p-4 border-b border-[#243047] flex flex-wrap items-center justify-between gap-3">
        <div>
          <div className="flex items-center gap-2 text-sm font-bold text-[#F1F5F9]">
            <Cpu className="w-4 h-4 text-[#00F0FF]" />
            Gateway Playground
          </div>
          <div className="text-xs font-mono text-[#00F0FF]">
            Active: {activeCombo?.name ?? "Auto Router"}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={onToggleCompression}
            className={`px-3 py-1.5 rounded-lg text-xs font-bold border cursor-pointer ${
              workspace.compressionEnabled
                ? "bg-[#10B981]/15 border-[#10B981]/50 text-[#10B981]"
                : "bg-[#1B2335] border-[#243047] text-[#94A3B8]"
            }`}
          >
            {workspace.compressionEnabled ? "RTK Compression ON (-89%)" : "RTK Compression OFF"}
          </button>
          <button
            type="button"
            onClick={onToggle429}
            className={`px-3 py-1.5 rounded-lg text-xs font-bold border cursor-pointer ${
              workspace.simulate429
                ? "bg-[#EF4444]/15 border-[#EF4444]/50 text-[#EF4444]"
                : "bg-[#1B2335] border-[#243047] text-[#94A3B8]"
            }`}
          >
            {workspace.simulate429 ? "Simulate 429: ON" : "Simulate 429: OFF"}
          </button>
          <button
            type="button"
            onClick={onClearChat}
            className="px-2.5 py-1.5 rounded-lg bg-[#0E1320] text-[#94A3B8] hover:text-[#F1F5F9] text-xs cursor-pointer"
          >
            Clear
          </button>
        </div>
      </div>

      <div className="flex-1 overflow-y-auto p-4 space-y-4">
        {messages.map((m) => (
          <div
            key={m.id}
            className={`flex flex-col ${m.role === "user" ? "items-end" : "items-start"}`}
          >
            {m.role === "user" && m.originalTokens !== undefined && (
              <span className="text-[10px] font-mono text-[#10B981] mb-1">
                Prompt: {m.originalTokens} tok → {m.compressedTokens} tok (-
                {Math.round(m.compressionRatio ?? 0)}%)
              </span>
            )}
            <div
              className={`max-w-xl rounded-2xl p-4 text-sm leading-relaxed border ${
                m.role === "user"
                  ? "bg-[#00F0FF]/12 border-[#00F0FF]/40 text-[#F1F5F9]"
                  : m.fallbackOccurred
                    ? "bg-[#0E1320] border-[#EF4444]/50 text-[#F1F5F9]"
                    : "bg-[#0E1320] border-[#243047] text-[#F1F5F9]"
              }`}
            >
              {m.fallbackOccurred && m.fallbackReason && (
                <div className="mb-2.5 rounded-lg bg-[#EF4444]/15 px-3 py-1.5 text-xs font-semibold text-[#FCA5A5]">
                  ⚡ {m.fallbackReason}
                </div>
              )}
              <div className="whitespace-pre-wrap">{m.content}</div>
              {m.role === "assistant" && m.providerUsed && (
                <div className="mt-3 pt-2 border-t border-[#243047]/60 flex items-center justify-between text-[11px] font-mono text-[#94A3B8]">
                  <span>
                    <strong className="text-[#00F0FF]">{m.providerUsed}</strong> · {m.modelUsed}
                  </span>
                  {m.latencyMs !== undefined && (
                    <span>
                      {m.latencyMs}ms ({Math.round(m.tokensPerSec ?? 0)} tps)
                    </span>
                  )}
                </div>
              )}
            </div>
          </div>
        ))}
      </div>

      <form onSubmit={submit} className="p-3.5 border-t border-[#243047] flex items-center gap-2.5">
        <input
          type="text"
          value={input}
          onChange={(e) => setInput(e.target.value)}
          placeholder="Test routing, RTK compression, or 429 failover (syncs live to Android)..."
          className="flex-1 rounded-xl bg-[#0E1320] border border-[#243047] px-4 py-2.5 text-sm text-[#F1F5F9] placeholder-[#64748B] focus:outline-none focus:border-[#00F0FF]"
        />
        <button
          type="submit"
          disabled={!input.trim() || sending}
          className="inline-flex items-center gap-1.5 px-4 py-2.5 rounded-xl bg-[#00F0FF] hover:bg-[#33F3FF] disabled:opacity-40 text-[#0B0F19] font-bold text-xs cursor-pointer"
        >
          <Send className="w-4 h-4" />
          Send
        </button>
      </form>
    </div>
  );
}

export function InspectorView({
  logs,
  onDeleteLog,
}: {
  logs: TelemetryEntry[];
  onDeleteLog: (id: string) => void;
}) {
  const [rawCsvExported, setRawCsvExported] = useState(false);

  function handleExportRawCsv() {
    const csv = buildRawTelemetryCsv(logs);
    const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = getRawTelemetryCsvFilename();
    document.body.appendChild(anchor);
    anchor.click();
    document.body.removeChild(anchor);
    URL.revokeObjectURL(url);
    setRawCsvExported(true);
    window.setTimeout(() => setRawCsvExported(false), 2600);
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-extrabold text-[#F1F5F9]">Traffic Inspector</h1>
          <p className="text-xs text-[#94A3B8]">
            Live Firestore request logs streamed across both Web and Android clients
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2.5">
          <button
            type="button"
            onClick={handleExportRawCsv}
            className={`inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl border text-xs font-bold transition cursor-pointer ${
              rawCsvExported
                ? "bg-[#10B981]/15 border-[#10B981]/50 text-[#10B981]"
                : "bg-[#00F0FF]/15 hover:bg-[#00F0FF]/25 border-[#00F0FF]/50 text-[#00F0FF]"
            }`}
          >
            {rawCsvExported ? <Check className="w-3.5 h-3.5" /> : <Download className="w-3.5 h-3.5" />}
            {rawCsvExported ? "Raw CSV Exported" : "Export Raw CSV"}
          </button>
          <span className="inline-flex items-center gap-2 px-3 py-1.5 rounded-xl bg-[#10B981]/15 text-[#10B981] text-xs font-bold">
            <Activity className="w-3.5 h-3.5" />
            {logs.length} Events
          </span>
        </div>
      </div>

      {logs.length === 0 ? (
        <div className="rounded-2xl bg-[#131927] border border-[#243047] p-12 text-center">
          <p className="text-sm font-bold text-[#F1F5F9]">No Traffic Recorded Yet</p>
          <p className="text-xs text-[#64748B] mt-1">
            Send a prompt in the Playground on Web or Android to inspect real-time traces.
          </p>
        </div>
      ) : (
        <div className="space-y-2.5">
          {logs.map((log) => (
            <div
              key={log.id}
              className={`rounded-xl bg-[#131927] border p-4 flex flex-wrap items-center justify-between gap-3 ${
                log.fallbackTriggered ? "border-[#EF4444]/50" : "border-[#243047]"
              }`}
            >
              <div className="space-y-1">
                <div className="flex items-center gap-2">
                  <span
                    className={`px-2 py-0.5 rounded font-mono text-[11px] font-bold ${
                      log.statusCode === 200
                        ? "bg-[#10B981]/15 text-[#10B981]"
                        : "bg-[#EF4444]/15 text-[#EF4444]"
                    }`}
                  >
                    {log.statusCode}
                  </span>
                  <span className="font-mono text-xs font-semibold text-[#F1F5F9]">
                    {log.endpoint}
                  </span>
                  <span className="text-[11px] font-mono text-[#64748B]">· {log.clientAgent}</span>
                </div>
                <div className="text-xs text-[#94A3B8]">
                  <strong className="text-[#F1F5F9]">{log.provider}</strong> ·{" "}
                  <span className="font-mono">{log.model}</span> · {log.strategy}
                </div>
              </div>

              <div className="flex items-center gap-4 font-mono text-xs">
                <span className="text-[#10B981]">+{log.savedTokens} saved</span>
                <span className="text-[#00F0FF] font-bold">{log.latencyMs}ms</span>
                {log.fallbackTriggered && (
                  <span className="px-2 py-0.5 rounded bg-[#EF4444]/15 text-[#EF4444] text-[10px] font-bold">
                    FAILOVER
                  </span>
                )}
                <button
                  type="button"
                  onClick={() => onDeleteLog(log.id)}
                  aria-label="Delete telemetry log"
                  className="p-1.5 rounded-lg text-[#64748B] hover:text-[#EF4444] hover:bg-[#EF4444]/10 cursor-pointer"
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

function KpiCard({
  label,
  value,
  sub,
  accent,
}: {
  label: string;
  value: string;
  sub: string;
  accent: string;
}) {
  return (
    <div className="rounded-xl bg-[#131927] border border-[#243047] p-4">
      <div className="text-[11px] font-bold text-[#64748B] tracking-wide">{label}</div>
      <div className={`text-xl font-extrabold font-mono mt-1 ${accent}`}>{value}</div>
      <div className="text-[11px] text-[#94A3B8] mt-0.5">{sub}</div>
    </div>
  );
}

function CircuitChip({ state }: { state: ProviderConfig["circuitState"] }) {
  const styles =
    state === "CLOSED"
      ? "bg-[#10B981]/15 text-[#10B981]"
      : state === "HALF_OPEN"
        ? "bg-[#F59E0B]/15 text-[#F59E0B]"
        : "bg-[#EF4444]/15 text-[#EF4444]";
  return (
    <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-md font-mono text-[10px] font-bold ${styles}`}>
      <CheckCircle2 className="w-3 h-3" />
      {state}
    </span>
  );
}

function WebSocketStatusCard() {
  const [streamEnabled, setStreamEnabled] = useState(true);
  const [packetCounter, setPacketCounter] = useState(4831);

  useEffect(() => {
    if (!streamEnabled) return;
    const timer = setInterval(() => {
      setPacketCounter((c) => c + 1);
    }, 2200);
    return () => clearInterval(timer);
  }, [streamEnabled]);

  return (
    <div className="rounded-2xl bg-[#131927] border border-[#10B981]/50 p-5 shadow-lg shadow-[#10B981]/5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <span className="h-3 w-3 rounded-full bg-[#10B981] animate-ping shrink-0" />
          <div>
            <div className="text-sm font-bold text-[#F1F5F9]">WebSocket Stream Connected</div>
            <div className="text-xs font-mono text-[#94A3B8]">
              wss://gateway.omniroute.ai/v1/stream · 14.2ms latency
            </div>
          </div>
        </div>

        <div className="flex items-center gap-3">
          <span className="text-xs font-semibold text-[#CBD5E1]">Live Packet Stream</span>
          <button
            type="button"
            onClick={() => setStreamEnabled((v) => !v)}
            className={`px-3.5 py-1.5 rounded-xl text-xs font-bold transition cursor-pointer ${
              streamEnabled
                ? "bg-[#10B981]/20 text-[#10B981] border border-[#10B981]/50"
                : "bg-[#1B2335] text-[#94A3B8] border border-[#243047]"
            }`}
          >
            {streamEnabled ? "STREAM ON" : "STREAM OFF"}
          </button>
        </div>
      </div>

      {streamEnabled && (
        <div className="mt-4 pt-3 border-t border-[#243047] flex items-center justify-between text-xs font-mono text-[#00F0FF]">
          <div className="flex items-center gap-2">
            <span className="h-2 w-2 rounded-full bg-[#00F0FF] animate-pulse" />
            <span>Live Packet #{packetCounter} · Groq LPU stream active</span>
          </div>
          <span className="text-[#10B981] font-bold">386 tok/s</span>
        </div>
      )}
    </div>
  );
}
