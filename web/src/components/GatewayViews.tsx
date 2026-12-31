import { useState, useEffect, useRef, type FormEvent } from "react";
import {
  Activity,
  AlertTriangle,
  ArrowRight,
  BarChart3,
  Calculator,
  Check,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Cpu,
  Download,
  FileJson,
  Gauge,
  KeyRound,
  Plus,
  RefreshCw,
  RotateCw,
  Search,
  Send,
  ShieldAlert,
  ShieldCheck,
  SlidersHorizontal,
  Trash2,
  Volume2,
  VolumeX,
  X,
  Zap,
} from "lucide-react";
import { useCountUp } from "../hooks/useCountUp";
import { AccentThemePicker, type AccentThemeId } from "./AccentThemePicker";
import {
  buildRawTelemetryBatchCsv,
  buildRawTelemetryBatchJson,
  computeTelemetryAnomalyFlag,
  getRawTelemetryBatchCsvFilename,
  getRawTelemetryBatchJsonFilename,
} from "../lib/usageAnalytics";
import {
  buildSecurityAuditPdfBlob,
  getSecurityAuditPdfFilename,
} from "../lib/securityAuditPdf";
import {
  computeKeyRotationStatus,
  readKeyRotationSchedules,
  ROTATION_INTERVAL_OPTIONS,
  sanitizeMaskedHint,
  saveKeyRotationSchedules,
  type KeyRotationSchedule,
  type RotationIntervalDays,
} from "../lib/keyRotation";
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
  accentTheme,
  onSelectAccentTheme,
  circuitAlertSound,
  onToggleCircuitAlertSound,
  onTestCircuitAlertSound,
  operatorEmail,
  onToggle429,
  onResetCircuits,
  onNavigateUsage,
  onNavigatePlayground,
}: {
  workspace: UserWorkspace;
  providers: ProviderConfig[];
  activeCombo: ComboConfig | undefined;
  logs: TelemetryEntry[];
  accentTheme: AccentThemeId;
  onSelectAccentTheme: (id: AccentThemeId) => void;
  circuitAlertSound: boolean;
  onToggleCircuitAlertSound: () => void;
  onTestCircuitAlertSound: () => void;
  operatorEmail?: string;
  onToggle429: () => void;
  onResetCircuits: () => void;
  onNavigateUsage: () => void;
  onNavigatePlayground: () => void;
}) {
  const [pdfExported, setPdfExported] = useState(false);

  function handleExportSecurityPdf() {
    const blob = buildSecurityAuditPdfBlob(providers, logs, operatorEmail);
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = getSecurityAuditPdfFilename();
    document.body.appendChild(anchor);
    anchor.click();
    document.body.removeChild(anchor);
    URL.revokeObjectURL(url);
    setPdfExported(true);
    window.setTimeout(() => setPdfExported(false), 3000);
  }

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

      <AccentThemePicker selected={accentTheme} onSelect={onSelectAccentTheme} />

      <LatencyThresholdAlertBanner
        providers={providers}
        onResetCircuits={onResetCircuits}
      />

      {/* Free Tokens Budget Card */}
      <div
        className="rounded-2xl bg-[#131927] border p-6 shadow-lg"
        style={{
          borderColor: "var(--omni-accent)",
          boxShadow: "0 10px 30px -10px var(--omni-accent-glow)",
        }}
      >
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <div className="text-xs font-bold text-[#64748B] tracking-wider">
              TOTAL FREE POOL BUDGET
            </div>
            <div
              className="text-3xl sm:text-4xl font-extrabold font-mono mt-1"
              style={{ color: "var(--omni-accent)" }}
            >
              ~{animatedBudgetBillions.toFixed(2)} Billion
            </div>
            <div className="text-xs text-[#94A3B8] mt-1">
              Free Tokens / Month (43 Pools / 516 Models)
            </div>
          </div>
          <span
            className="px-3 py-1 rounded-lg text-xs font-bold"
            style={{
              backgroundColor: "var(--omni-accent-soft)",
              color: "var(--omni-accent)",
            }}
          >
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
              className="h-full rounded-full"
              style={{
                width: `${Math.min(100, animatedUsagePercent)}%`,
                backgroundImage: "linear-gradient(to right, var(--omni-accent), #A855F7)",
              }}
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

      {/* Analytics Shortcut + Security Audit PDF + 429 Failover Control */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="flex flex-col gap-4">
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

          <div className="rounded-2xl bg-[#131927] border border-[#10B981]/45 p-5 flex flex-wrap items-center justify-between gap-4">
            <div className="flex items-center gap-3.5 min-w-0 flex-1">
              <div className="h-11 w-11 rounded-xl bg-[#10B981]/15 flex items-center justify-center shrink-0">
                <ShieldCheck className="w-5 h-5 text-[#10B981]" />
              </div>
              <div className="min-w-0">
                <div className="text-sm font-bold text-[#F1F5F9]">
                  Security &amp; Vulnerability Audit PDF
                </div>
                <div className="text-xs text-[#94A3B8] mt-0.5">
                  Exports circuit breakers, 429 anomalies, rate limits &amp; Firestore posture (masked keys only)
                </div>
              </div>
            </div>
            <button
              type="button"
              onClick={handleExportSecurityPdf}
              className={`inline-flex items-center gap-2 px-3.5 py-2 rounded-xl border text-xs font-bold transition cursor-pointer shrink-0 ${
                pdfExported
                  ? "bg-[#10B981] border-[#10B981] text-[#0B0F19]"
                  : "bg-[#10B981]/15 hover:bg-[#10B981]/25 border-[#10B981]/50 text-[#10B981]"
              }`}
            >
              {pdfExported ? <Check className="w-4 h-4" /> : <Download className="w-4 h-4" />}
              {pdfExported ? "PDF Downloaded" : "Export PDF"}
            </button>
          </div>
        </div>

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

          <div className="mt-3 pt-3 border-t border-[#243047] flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2.5 min-w-0">
              {circuitAlertSound ? (
                <Volume2 className="w-4 h-4 shrink-0" style={{ color: "var(--omni-accent)" }} />
              ) : (
                <VolumeX className="w-4 h-4 shrink-0 text-[#64748B]" />
              )}
              <div>
                <div className="text-xs font-bold text-[#F1F5F9]">429 Trip Audio Alert</div>
                <div className="text-[11px] text-[#94A3B8]">
                  {circuitAlertSound
                    ? "Chimes when a breaker trips to OPEN"
                    : "Muted · optional local alert chime"}
                </div>
              </div>
            </div>

            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={onTestCircuitAlertSound}
                className="px-2.5 py-1.5 rounded-lg text-[11px] font-bold border border-[#243047] bg-[#0E1320] hover:bg-[#1B2335] transition cursor-pointer"
                style={{ color: "var(--omni-accent)" }}
              >
                Test
              </button>
              <button
                type="button"
                onClick={onToggleCircuitAlertSound}
                aria-pressed={circuitAlertSound}
                className="px-3 py-1.5 rounded-xl text-xs font-bold border transition cursor-pointer"
                style={
                  circuitAlertSound
                    ? {
                        backgroundColor: "var(--omni-accent-soft)",
                        borderColor: "var(--omni-accent)",
                        color: "var(--omni-accent)",
                      }
                    : {
                        backgroundColor: "#1B2335",
                        borderColor: "#243047",
                        color: "#CBD5E1",
                      }
                }
              >
                {circuitAlertSound ? "Sound ON" : "Sound OFF"}
              </button>
            </div>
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
  const [autoPingEnabled, setAutoPingEnabled] = useState(true);
  const [autoPingCountdown, setAutoPingCountdown] = useState(60);
  const [isPingingAll, setIsPingingAll] = useState(false);
  const [lastAutoPingAt, setLastAutoPingAt] = useState<string>("Pending");
  const [latencyHistory, setLatencyHistory] = useState<Record<string, number[]>>(() =>
    Object.fromEntries(
      providers.map((p) => [p.providerId, seedWebLatencyHistory(p.providerId, p.latencyMs, p.circuitState)])
    )
  );
  const [rotationSchedules, setRotationSchedules] = useState<Record<string, KeyRotationSchedule>>(
    () => readKeyRotationSchedules()
  );

  function updateRotationSchedule(
    provider: ProviderConfig,
    patch: Partial<Pick<KeyRotationSchedule, "enabled" | "intervalDays" | "lastRotatedAtMs">>
  ) {
    const safeHint = sanitizeMaskedHint(
      provider.keyMask || (provider.configured ? "Configured" : "Not configured")
    );
    setRotationSchedules((prev) => {
      const existing = prev[provider.providerId];
      const now = Date.now();
      const nextEntry: KeyRotationSchedule = {
        providerId: provider.providerId,
        enabled: patch.enabled ?? existing?.enabled ?? true,
        intervalDays: patch.intervalDays ?? existing?.intervalDays ?? 90,
        lastRotatedAtMs:
          patch.lastRotatedAtMs ?? (existing?.lastRotatedAtMs && existing.lastRotatedAtMs > 0 ? existing.lastRotatedAtMs : now),
        maskedHint: safeHint,
      };
      const updated = { ...prev, [provider.providerId]: nextEntry };
      saveKeyRotationSchedules(updated);
      return updated;
    });
  }

  const [tokenCheckResults, setTokenCheckResults] = useState<
    Record<
      string,
      {
        status: "VERIFIED" | "HIGH_LATENCY" | "CIRCUIT_OPEN" | "NO_MASK";
        latencyMs: number;
        maskedHint: string;
        checkedAt: string;
      }
    >
  >({});
  const [isVerifyingTokens, setIsVerifyingTokens] = useState(false);
  const [tokenVerifyProgress, setTokenVerifyProgress] = useState<string | null>(null);
  const [lastTokenVerifyAt, setLastTokenVerifyAt] = useState<string>("Not run");

  const providersRef = useRef(providers);
  const onPingRef = useRef(onPing);
  const isPingingRef = useRef(false);
  providersRef.current = providers;
  onPingRef.current = onPing;

  async function runAutomatedTokenVerification() {
    if (isVerifyingTokens) return;
    setIsVerifyingTokens(true);
    const all = providersRef.current;
    const configured = all.filter((p) => p.configured);
    const targets = configured.length > 0 ? configured : all;

    for (let i = 0; i < targets.length; i += 1) {
      const target = targets[i];
      const safeHint = sanitizeMaskedHint(
        target.keyMask || (target.configured ? "Configured" : "Not configured")
      );
      setTokenVerifyProgress(`Checking ${i + 1}/${targets.length}: ${target.name} (${safeHint})`);
      onPingRef.current(target.providerId);
      await new Promise((r) => window.setTimeout(r, 150));
      const refreshed =
        providersRef.current.find((item) => item.providerId === target.providerId) ?? target;
      const hasValidMask =
        refreshed.configured &&
        Boolean(refreshed.keyMask) &&
        (refreshed.keyMask.includes("•") || refreshed.keyMask.includes("*"));
      const status =
        refreshed.circuitState === "OPEN"
          ? "CIRCUIT_OPEN"
          : !hasValidMask
            ? "NO_MASK"
            : refreshed.latencyMs > 300
              ? "HIGH_LATENCY"
              : "VERIFIED";
      setTokenCheckResults((prev) => ({
        ...prev,
        [target.providerId]: {
          status,
          latencyMs: refreshed.latencyMs,
          maskedHint: safeHint,
          checkedAt: new Date().toLocaleTimeString([], { hour12: false }),
        },
      }));
    }

    setLastTokenVerifyAt(new Date().toLocaleTimeString([], { hour12: false }));
    setTokenVerifyProgress(null);
    setIsVerifyingTokens(false);
  }

  function triggerPingAll() {
    if (isPingingRef.current) return;
    isPingingRef.current = true;
    setIsPingingAll(true);
    const all = providersRef.current;
    const targets = all.filter((p) => p.configured);
    const pool = targets.length > 0 ? targets : all;
    pool.forEach((p, idx) => {
      window.setTimeout(() => onPingRef.current(p.providerId), idx * 120);
    });
    window.setTimeout(() => {
      setLastAutoPingAt(new Date().toLocaleTimeString([], { hour12: false }));
      setAutoPingCountdown(60);
      isPingingRef.current = false;
      setIsPingingAll(false);
    }, Math.max(250, pool.length * 140));
  }

  // Automated 60-second interval ping checker for active LLM endpoints
  useEffect(() => {
    if (!autoPingEnabled) return;
    const interval = window.setInterval(() => {
      setAutoPingCountdown((prev) => (prev <= 1 ? 0 : prev - 1));
    }, 1000);
    return () => window.clearInterval(interval);
  }, [autoPingEnabled]);

  useEffect(() => {
    if (autoPingEnabled && autoPingCountdown === 0) {
      triggerPingAll();
    }
  }, [autoPingEnabled, autoPingCountdown]);

  // Sync new provider entries or pinged latencyMs updates into sparkline history
  useEffect(() => {
    setLatencyHistory((prev) => {
      let changed = false;
      const next: Record<string, number[]> = { ...prev };
      for (const p of providers) {
        const existing = next[p.providerId];
        if (!existing || existing.length === 0) {
          next[p.providerId] = seedWebLatencyHistory(p.providerId, p.latencyMs, p.circuitState);
          changed = true;
        } else if (existing[existing.length - 1] !== p.latencyMs) {
          next[p.providerId] = [...existing, Math.max(12, p.latencyMs)].slice(-12);
          changed = true;
        }
      }
      return changed ? next : prev;
    });
  }, [providers]);

  // Live rolling sparkline ticker (purely in-memory display updates)
  useEffect(() => {
    const timer = window.setInterval(() => {
      setLatencyHistory((prev) => {
        const next: Record<string, number[]> = { ...prev };
        for (const p of providers) {
          const base = Math.max(20, p.latencyMs);
          const series =
            next[p.providerId] ?? seedWebLatencyHistory(p.providerId, base, p.circuitState);
          const last = series[series.length - 1] ?? base;
          const jitter = Math.max(5, Math.min(36, Math.round(base * 0.12)));
          const drift = Math.round((base - last) * 0.35);
          const sample =
            p.circuitState === "OPEN"
              ? Math.min(1200, Math.max(500, base + 40 + Math.floor(Math.random() * 140)))
              : Math.max(
                  Math.max(18, Math.round(base * 0.65)),
                  Math.min(
                    Math.max(45, Math.round(base * 1.45)),
                    last + drift + Math.floor((Math.random() * 2 - 1) * jitter)
                  )
                );
          next[p.providerId] = [...series, sample].slice(-12);
        }
        return next;
      });
    }, 3200);
    return () => window.clearInterval(timer);
  }, [providers]);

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

      {/* Automated 60-Second Ping Health Monitor */}
      <div
        className="rounded-2xl bg-[#0E1320] border p-4 space-y-3"
        style={{ borderColor: autoPingEnabled ? "rgba(16, 185, 129, 0.4)" : "#243047" }}
      >
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <span
              className={`h-2.5 w-2.5 rounded-full ${
                isPingingAll
                  ? "bg-[#00F0FF] animate-ping"
                  : autoPingEnabled
                    ? "bg-[#10B981] animate-pulse"
                    : "bg-[#64748B]"
              }`}
            />
            <div>
              <div className="text-sm font-bold text-[#F1F5F9]">
                {isPingingAll ? "Pinging Active Gateways..." : "Auto-Ping Monitor · 60s"}
              </div>
              <div className="text-[11px] font-mono text-[#64748B]">
                {autoPingEnabled
                  ? `Next ping in ${autoPingCountdown}s · ${providers.filter((p) => p.configured).length || providers.length} active · Last ${lastAutoPingAt}`
                  : `Paused · ${providers.filter((p) => p.configured).length || providers.length} active · Last ${lastAutoPingAt}`}
              </div>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={triggerPingAll}
              disabled={isPingingAll}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-[#00F0FF]/50 bg-[#00F0FF]/15 hover:bg-[#00F0FF]/25 disabled:opacity-45 text-[#00F0FF] text-xs font-bold transition cursor-pointer"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${isPingingAll ? "animate-spin" : ""}`} />
              {isPingingAll ? "Pinging..." : "Ping Now"}
            </button>
            <button
              type="button"
              onClick={() => {
                setAutoPingEnabled((v) => {
                  const next = !v;
                  if (next) setAutoPingCountdown(60);
                  return next;
                });
              }}
              aria-pressed={autoPingEnabled}
              className={`px-3 py-1.5 rounded-xl text-xs font-bold border transition cursor-pointer ${
                autoPingEnabled
                  ? "bg-[#10B981]/15 border-[#10B981]/50 text-[#10B981]"
                  : "bg-[#131927] border-[#243047] text-[#94A3B8]"
              }`}
            >
              {autoPingEnabled ? "AUTO: ON" : "AUTO: OFF"}
            </button>
          </div>
        </div>
        <div className="h-1.5 rounded-full bg-[#1B2335] overflow-hidden">
          <div
            className="h-full rounded-full transition-all duration-500"
            style={{
              width: `${isPingingAll ? 100 : autoPingEnabled ? ((60 - autoPingCountdown) / 60) * 100 : 0}%`,
              backgroundColor: isPingingAll ? "#00F0FF" : autoPingEnabled ? "#10B981" : "#64748B",
            }}
          />
        </div>
      </div>

      {/* Automated Gateway Token Connectivity Verification (masked hints only) */}
      {(() => {
        const resultValues = Object.values(tokenCheckResults);
        const okCount = resultValues.filter((r) => r.status === "VERIFIED").length;
        const alertCount = resultValues.filter(
          (r) => r.status === "HIGH_LATENCY" || r.status === "CIRCUIT_OPEN"
        ).length;
        const noMaskCount = resultValues.filter((r) => r.status === "NO_MASK").length;
        const borderClass = isVerifyingTokens
          ? "border-[#A855F7]/60"
          : alertCount > 0
            ? "border-[#F59E0B]/45"
            : okCount > 0
              ? "border-[#10B981]/40"
              : "border-[#243047]";
        return (
          <div
            className={`rounded-2xl bg-[#0E1320] border ${borderClass} p-4 flex flex-wrap items-center justify-between gap-3 transition-colors duration-200`}
          >
            <div className="flex items-center gap-2.5 min-w-0">
              <ShieldCheck
                className={`w-4 h-4 shrink-0 ${
                  isVerifyingTokens
                    ? "text-[#A855F7] animate-pulse"
                    : alertCount > 0
                      ? "text-[#F59E0B]"
                      : "text-[#10B981]"
                }`}
              />
              <div className="min-w-0">
                <div className="text-sm font-bold text-[#F1F5F9]">
                  {isVerifyingTokens
                    ? "Verifying Gateway Tokens..."
                    : "Token Connectivity Check"}
                </div>
                <div className="text-[11px] font-mono text-[#64748B] truncate">
                  {tokenVerifyProgress ??
                    (resultValues.length === 0
                      ? `${providers.filter((p) => p.configured).length || providers.length} endpoints ready · masked hints only (raw secrets never exposed)`
                      : `${okCount} ok · ${alertCount} alert · ${noMaskCount} no mask · Last ${lastTokenVerifyAt}`)}
                </div>
              </div>
            </div>
            <button
              type="button"
              onClick={() => void runAutomatedTokenVerification()}
              disabled={isVerifyingTokens}
              className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl border border-[#A855F7]/55 bg-[#A855F7]/15 hover:bg-[#A855F7]/25 disabled:opacity-45 text-[#A855F7] text-xs font-bold transition cursor-pointer shrink-0"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${isVerifyingTokens ? "animate-spin" : ""}`} />
              {isVerifyingTokens ? "Checking..." : "Verify Tokens"}
            </button>
          </div>
        );
      })()}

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

              <div className="flex items-center justify-between mt-3 text-xs font-mono gap-2 flex-wrap">
                <div className="flex items-center gap-2">
                  <span className="text-[#10B981] font-bold">{p.latencyMs} ms</span>
                  {tokenCheckResults[p.providerId] && (() => {
                    const check = tokenCheckResults[p.providerId];
                    const cls =
                      check.status === "VERIFIED"
                        ? "bg-[#10B981]/15 border-[#10B981]/40 text-[#10B981]"
                        : check.status === "HIGH_LATENCY"
                          ? "bg-[#F59E0B]/15 border-[#F59E0B]/40 text-[#F59E0B]"
                          : check.status === "CIRCUIT_OPEN"
                            ? "bg-[#EF4444]/15 border-[#EF4444]/40 text-[#EF4444]"
                            : "bg-[#1B2335] border-[#334155] text-[#94A3B8]";
                    const label =
                      check.status === "VERIFIED"
                        ? `TOKEN OK · ${check.latencyMs}ms`
                        : check.status === "HIGH_LATENCY"
                          ? `SLOW · ${check.latencyMs}ms`
                          : check.status === "CIRCUIT_OPEN"
                            ? "CIRCUIT OPEN"
                            : "NO MASK";
                    return (
                      <span className={`px-1.5 py-0.5 rounded border text-[9px] font-bold ${cls}`}>
                        {label}
                      </span>
                    );
                  })()}
                </div>
                <span className="px-2 py-0.5 rounded bg-[#1B2335] text-[#CBD5E1]">
                  {p.freeTokensQuota}
                </span>
              </div>

              <ProviderMiniSparkline
                providerId={p.providerId}
                providerName={p.name}
                circuitState={p.circuitState}
                samples={
                  latencyHistory[p.providerId] ??
                  seedWebLatencyHistory(p.providerId, p.latencyMs, p.circuitState)
                }
              />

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

              {/* Automated API Key Rotation Schedule (local metadata + masked hint only) */}
              {(() => {
                const sched = rotationSchedules[p.providerId];
                const rotStatus = computeKeyRotationStatus(sched);
                const enabled = Boolean(sched?.enabled);
                const interval = sched?.intervalDays ?? 90;
                const hintLabel = sanitizeMaskedHint(
                  sched?.maskedHint && sched.maskedHint !== "No key mask"
                    ? sched.maskedHint
                    : p.keyMask || (p.configured ? "Configured" : "Not configured")
                );
                const lastRotatedLabel =
                  sched && sched.lastRotatedAtMs > 0
                    ? new Date(sched.lastRotatedAtMs).toLocaleDateString()
                    : "Never recorded";
                const borderColor = rotStatus.isDue
                  ? "border-[#EF4444]/55"
                  : rotStatus.isDueSoon
                    ? "border-[#F59E0B]/50"
                    : enabled
                      ? "border-[#10B981]/30"
                      : "border-[#243047]/70";
                const accentText = rotStatus.isDue
                  ? "text-[#EF4444]"
                  : rotStatus.isDueSoon
                    ? "text-[#F59E0B]"
                    : enabled
                      ? "text-[#10B981]"
                      : "text-[#64748B]";

                return (
                  <div className={`mt-2.5 rounded-xl bg-[#0E1320] border ${borderColor} p-3 space-y-2`}>
                    <div className="flex items-center justify-between gap-2">
                      <div className="min-w-0">
                        <div className="flex items-center gap-1.5 flex-wrap">
                          <RotateCw className={`w-3.5 h-3.5 shrink-0 ${accentText}`} />
                          <span className="text-[11px] font-bold text-[#F1F5F9]">Key Rotation</span>
                          {rotStatus.badgeLabel && (
                            <span
                              className={`px-1.5 py-0.5 rounded text-[9px] font-extrabold tracking-wide ${
                                rotStatus.isDue
                                  ? "bg-[#EF4444]/20 text-[#EF4444]"
                                  : "bg-[#F59E0B]/20 text-[#F59E0B]"
                              }`}
                            >
                              {rotStatus.badgeLabel}
                            </span>
                          )}
                        </div>
                        <div className={`text-[10px] font-mono mt-0.5 truncate ${accentText}`}>
                          {rotStatus.countdownLabel} · {hintLabel}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => updateRotationSchedule(p, { enabled: !enabled })}
                        aria-pressed={enabled}
                        className={`px-2.5 py-1 rounded-lg border text-[10px] font-bold transition cursor-pointer shrink-0 ${
                          enabled
                            ? "bg-[#10B981]/15 border-[#10B981]/50 text-[#10B981]"
                            : "bg-[#131927] border-[#243047] text-[#94A3B8]"
                        }`}
                      >
                        {enabled ? "ON" : "OFF"}
                      </button>
                    </div>

                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-1">
                        {ROTATION_INTERVAL_OPTIONS.map((days: RotationIntervalDays) => {
                          const selected = enabled && interval === days;
                          return (
                            <button
                              key={days}
                              type="button"
                              aria-pressed={selected}
                              onClick={() =>
                                updateRotationSchedule(p, { enabled: true, intervalDays: days })
                              }
                              className={`px-2 py-1 rounded-lg border text-[10px] font-mono font-bold transition cursor-pointer ${
                                selected
                                  ? "bg-[#00F0FF]/20 border-[#00F0FF]/60 text-[#00F0FF]"
                                  : "bg-[#131927] border-[#243047] text-[#94A3B8] hover:text-[#F1F5F9]"
                              }`}
                            >
                              {days}d
                            </button>
                          );
                        })}
                      </div>
                      <button
                        type="button"
                        onClick={() =>
                          updateRotationSchedule(p, {
                            enabled: true,
                            lastRotatedAtMs: Date.now(),
                          })
                        }
                        className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border border-[#10B981]/50 bg-[#10B981]/10 hover:bg-[#10B981]/20 text-[#10B981] text-[10px] font-bold transition cursor-pointer"
                      >
                        <CheckCircle2 className="w-3 h-3" />
                        Mark Rotated
                      </button>
                    </div>

                    <div className="text-[9px] font-mono text-[#64748B]">
                      Last rotated: {lastRotatedLabel} · local metadata only (no raw secrets)
                    </div>
                  </div>
                );
              })()}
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

      <ComboStrategyCostEstimator
        combos={combos}
        activeComboId={activeComboId}
        onActivate={onActivate}
      />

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

type InspectorAuditScope =
  | "ALL"
  | "SECURITY_AUDIT"
  | "FAILOVER"
  | "ERRORS"
  | "HIGH_LATENCY"
  | "CIRCUIT_OPEN";
type InspectorStatusTab = "ALL" | "OK_200" | "RATE_429" | "ERRORS";

const INSPECTOR_AUDIT_FILTERS: { id: InspectorAuditScope; label: string; slug: string }[] = [
  { id: "ALL", label: "All Logs", slug: "all" },
  { id: "SECURITY_AUDIT", label: "Security Audit", slug: "security-audit" },
  { id: "FAILOVER", label: "Failovers", slug: "failovers" },
  { id: "ERRORS", label: "4xx/5xx", slug: "errors" },
  { id: "HIGH_LATENCY", label: ">300ms", slug: "high-latency" },
  { id: "CIRCUIT_OPEN", label: "Circuit Open", slug: "circuit-open" },
];

function isSecurityAuditEvent(log: TelemetryEntry): boolean {
  return (
    log.statusCode === 401 ||
    log.statusCode === 403 ||
    log.statusCode === 429 ||
    log.circuitBreaker === "OPEN" ||
    log.fallbackTriggered ||
    computeTelemetryAnomalyFlag(log) !== "NOMINAL"
  );
}

const INSPECTOR_STATUS_TABS: {
  id: InspectorStatusTab;
  label: string;
  slug: string;
  activeClass: string;
  badgeClass: string;
}[] = [
  {
    id: "ALL",
    label: "All",
    slug: "all",
    activeClass: "bg-[#00F0FF]/20 border-[#00F0FF]/70 text-[#00F0FF]",
    badgeClass: "bg-[#00F0FF]/25 text-[#00F0FF]",
  },
  {
    id: "OK_200",
    label: "200 OK",
    slug: "200-ok",
    activeClass: "bg-[#10B981]/20 border-[#10B981]/70 text-[#10B981]",
    badgeClass: "bg-[#10B981]/25 text-[#10B981]",
  },
  {
    id: "RATE_429",
    label: "429 Rate Limited",
    slug: "429-rate-limited",
    activeClass: "bg-[#F59E0B]/20 border-[#F59E0B]/70 text-[#F59E0B]",
    badgeClass: "bg-[#F59E0B]/25 text-[#F59E0B]",
  },
  {
    id: "ERRORS",
    label: "Errors",
    slug: "errors",
    activeClass: "bg-[#EF4444]/20 border-[#EF4444]/70 text-[#EF4444]",
    badgeClass: "bg-[#EF4444]/25 text-[#EF4444]",
  },
];

function matchesInspectorStatusTab(log: TelemetryEntry, tab: InspectorStatusTab): boolean {
  if (tab === "OK_200") return log.statusCode === 200 && !log.fallbackTriggered;
  if (tab === "RATE_429") return log.statusCode === 429 || log.fallbackTriggered;
  if (tab === "ERRORS") return log.statusCode >= 400;
  return true;
}

export function InspectorView({
  logs,
  onDeleteLog,
  onCountLogsOlderThan,
  onPruneLogsOlderThan,
}: {
  logs: TelemetryEntry[];
  onDeleteLog: (id: string) => void;
  onCountLogsOlderThan?: (days: number) => Promise<number>;
  onPruneLogsOlderThan?: (days: number) => Promise<number>;
}) {
  const [auditScope, setAuditScope] = useState<InspectorAuditScope>("ALL");
  const [statusTab, setStatusTab] = useState<InspectorStatusTab>("ALL");
  const [searchQuery, setSearchQuery] = useState("");
  const [batchMode, setBatchMode] = useState(false);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [exportNotice, setExportNotice] = useState<string | null>(null);
  const [retentionDays, setRetentionDays] = useState<7 | 30 | 90>(30);
  const [pruneModalOpen, setPruneModalOpen] = useState(false);
  const [countingPrune, setCountingPrune] = useState(false);
  const [pruningLogs, setPruningLogs] = useState(false);
  const [prunePreviewCount, setPrunePreviewCount] = useState(0);
  const [pruneLocalCount, setPruneLocalCount] = useState(0);
  const [pruneError, setPruneError] = useState<string | null>(null);

  async function openPrunePreview(days: 7 | 30 | 90) {
    setRetentionDays(days);
    const cutoffMs = Date.now() - days * 86_400_000;
    const localCount = logs.filter((l) => l.createdAtMs < cutoffMs).length;
    setPruneLocalCount(localCount);
    setPrunePreviewCount(localCount);
    setPruneError(null);
    setCountingPrune(true);
    setPruneModalOpen(true);
    try {
      if (onCountLogsOlderThan) {
        const cloudCount = await onCountLogsOlderThan(days);
        setPrunePreviewCount(Math.max(localCount, cloudCount));
      }
    } catch (err) {
      setPruneError(
        err instanceof Error
          ? `Showing local estimate (${err.message}).`
          : "Showing local estimate (cloud count unavailable)."
      );
    } finally {
      setCountingPrune(false);
    }
  }

  async function confirmPruneLogs() {
    if (!onPruneLogsOlderThan || pruningLogs) return;
    setPruningLogs(true);
    setPruneError(null);
    try {
      const deleted = await onPruneLogsOlderThan(retentionDays);
      setSelectedIds([]);
      setPruneModalOpen(false);
      setExportNotice(
        `Pruned ${deleted} telemetry log${deleted === 1 ? "" : "s"} older than ${retentionDays} days.`
      );
      window.setTimeout(() => setExportNotice(null), 4000);
    } catch (err) {
      setPruneError(
        err instanceof Error ? `Cleanup failed: ${err.message}` : "Retention cleanup failed."
      );
    } finally {
      setPruningLogs(false);
    }
  }

  const normalizedQuery = searchQuery.trim().toLowerCase();
  const scopeAndSearchLogs = logs.filter((log) => {
    const matchesScope =
      auditScope === "SECURITY_AUDIT"
        ? isSecurityAuditEvent(log)
        : auditScope === "FAILOVER"
          ? log.fallbackTriggered || log.statusCode === 429
          : auditScope === "ERRORS"
            ? log.statusCode >= 400
            : auditScope === "HIGH_LATENCY"
              ? log.latencyMs > 300
              : auditScope === "CIRCUIT_OPEN"
                ? log.circuitBreaker === "OPEN"
                : true;
    const matchesQuery =
      !normalizedQuery ||
      String(log.statusCode).includes(normalizedQuery) ||
      log.provider.toLowerCase().includes(normalizedQuery);
    return matchesScope && matchesQuery;
  });

  const statusCounts: Record<InspectorStatusTab, number> = {
    ALL: scopeAndSearchLogs.length,
    OK_200: scopeAndSearchLogs.filter((l) => matchesInspectorStatusTab(l, "OK_200")).length,
    RATE_429: scopeAndSearchLogs.filter((l) => matchesInspectorStatusTab(l, "RATE_429")).length,
    ERRORS: scopeAndSearchLogs.filter((l) => matchesInspectorStatusTab(l, "ERRORS")).length,
  };

  const filteredLogs = scopeAndSearchLogs.filter((log) =>
    matchesInspectorStatusTab(log, statusTab)
  );

  const visibleIdSet = new Set(filteredLogs.map((l) => l.id));
  const validSelectedIds = selectedIds.filter((id) => visibleIdSet.has(id));
  const targetLogs =
    batchMode && validSelectedIds.length > 0
      ? filteredLogs.filter((l) => validSelectedIds.includes(l.id))
      : filteredLogs;

  const activeFilterMeta =
    INSPECTOR_AUDIT_FILTERS.find((f) => f.id === auditScope) ?? INSPECTOR_AUDIT_FILTERS[0];
  const activeStatusMeta =
    INSPECTOR_STATUS_TABS.find((t) => t.id === statusTab) ?? INSPECTOR_STATUS_TABS[0];
  const scopeSlug =
    batchMode && validSelectedIds.length > 0
      ? `selected-${validSelectedIds.length}`
      : statusTab !== "ALL" && auditScope !== "ALL"
        ? `${activeFilterMeta.slug}-${activeStatusMeta.slug}`
        : statusTab !== "ALL"
          ? activeStatusMeta.slug
          : activeFilterMeta.slug;

  const failoverCount = targetLogs.filter((l) => l.fallbackTriggered || l.statusCode === 429).length;
  const anomalyCount = targetLogs.filter(
    (l) => computeTelemetryAnomalyFlag(l) !== "NOMINAL"
  ).length;

  function triggerDownload(content: string, mimeType: string, filename: string, notice: string) {
    const blob = new Blob([content], { type: mimeType });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = filename;
    document.body.appendChild(anchor);
    anchor.click();
    document.body.removeChild(anchor);
    URL.revokeObjectURL(url);
    setExportNotice(notice);
    window.setTimeout(() => setExportNotice(null), 3200);
  }

  const complianceExportLogs = logs.filter(
    (log) =>
      isSecurityAuditEvent(log) &&
      (!normalizedQuery ||
        String(log.statusCode).includes(normalizedQuery) ||
        log.provider.toLowerCase().includes(normalizedQuery))
  );

  function handleExportComplianceCsv() {
    if (complianceExportLogs.length === 0) return;
    const csv = buildRawTelemetryBatchCsv(complianceExportLogs);
    triggerDownload(
      csv,
      "text/csv;charset=utf-8;",
      getRawTelemetryBatchCsvFilename("compliance-audit"),
      `Compliance CSV exported (${complianceExportLogs.length} filtered security events)`
    );
  }

  function handleExportBatchCsv() {
    if (targetLogs.length === 0) return;
    const csv = buildRawTelemetryBatchCsv(targetLogs);
    triggerDownload(
      csv,
      "text/csv;charset=utf-8;",
      getRawTelemetryBatchCsvFilename(scopeSlug),
      `Batch CSV exported (${targetLogs.length} events · ${scopeSlug})`
    );
  }

  function handleExportBatchJson() {
    if (targetLogs.length === 0) return;
    const json = buildRawTelemetryBatchJson(targetLogs, scopeSlug);
    triggerDownload(
      json,
      "application/json;charset=utf-8;",
      getRawTelemetryBatchJsonFilename(scopeSlug),
      `Batch JSON audit exported (${targetLogs.length} events · ${scopeSlug})`
    );
  }

  function toggleSelect(id: string) {
    setSelectedIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-extrabold text-[#F1F5F9]">Traffic Inspector</h1>
          <p className="text-xs text-[#94A3B8]">
            Live Firestore request logs with batch CSV/JSON security audit exports
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={handleExportComplianceCsv}
            disabled={complianceExportLogs.length === 0}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-[#F59E0B]/55 bg-[#F59E0B]/15 hover:bg-[#F59E0B]/25 disabled:opacity-40 text-[#F59E0B] text-xs font-bold transition cursor-pointer"
          >
            <ShieldAlert className="w-3.5 h-3.5" />
            Compliance CSV ({complianceExportLogs.length})
          </button>
          <span className="inline-flex items-center gap-2 px-3 py-1.5 rounded-xl bg-[#10B981]/15 text-[#10B981] text-xs font-bold">
            <Activity className="w-3.5 h-3.5" />
            {logs.length} Events
          </span>
        </div>
      </div>

      {/* CSV / JSON Batch Export & Security Audit Toolbar */}
      <div className="rounded-2xl bg-[#0E1320] border border-[#243047] p-4 space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <div className="h-9 w-9 rounded-xl bg-[#00F0FF]/15 flex items-center justify-center shrink-0">
              <ShieldCheck className="w-4 h-4 text-[#00F0FF]" />
            </div>
            <div>
              <div className="text-sm font-bold text-[#F1F5F9]">Batch Audit Export Toolbar</div>
              <div className="text-[11px] font-mono text-[#64748B]">
                {targetLogs.length} ready · {failoverCount} failover · {anomalyCount} anomaly flagged
              </div>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => {
                setBatchMode((v) => !v);
                setSelectedIds([]);
              }}
              className={`px-3 py-1.5 rounded-xl text-xs font-semibold border transition cursor-pointer ${
                batchMode
                  ? "bg-[#A855F7]/15 border-[#A855F7]/50 text-[#A855F7]"
                  : "bg-[#131927] border-[#243047] text-[#94A3B8] hover:text-[#F1F5F9]"
              }`}
            >
              {batchMode ? "Done Selecting" : "Select Batch"}
            </button>
            <button
              type="button"
              onClick={handleExportBatchCsv}
              disabled={targetLogs.length === 0}
              className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl border border-[#00F0FF]/50 bg-[#00F0FF]/15 hover:bg-[#00F0FF]/25 disabled:opacity-40 text-[#00F0FF] text-xs font-bold transition cursor-pointer"
            >
              <Download className="w-3.5 h-3.5" />
              Batch CSV ({targetLogs.length})
            </button>
            <button
              type="button"
              onClick={handleExportBatchJson}
              disabled={targetLogs.length === 0}
              className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl border border-[#A855F7]/50 bg-[#A855F7]/15 hover:bg-[#A855F7]/25 disabled:opacity-40 text-[#A855F7] text-xs font-bold transition cursor-pointer"
            >
              <FileJson className="w-3.5 h-3.5" />
              Batch JSON ({targetLogs.length})
            </button>
          </div>
        </div>

        {/* Instant Quick-Filter Search (HTTP Status Code & Provider Name) */}
        <div className="relative">
          <Search className="w-4 h-4 text-[#64748B] absolute left-3.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Filter by HTTP status (e.g. 200, 429) or provider name..."
            className="w-full rounded-xl bg-[#131927] border border-[#243047] pl-10 pr-9 py-2 text-xs text-[#F1F5F9] placeholder-[#64748B] focus:outline-none focus:border-[#00F0FF]"
          />
          {searchQuery && (
            <button
              type="button"
              onClick={() => setSearchQuery("")}
              aria-label="Clear quick filter search"
              className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 rounded-md text-[#94A3B8] hover:text-[#F1F5F9] cursor-pointer"
            >
              <X className="w-3.5 h-3.5" />
            </button>
          )}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-[#243047]/70">
          <div className="flex flex-wrap gap-1.5">
            {INSPECTOR_AUDIT_FILTERS.map((f) => {
              const selected = auditScope === f.id;
              const isCompliance = f.id === "SECURITY_AUDIT";
              return (
                <button
                  key={f.id}
                  type="button"
                  onClick={() => setAuditScope(f.id)}
                  className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-[11px] font-semibold border transition cursor-pointer ${
                    selected
                      ? isCompliance
                        ? "bg-[#F59E0B]/20 border-[#F59E0B]/70 text-[#F59E0B]"
                        : "bg-[#00F0FF]/20 border-[#00F0FF]/60 text-[#00F0FF]"
                      : isCompliance
                        ? "bg-[#131927] border-[#F59E0B]/35 text-[#FDE68A] hover:text-[#F59E0B]"
                        : "bg-[#131927] border-[#243047] text-[#94A3B8] hover:text-[#F1F5F9]"
                  }`}
                >
                  {isCompliance && <ShieldAlert className="w-3 h-3" />}
                  {f.label}
                </button>
              );
            })}
          </div>

          {batchMode && filteredLogs.length > 0 && (
            <div className="flex items-center gap-2 text-[11px] font-mono">
              <span className="text-[#A855F7]">
                {validSelectedIds.length}/{filteredLogs.length} selected
              </span>
              <button
                type="button"
                onClick={() => setSelectedIds(filteredLogs.map((l) => l.id))}
                className="text-[#00F0FF] hover:underline cursor-pointer"
              >
                Select All
              </button>
              <button
                type="button"
                onClick={() => setSelectedIds([])}
                className="text-[#64748B] hover:text-[#F1F5F9] cursor-pointer"
              >
                Clear
              </button>
            </div>
          )}
        </div>

        {auditScope === "SECURITY_AUDIT" && (
          <div className="rounded-xl bg-[#F59E0B]/10 border border-[#F59E0B]/40 px-3 py-2 flex flex-wrap items-center gap-2 text-[11px] font-mono text-[#F59E0B]">
            <ShieldAlert className="w-3.5 h-3.5 shrink-0" />
            <span>
              Compliance subset · 401/403:{" "}
              {targetLogs.filter((l) => l.statusCode === 401 || l.statusCode === 403).length} · 429:{" "}
              {targetLogs.filter((l) => l.statusCode === 429).length} · Trips:{" "}
              {targetLogs.filter((l) => l.circuitBreaker === "OPEN").length} · Failovers:{" "}
              {targetLogs.filter((l) => l.fallbackTriggered).length}
            </span>
          </div>
        )}

        {exportNotice && (
          <div className="rounded-xl bg-[#10B981]/15 border border-[#10B981]/40 px-3 py-2 flex items-center gap-2 text-xs text-[#10B981] font-medium">
            <Check className="w-3.5 h-3.5 shrink-0" />
            <span>{exportNotice}</span>
          </div>
        )}
      </div>

      {/* Log Retention Cleanup Utility (7 / 30 / 90 days) */}
      <div className="rounded-2xl bg-[#0E1320] border border-[#243047] p-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className="h-9 w-9 rounded-xl bg-[#F97316]/15 flex items-center justify-center shrink-0">
            <Trash2 className="w-4 h-4 text-[#F97316]" />
          </div>
          <div className="min-w-0">
            <div className="text-sm font-bold text-[#F1F5F9]">Log Retention Cleanup</div>
            <div className="text-[11px] text-[#64748B]">
              Prune raw telemetry logs older than {retentionDays} days (local state + Firestore)
            </div>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2 shrink-0">
          <div className="inline-flex rounded-xl bg-[#131927] border border-[#243047] p-1 text-xs">
            {([7, 30, 90] as const).map((days) => {
              const selected = retentionDays === days;
              return (
                <button
                  key={days}
                  type="button"
                  onClick={() => setRetentionDays(days)}
                  aria-pressed={selected}
                  className={`px-2.5 py-1 rounded-lg font-mono text-[11px] font-bold transition cursor-pointer ${
                    selected
                      ? "bg-[#F97316]/20 text-[#F97316] border border-[#F97316]/50"
                      : "text-[#94A3B8] hover:text-[#F1F5F9] border border-transparent"
                  }`}
                >
                  &gt;{days}d
                </button>
              );
            })}
          </div>
          <button
            type="button"
            onClick={() => void openPrunePreview(retentionDays)}
            disabled={pruningLogs || !onPruneLogsOlderThan}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border border-[#F97316]/55 bg-[#F97316]/15 hover:bg-[#F97316]/25 disabled:opacity-45 text-[#F97316] text-xs font-bold transition cursor-pointer"
          >
            <Trash2 className="w-3.5 h-3.5" />
            Preview &amp; Prune
          </button>
        </div>
      </div>

      {pruneModalOpen && (
        <div
          className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="retention-prune-title"
        >
          <div className="w-full max-w-md rounded-2xl bg-[#131927] border border-[#243047] p-6 space-y-4 shadow-2xl">
            <div className="flex items-start gap-3">
              <div className="h-10 w-10 rounded-xl bg-[#EF4444]/15 flex items-center justify-center shrink-0">
                <AlertTriangle className="w-5 h-5 text-[#EF4444]" />
              </div>
              <div>
                <h3
                  id="retention-prune-title"
                  className="text-base font-bold text-[#F1F5F9]"
                >
                  Prune Logs Older Than {retentionDays} Days
                </h3>
                <p className="text-xs text-[#94A3B8] mt-0.5">
                  Confirmation required before permanently deleting raw telemetry logs.
                </p>
              </div>
            </div>

            {countingPrune ? (
              <div className="rounded-xl bg-[#0E1320] border border-[#243047] px-4 py-3 text-xs font-mono text-[#00F0FF]">
                Checking local state and Firestore records...
              </div>
            ) : (
              <div
                className={`rounded-xl bg-[#0E1320] border px-4 py-3 space-y-1 ${
                  prunePreviewCount > 0 ? "border-[#EF4444]/45" : "border-[#243047]"
                }`}
              >
                <div
                  className={`text-sm font-bold font-mono ${
                    prunePreviewCount > 0 ? "text-[#EF4444]" : "text-[#10B981]"
                  }`}
                >
                  {prunePreviewCount} log{prunePreviewCount === 1 ? "" : "s"} will be pruned
                </div>
                <div className="text-[11px] text-[#64748B]">
                  {prunePreviewCount === pruneLocalCount
                    ? "Matches all loaded and Firestore-synced records."
                    : `${pruneLocalCount} loaded locally · ${prunePreviewCount - pruneLocalCount} archived in Firestore.`}
                </div>
              </div>
            )}

            {pruneError && (
              <div className="rounded-xl bg-[#F59E0B]/15 border border-[#F59E0B]/40 px-3 py-2 text-xs text-[#F59E0B]">
                {pruneError}
              </div>
            )}

            <p className="text-xs text-[#94A3B8]">
              {prunePreviewCount > 0
                ? "Deleted logs cannot be restored. Recent records inside the retention window will remain intact."
                : `No raw telemetry logs are older than ${retentionDays} days.`}
            </p>

            <div className="flex justify-end gap-2 pt-1">
              <button
                type="button"
                disabled={pruningLogs}
                onClick={() => setPruneModalOpen(false)}
                className="px-4 py-2 rounded-xl border border-[#243047] text-xs font-semibold text-[#CBD5E1] hover:bg-[#1B2335] disabled:opacity-50 cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={countingPrune || pruningLogs || prunePreviewCount === 0}
                onClick={() => void confirmPruneLogs()}
                className="px-4 py-2 rounded-xl bg-[#EF4444] hover:bg-[#DC2626] disabled:opacity-40 text-white text-xs font-bold cursor-pointer"
              >
                {pruningLogs ? "Pruning..." : `Delete ${prunePreviewCount} Log${prunePreviewCount === 1 ? "" : "s"}`}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Quick Status Filter Tabs directly above the telemetry log stream */}
      <div
        role="tablist"
        aria-label="Filter telemetry logs by HTTP status"
        className="flex flex-wrap items-center gap-2"
      >
        {INSPECTOR_STATUS_TABS.map((tab) => {
          const isSelected = statusTab === tab.id;
          return (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={isSelected}
              onClick={() => setStatusTab(tab.id)}
              className={`inline-flex items-center gap-2 px-3 py-2 rounded-xl border text-xs font-semibold transition cursor-pointer ${
                isSelected
                  ? tab.activeClass
                  : "bg-[#131927] border-[#243047] text-[#94A3B8] hover:text-[#F1F5F9]"
              }`}
            >
              <span>{tab.label}</span>
              <span
                className={`px-1.5 py-0.5 rounded-md font-mono text-[10px] font-bold ${
                  isSelected ? tab.badgeClass : "bg-[#0E1320] text-[#64748B]"
                }`}
              >
                {statusCounts[tab.id]}
              </span>
            </button>
          );
        })}
      </div>

      {logs.length === 0 ? (
        <div className="rounded-2xl bg-[#131927] border border-[#243047] p-12 text-center">
          <p className="text-sm font-bold text-[#F1F5F9]">No Traffic Recorded Yet</p>
          <p className="text-xs text-[#64748B] mt-1">
            Send a prompt in the Playground on Web or Android to inspect real-time traces.
          </p>
        </div>
      ) : filteredLogs.length === 0 ? (
        <div className="rounded-2xl bg-[#131927] border border-[#243047] p-10 text-center space-y-2">
          <p className="text-sm font-bold text-[#F1F5F9]">
            No events match &ldquo;{activeStatusMeta.label}&rdquo;
            {auditScope !== "ALL" ? ` · "${activeFilterMeta.label}"` : ""}
            {searchQuery.trim() ? ` · "${searchQuery.trim()}"` : ""}
          </p>
          <button
            type="button"
            onClick={() => {
              setAuditScope("ALL");
              setStatusTab("ALL");
              setSearchQuery("");
            }}
            className="text-xs font-semibold text-[#00F0FF] hover:underline cursor-pointer"
          >
            Reset filters
          </button>
        </div>
      ) : (
        <div className="space-y-2.5">
          {filteredLogs.map((log) => {
            const isSelected = validSelectedIds.includes(log.id);
            const anomaly = computeTelemetryAnomalyFlag(log);
            return (
              <div
                key={log.id}
                onClick={batchMode ? () => toggleSelect(log.id) : undefined}
                className={`rounded-xl bg-[#131927] border p-4 flex flex-wrap items-center justify-between gap-3 transition ${
                  isSelected
                    ? "border-[#A855F7] bg-[#1B2335]/80"
                    : log.fallbackTriggered
                      ? "border-[#EF4444]/50"
                      : "border-[#243047]"
                } ${batchMode ? "cursor-pointer" : ""}`}
              >
                <div className="flex items-start gap-3">
                  {batchMode && (
                    <input
                      type="checkbox"
                      checked={isSelected}
                      onChange={() => toggleSelect(log.id)}
                      onClick={(e) => e.stopPropagation()}
                      aria-label={`Select log ${log.id}`}
                      className="mt-1 accent-[#A855F7] cursor-pointer"
                    />
                  )}
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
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
                      <span className="text-[11px] font-mono text-[#64748B]">
                        · {log.clientAgent}
                      </span>
                      {anomaly !== "NOMINAL" && (
                        <span className="px-1.5 py-0.5 rounded bg-[#F59E0B]/15 text-[#F59E0B] text-[9px] font-mono font-bold">
                          {anomaly}
                        </span>
                      )}
                    </div>
                    <div className="text-xs text-[#94A3B8]">
                      <strong className="text-[#F1F5F9]">{log.provider}</strong> ·{" "}
                      <span className="font-mono">{log.model}</span> · {log.strategy}
                    </div>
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
                    onClick={(e) => {
                      e.stopPropagation();
                      onDeleteLog(log.id);
                    }}
                    aria-label="Delete telemetry log"
                    className="p-1.5 rounded-lg text-[#64748B] hover:text-[#EF4444] hover:bg-[#EF4444]/10 cursor-pointer"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              </div>
            );
          })}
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

function seedWebLatencyHistory(
  providerId: string,
  baselineMs: number,
  circuitState: ProviderConfig["circuitState"]
): number[] {
  const base = circuitState === "OPEN" ? Math.max(520, baselineMs) : Math.max(22, baselineMs);
  let hash = 0;
  for (let i = 0; i < providerId.length; i += 1) {
    hash = (hash * 31 + providerId.charCodeAt(i)) | 0;
  }
  const variance = Math.min(42, Math.max(6, base * 0.14));
  const series: number[] = [];
  for (let i = 0; i < 12; i += 1) {
    const wave = Math.sin((i + (Math.abs(hash) % 7)) * 0.78);
    const ripple = Math.cos(i * 1.3 + (Math.abs(hash) % 3));
    const val = Math.round(base + wave * variance + ripple * variance * 0.45);
    series.push(Math.max(circuitState === "OPEN" ? 480 : 18, val));
  }
  series[series.length - 1] = base;
  return series;
}

function ProviderMiniSparkline({
  providerId,
  providerName,
  circuitState,
  samples,
}: {
  providerId: string;
  providerName: string;
  circuitState: ProviderConfig["circuitState"];
  samples: number[];
}) {
  const pts = samples.length >= 2 ? samples : [120, 120];
  const latest = pts[pts.length - 1];
  const prev = pts[pts.length - 2] ?? latest;
  const delta = latest - prev;
  const minVal = Math.min(...pts);
  const maxVal = Math.max(...pts);
  const avgVal = Math.round(pts.reduce((acc, v) => acc + v, 0) / pts.length);

  const color =
    circuitState === "OPEN" || latest >= 500
      ? "#EF4444"
      : latest >= 250
        ? "#F59E0B"
        : latest < 120
          ? "#10B981"
          : "#00F0FF";

  const deltaColor = delta <= 0 ? "#10B981" : delta > 25 ? "#EF4444" : "#F59E0B";

  const width = 260;
  const height = 42;
  const padX = 5;
  const padY = 5;
  const span = Math.max(24, maxVal - minVal);
  const low = Math.max(0, minVal - span * 0.16);
  const high = maxVal + span * 0.16;
  const range = Math.max(1, high - low);

  const coords = pts.map((v, idx) => ({
    x: padX + (idx / (pts.length - 1)) * (width - padX * 2),
    y: padY + (1 - (v - low) / range) * (height - padY * 2),
  }));

  const linePath = coords.reduce((acc, pt, idx) => {
    if (idx === 0) return `M ${pt.x.toFixed(1)} ${pt.y.toFixed(1)}`;
    const prevPt = coords[idx - 1];
    const midX = ((prevPt.x + pt.x) / 2).toFixed(1);
    return `${acc} C ${midX} ${prevPt.y.toFixed(1)}, ${midX} ${pt.y.toFixed(1)}, ${pt.x.toFixed(1)} ${pt.y.toFixed(1)}`;
  }, "");

  const areaPath = `${linePath} L ${coords[coords.length - 1].x.toFixed(1)} ${(height - padY).toFixed(1)} L ${coords[0].x.toFixed(1)} ${(height - padY).toFixed(1)} Z`;
  const avgY = padY + (1 - (avgVal - low) / range) * (height - padY * 2);
  const gradId = `spark-grad-${providerId}`;
  const lastPt = coords[coords.length - 1];

  return (
    <div
      className="mt-3 rounded-xl bg-[#0E1320] border px-3 py-2 space-y-1.5"
      style={{ borderColor: `${color}45` }}
    >
      <div className="flex flex-wrap items-center justify-between gap-2 text-[10px]">
        <div className="flex items-center gap-1.5 font-bold tracking-wide" style={{ color }}>
          <span
            className="h-1.5 w-1.5 rounded-full animate-pulse"
            style={{ backgroundColor: color }}
          />
          {circuitState === "OPEN" ? "CIRCUIT SPIKE" : "LIVE LATENCY TREND"}
        </div>
        <div className="flex items-center gap-2 font-mono">
          <span className="text-[#64748B]">
            min {minVal} · avg {avgVal} · pk {maxVal}ms
          </span>
          <span
            className="px-1.5 py-0.5 rounded font-bold"
            style={{ color: deltaColor, backgroundColor: `${deltaColor}22` }}
          >
            {delta <= 0 ? `${delta}ms` : `+${delta}ms`}
          </span>
        </div>
      </div>

      <svg
        viewBox={`0 0 ${width} ${height}`}
        className="w-full h-10 overflow-visible"
        role="img"
        aria-label={`${providerName} live latency trend sparkline, latest ${latest}ms`}
      >
        <defs>
          <linearGradient id={gradId} x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor={color} stopOpacity="0.34" />
            <stop offset="100%" stopColor={color} stopOpacity="0.02" />
          </linearGradient>
        </defs>
        <line
          x1={padX}
          y1={avgY}
          x2={width - padX}
          y2={avgY}
          stroke="#243047"
          strokeWidth="1"
          strokeDasharray="4 4"
        />
        <path d={areaPath} fill={`url(#${gradId})`} />
        <path
          d={linePath}
          fill="none"
          stroke={color}
          strokeWidth="1.9"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
        <circle cx={lastPt.x} cy={lastPt.y} r="5" fill={color} opacity="0.28" />
        <circle cx={lastPt.x} cy={lastPt.y} r="2.6" fill={color} />
      </svg>
    </div>
  );
}

const COMBO_COST_PROFILES = [
  { id: "COST_OPTIMIZED", label: "Cost Optimized", mult: 0.06, freePct: 94, cacheDiscount: 18, ttft: 182, note: "Zero-cost first; minimal paid overflow" },
  { id: "FILL_FIRST", label: "Fill-First Quota", mult: 0.08, freePct: 92, cacheDiscount: 15, ttft: 194, note: "Drains primary free pool before advancing" },
  { id: "AUTO", label: "Auto-Combo", mult: 0.14, freePct: 86, cacheDiscount: 26, ttft: 146, note: "13-factor balance of cost, cache & speed" },
  { id: "CACHE_OPTIMIZED", label: "Cache Optimized", mult: 0.16, freePct: 78, cacheDiscount: 45, ttft: 162, note: "Maximizes prefix cache hit discounts" },
  { id: "PRIORITY", label: "Priority Fallback", mult: 0.18, freePct: 82, cacheDiscount: 12, ttft: 178, note: "Ordered failover; low cost on primary pool" },
  { id: "ROUND_ROBIN", label: "Round Robin", mult: 0.24, freePct: 74, cacheDiscount: 10, ttft: 168, note: "Even spread across active gateway nodes" },
  { id: "P2C", label: "Power of Two Choices", mult: 0.28, freePct: 68, cacheDiscount: 14, ttft: 108, note: "Fastest two-node pick for low TTFT" },
  { id: "WEIGHTED", label: "Weighted Distribution", mult: 0.3, freePct: 66, cacheDiscount: 12, ttft: 154, note: "Proportional split tuned to SLA weights" },
  { id: "PIPELINE", label: "Multi-Stage Pipeline", mult: 1.42, freePct: 34, cacheDiscount: 10, ttft: 412, note: "Draft → critique → refine multi-pass chain" },
  { id: "FUSION", label: "Fusion Panel", mult: 2.25, freePct: 22, cacheDiscount: 8, ttft: 495, note: "Parallel panel fan-out + judge synthesis" },
] as const;

const COMMERCIAL_BASELINES = [
  { label: "GPT-4o / Sonnet", inRate: 3.0, outRate: 15.0 },
  { label: "Frontier Reasoning", inRate: 15.0, outRate: 60.0 },
  { label: "Flash Commercial", inRate: 0.75, outRate: 3.0 },
] as const;

const TOKEN_MIX_PRESETS = [
  { label: "70/30 Balanced", inFrac: 0.7 },
  { label: "85/15 Prompt", inFrac: 0.85 },
  { label: "50/50 Chat", inFrac: 0.5 },
] as const;

function calcStrategyMonthlyUsd(
  tokens: number,
  inRate: number,
  outRate: number,
  inFrac: number,
  mult: number,
  cacheDiscount: number,
  rtkOn: boolean
): number {
  const blended = inRate * inFrac + outRate * (1 - inFrac);
  const compFactor = rtkOn ? 1 - 0.62 * inFrac : 1;
  const cacheFactor = 1 - (cacheDiscount / 100) * inFrac;
  return Math.max(0, (tokens / 1_000_000) * blended * mult * compFactor * cacheFactor);
}

function ComboStrategyCostEstimator({
  combos,
  activeComboId,
  onActivate,
}: {
  combos: ComboConfig[];
  activeComboId: string;
  onActivate: (comboId: string) => void;
}) {
  const activeCombo = combos.find((c) => c.id === activeComboId);
  const [expanded, setExpanded] = useState(true);
  const [monthlyTokensM, setMonthlyTokensM] = useState(20);
  const [baselineIdx, setBaselineIdx] = useState(0);
  const [mixIdx, setMixIdx] = useState(0);
  const [rtkOn, setRtkOn] = useState(true);
  const [strategyId, setStrategyId] = useState<string>(
    activeCombo && COMBO_COST_PROFILES.some((p) => p.id === activeCombo.strategy)
      ? activeCombo.strategy
      : "AUTO"
  );

  const tokens = monthlyTokensM * 1_000_000;
  const baseline = COMMERCIAL_BASELINES[baselineIdx];
  const mix = TOKEN_MIX_PRESETS[mixIdx];
  const selected =
    COMBO_COST_PROFILES.find((p) => p.id === strategyId) ?? COMBO_COST_PROFILES[2];

  const blendedRate = baseline.inRate * mix.inFrac + baseline.outRate * (1 - mix.inFrac);
  const baselineCost = (tokens / 1_000_000) * blendedRate;
  const strategyCost = calcStrategyMonthlyUsd(
    tokens,
    baseline.inRate,
    baseline.outRate,
    mix.inFrac,
    selected.mult,
    selected.cacheDiscount,
    rtkOn
  );
  const savingsUsd = baselineCost - strategyCost;
  const savingsPct = baselineCost > 0 ? (savingsUsd / baselineCost) * 100 : 0;

  const ranked = [...COMBO_COST_PROFILES]
    .map((profile) => ({
      profile,
      cost: calcStrategyMonthlyUsd(
        tokens,
        baseline.inRate,
        baseline.outRate,
        mix.inFrac,
        profile.mult,
        profile.cacheDiscount,
        rtkOn
      ),
    }))
    .sort((a, b) => a.cost - b.cost);

  const displayRows = ranked.slice(0, 5);
  if (!displayRows.some((r) => r.profile.id === selected.id)) {
    const found = ranked.find((r) => r.profile.id === selected.id);
    if (found) displayRows.push(found);
  }
  const maxBarCost = Math.max(1, baselineCost * 0.25, ...displayRows.map((r) => r.cost));
  const matchingCombo = combos.find((c) => c.strategy === selected.id);

  return (
    <div className="rounded-2xl bg-[#131927] border border-[#10B981]/50 p-5 space-y-4">
      <button
        type="button"
        onClick={() => setExpanded((v) => !v)}
        className="w-full flex flex-wrap items-center justify-between gap-3 text-left cursor-pointer"
      >
        <div className="flex items-center gap-2.5">
          <div className="h-9 w-9 rounded-xl bg-[#10B981]/15 flex items-center justify-center shrink-0">
            <Calculator className="w-4 h-4 text-[#10B981]" />
          </div>
          <div>
            <div className="text-base font-bold text-[#F1F5F9]">Strategy Cost Estimator</div>
            <div className="text-xs text-[#94A3B8]">
              Project monthly token spending and savings across routing strategies
            </div>
          </div>
        </div>
        <div className="flex items-center gap-2.5">
          <span
            className={`px-2.5 py-1 rounded-lg font-mono text-xs font-bold ${
              savingsUsd >= 0
                ? "bg-[#10B981]/15 text-[#10B981]"
                : "bg-[#EF4444]/15 text-[#EF4444]"
            }`}
          >
            {savingsUsd >= 0 ? `-${savingsPct.toFixed(0)}%` : `+${Math.abs(savingsPct).toFixed(0)}%`}
          </span>
          {expanded ? (
            <ChevronUp className="w-4 h-4 text-[#94A3B8]" />
          ) : (
            <ChevronDown className="w-4 h-4 text-[#94A3B8]" />
          )}
        </div>
      </button>

      {expanded && (
        <div className="space-y-4 pt-2 border-t border-[#243047]">
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
            <div className="space-y-2">
              <div className="text-[11px] font-semibold text-[#94A3B8]">
                Commercial Baseline Tier
              </div>
              <div className="flex flex-wrap gap-1.5">
                {COMMERCIAL_BASELINES.map((tier, idx) => (
                  <button
                    key={tier.label}
                    type="button"
                    onClick={() => setBaselineIdx(idx)}
                    className={`px-2.5 py-1.5 rounded-lg border text-left transition cursor-pointer ${
                      baselineIdx === idx
                        ? "bg-[#1B2335] border-[#00F0FF] text-[#00F0FF]"
                        : "bg-[#0E1320] border-[#243047] text-[#CBD5E1]"
                    }`}
                  >
                    <div className="text-[11px] font-bold">{tier.label}</div>
                    <div className="text-[9px] font-mono text-[#64748B]">
                      ${tier.inRate.toFixed(2)} / ${tier.outRate.toFixed(2)} per 1M
                    </div>
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-2">
              <div className="flex justify-between text-xs">
                <span className="text-[#94A3B8]">Monthly Token Volume</span>
                <span className="font-mono font-bold text-[#00F0FF]">
                  {monthlyTokensM.toFixed(0)}M tok/mo
                </span>
              </div>
              <input
                type="range"
                min={1}
                max={100}
                step={1}
                value={monthlyTokensM}
                onChange={(e) => setMonthlyTokensM(Number(e.target.value))}
                className="w-full accent-[#00F0FF] cursor-pointer"
              />
              <div className="flex flex-wrap gap-1.5">
                {TOKEN_MIX_PRESETS.map((preset, idx) => (
                  <button
                    key={preset.label}
                    type="button"
                    onClick={() => setMixIdx(idx)}
                    className={`px-2 py-1 rounded-md text-[10px] font-semibold border cursor-pointer ${
                      mixIdx === idx
                        ? "bg-[#A855F7]/20 border-[#A855F7]/60 text-[#A855F7]"
                        : "bg-[#0E1320] border-[#243047] text-[#94A3B8]"
                    }`}
                  >
                    {preset.label}
                  </button>
                ))}
                <button
                  type="button"
                  onClick={() => setRtkOn((v) => !v)}
                  className={`px-2 py-1 rounded-md text-[10px] font-bold border cursor-pointer ${
                    rtkOn
                      ? "bg-[#10B981]/20 border-[#10B981]/60 text-[#10B981]"
                      : "bg-[#0E1320] border-[#243047] text-[#64748B]"
                  }`}
                >
                  {rtkOn ? "RTK ON" : "RTK OFF"}
                </button>
              </div>
            </div>

            <div className="grid grid-cols-2 gap-2.5">
              <div className="rounded-xl bg-[#0E1320] border border-[#EF4444]/40 p-3">
                <div className="text-[10px] text-[#64748B]">Commercial Baseline</div>
                <div className="text-lg font-extrabold font-mono text-[#EF4444] mt-0.5">
                  ${baselineCost.toFixed(2)}
                </div>
                <div className="text-[9px] font-mono text-[#64748B]">
                  ${blendedRate.toFixed(2)} blended/1M
                </div>
              </div>
              <div
                className={`rounded-xl bg-[#0E1320] border p-3 ${
                  savingsUsd >= 0 ? "border-[#10B981]/50" : "border-[#F59E0B]/50"
                }`}
              >
                <div className="text-[10px] text-[#64748B] truncate">{selected.label}</div>
                <div
                  className={`text-lg font-extrabold font-mono mt-0.5 ${
                    savingsUsd >= 0 ? "text-[#10B981]" : "text-[#F59E0B]"
                  }`}
                >
                  ${strategyCost.toFixed(2)}
                </div>
                <div className="text-[9px] font-mono font-bold text-[#00F0FF]">
                  {savingsUsd >= 0
                    ? `Save $${(savingsUsd * 12).toFixed(0)}/yr`
                    : `+$${Math.abs(savingsUsd * 12).toFixed(0)}/yr panel`}
                </div>
              </div>
            </div>
          </div>

          <div className="flex flex-wrap gap-1.5">
            {COMBO_COST_PROFILES.map((p) => (
              <button
                key={p.id}
                type="button"
                onClick={() => setStrategyId(p.id)}
                className={`px-2.5 py-1 rounded-lg border text-[11px] font-semibold transition cursor-pointer ${
                  strategyId === p.id
                    ? "bg-[#00F0FF]/20 border-[#00F0FF]/60 text-[#00F0FF]"
                    : "bg-[#0E1320] border-[#243047] text-[#94A3B8] hover:text-[#F1F5F9]"
                }`}
              >
                {p.label}
              </button>
            ))}
          </div>

          <div className="rounded-xl bg-[#1B2335]/60 px-3.5 py-2.5 flex flex-wrap items-center justify-between gap-2">
            <div>
              <div className="text-xs text-[#CBD5E1]">{selected.note}</div>
              <div className="text-[10px] font-mono text-[#00F0FF] mt-0.5">
                Free Pool: {selected.freePct}% · Avg TTFT: {selected.ttft}ms · Cache Discount: -
                {selected.cacheDiscount}%
              </div>
            </div>
            {matchingCombo && matchingCombo.id !== activeComboId && (
              <button
                type="button"
                onClick={() => onActivate(matchingCombo.id)}
                className="px-3 py-1 rounded-lg bg-[#A855F7]/20 border border-[#A855F7]/50 text-[#A855F7] text-[11px] font-bold cursor-pointer"
              >
                Activate {matchingCombo.name}
              </button>
            )}
          </div>

          <div className="space-y-2 pt-2 border-t border-[#243047]/70">
            <div className="text-[11px] font-semibold text-[#94A3B8]">
              Projected Monthly Spend Comparison (click any strategy)
            </div>
            {displayRows.map(({ profile, cost }) => {
              const isSelected = profile.id === selected.id;
              const widthPct = Math.min(100, Math.max(4, (cost / maxBarCost) * 100));
              const diffPct = baselineCost > 0 ? ((baselineCost - cost) / baselineCost) * 100 : 0;
              return (
                <button
                  key={profile.id}
                  type="button"
                  onClick={() => setStrategyId(profile.id)}
                  className={`w-full text-left rounded-lg px-2.5 py-1.5 transition cursor-pointer ${
                    isSelected ? "bg-[#1B2335]" : "hover:bg-[#1B2335]/50"
                  }`}
                >
                  <div className="flex items-center justify-between text-[11px] mb-1">
                    <span
                      className={
                        isSelected ? "text-[#00F0FF] font-bold" : "text-[#F1F5F9] font-medium"
                      }
                    >
                      {profile.label}
                    </span>
                    <span
                      className={`font-mono font-bold ${
                        diffPct >= 0 ? "text-[#10B981]" : "text-[#EF4444]"
                      }`}
                    >
                      ${cost.toFixed(2)}/mo ({diffPct >= 0 ? "-" : "+"}
                      {Math.abs(diffPct).toFixed(0)}%)
                    </span>
                  </div>
                  <div className="h-2 rounded-full bg-[#0E1320] overflow-hidden">
                    <div
                      className={`h-full rounded-full ${
                        cost > baselineCost
                          ? "bg-gradient-to-r from-[#F97316] to-[#EF4444]"
                          : isSelected
                            ? "bg-gradient-to-r from-[#00F0FF] to-[#10B981]"
                            : "bg-gradient-to-r from-[#A855F7] to-[#00F0FF]"
                      }`}
                      style={{ width: `${widthPct}%` }}
                    />
                  </div>
                </button>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}

