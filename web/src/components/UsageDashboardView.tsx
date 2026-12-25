import { useMemo, useState } from "react";
import { ArrowDownRight, ArrowRight, ArrowUpRight, Check, Download, ReceiptText } from "lucide-react";
import type { ProviderConfig, TelemetryEntry, UsageTimeframe } from "../types/omniroute";
import {
  buildUsageCsv,
  buildUsageSnapshot,
  formatCompact,
  getUsageCsvFilename,
} from "../lib/usageAnalytics";
import {
  AreaSparklineSvg,
  EfficiencyDonutSvg,
  GroupedGradientBarSvg,
  ProviderLatencyThroughputSvg,
  VariableRadiusRosePieSvg,
} from "./UsageCharts";
import { useCountUp } from "../hooks/useCountUp";
import { AccentThemePicker, type AccentThemeId } from "./AccentThemePicker";

export function UsageDashboardView({
  logs,
  providers,
  accentTheme,
  onSelectAccentTheme,
  onOpenInspector,
}: {
  logs: TelemetryEntry[];
  providers: ProviderConfig[];
  accentTheme: AccentThemeId;
  onSelectAccentTheme: (id: AccentThemeId) => void;
  onOpenInspector: () => void;
}) {
  const [timeframe, setTimeframe] = useState<UsageTimeframe>("DAYS_30");
  const [selectedBarIdx, setSelectedBarIdx] = useState(2);
  const [selectedProviderIdx, setSelectedProviderIdx] = useState<number>(-1);
  const [showLatency, setShowLatency] = useState(false);
  const [sortByLatency, setSortByLatency] = useState(false);
  const [selectedPerfIdx, setSelectedPerfIdx] = useState(0);
  const [csvExported, setCsvExported] = useState(false);
  const [jsonExported, setJsonExported] = useState(false);

  const snapshot = useMemo(
    () => buildUsageSnapshot(logs, providers, timeframe),
    [logs, providers, timeframe]
  );

  const animatedTokensSaved = useCountUp(snapshot.totalTokensSaved, 900);
  const animatedEstCostSaved = useCountUp(snapshot.estCostSavedUsd, 900);
  const animatedTotalRequests = useCountUp(snapshot.totalRequests, 900);
  const animatedFreeTierPercent = useCountUp(snapshot.freeTierRoutedPercent, 900);

  const sortedPerformance = useMemo(() => {
    const copy = [...snapshot.providerPerformance];
    return sortByLatency
      ? copy.sort((a, b) => a.latencyMs - b.latencyMs)
      : copy.sort((a, b) => b.throughputTps - a.throughputTps);
  }, [snapshot.providerPerformance, sortByLatency]);

  const focusedPerf =
    sortedPerformance[Math.min(selectedPerfIdx, Math.max(0, sortedPerformance.length - 1))] ??
    null;

  const selectedGroup = snapshot.barGroups[selectedBarIdx] ?? snapshot.barGroups[0];
  const focusedProvider =
    selectedProviderIdx >= 0 ? snapshot.providerShares[selectedProviderIdx] : null;

  function handleExportCsv() {
    const csv = buildUsageCsv(snapshot, logs, providers);
    const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = getUsageCsvFilename(timeframe);
    document.body.appendChild(anchor);
    anchor.click();
    document.body.removeChild(anchor);
    URL.revokeObjectURL(url);
    setCsvExported(true);
    window.setTimeout(() => setCsvExported(false), 2600);
  }

  function handleExportJson() {
    const json = buildUsageJson(snapshot, logs, providers);
    const blob = new Blob([json], { type: "application/json;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = getUsageJsonFilename(timeframe);
    document.body.appendChild(anchor);
    anchor.click();
    document.body.removeChild(anchor);
    URL.revokeObjectURL(url);
    setJsonExported(true);
    window.setTimeout(() => setJsonExported(false), 2600);
  }

  return (
    <div className="space-y-6">
      {/* Header + Hero KPIs + Timeframe Switcher */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <div
            className="flex items-center gap-2 text-xs font-bold tracking-wider"
            style={{ color: "var(--omni-accent)" }}
          >
            <span
              className="h-2 w-2 rounded-full"
              style={{ backgroundColor: "var(--omni-accent)" }}
            />
            TELEMETRY &amp; TOKEN SAVINGS
          </div>
          <h1 className="text-2xl sm:text-3xl font-extrabold text-[#F1F5F9] mt-0.5">
            API Usage Analytics
          </h1>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <div className="inline-flex rounded-xl bg-[#0E1320] border border-[#243047] p-1 text-xs">
            {(
              [
                ["DAYS_7", "7 Days"],
                ["DAYS_30", "30 Days"],
                ["DAYS_90", "90 Days"],
              ] as const
            ).map(([id, label]) => (
              <button
                key={id}
                type="button"
                onClick={() => {
                  setTimeframe(id);
                  setSelectedProviderIdx(-1);
                }}
                className={`px-3.5 py-1.5 rounded-lg font-semibold transition cursor-pointer ${
                  timeframe === id
                    ? "bg-[#1B2335] text-[#00F0FF] border border-[#00F0FF]/40"
                    : "text-[#64748B] hover:text-[#CBD5E1]"
                }`}
              >
                {label}
              </button>
            ))}
          </div>

          <button
            type="button"
            onClick={handleExportCsv}
            className={`inline-flex items-center gap-2 px-3.5 py-2 rounded-xl border text-xs font-bold transition cursor-pointer ${
              csvExported
                ? "bg-[#10B981]/15 border-[#10B981]/50 text-[#10B981]"
                : "bg-[#00F0FF]/15 hover:bg-[#00F0FF]/25 border-[#00F0FF]/50 text-[#00F0FF]"
            }`}
          >
            {csvExported ? <Check className="w-4 h-4" /> : <Download className="w-4 h-4" />}
            {csvExported ? "CSV Exported" : "Export CSV"}
          </button>

          <button
            type="button"
            onClick={handleExportJson}
            className={`inline-flex items-center gap-2 px-3.5 py-2 rounded-xl border text-xs font-bold transition cursor-pointer ${
              jsonExported
                ? "bg-[#10B981]/15 border-[#10B981]/50 text-[#10B981]"
                : "bg-[#10B981]/15 hover:bg-[#10B981]/25 border-[#10B981]/50 text-[#10B981]"
            }`}
          >
            {jsonExported ? <Check className="w-4 h-4" /> : <Download className="w-4 h-4" />}
            {jsonExported ? "JSON Exported" : "Export JSON"}
          </button>

          <button
            type="button"
            onClick={onOpenInspector}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-[#131927] hover:bg-[#1B2335] border border-[#243047] text-xs font-semibold text-[#CBD5E1] cursor-pointer"
          >
            <ReceiptText className="w-4 h-4 text-[#00F0FF]" />
            Live Logs
          </button>
        </div>
      </div>

      <AccentThemePicker selected={accentTheme} onSelect={onSelectAccentTheme} />

      {/* Hero Totals */}
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <div
          className="rounded-2xl bg-[#131927] border p-5"
          style={{ borderColor: "var(--omni-accent)" }}
        >
          <div className="text-xs font-medium text-[#94A3B8]">Tokens Saved</div>
          <div className="text-3xl font-extrabold font-mono text-[#F1F5F9] mt-1">
            {formatCompact(Math.round(animatedTokensSaved))}
          </div>
          <div className="text-xs font-mono font-semibold text-[#10B981] mt-1">
            ${animatedEstCostSaved.toFixed(2)} est. commercial spend avoided
          </div>
        </div>

        <div className="rounded-2xl bg-[#131927] border border-[#243047] p-5">
          <div className="text-xs font-medium text-[#94A3B8]">Routed Requests</div>
          <div className="text-3xl font-extrabold font-mono text-[#F1F5F9] mt-1">
            {formatCompact(Math.round(animatedTotalRequests))}
          </div>
          <div className="text-xs font-mono font-semibold text-[#00F0FF] mt-1">
            {animatedFreeTierPercent.toFixed(1)}% zero-cost free-tier routed
          </div>
        </div>
      </div>

      {/* 3 Mini Area Sparklines */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        {snapshot.sparklines.map((metric) => (
          <div
            key={metric.id}
            className="rounded-2xl bg-[#131927] border border-[#243047] p-4 flex flex-col justify-between"
          >
            <div className="flex items-center justify-between mb-2">
              <span className="text-xs font-semibold text-[#F1F5F9]">{metric.title}</span>
              <span className="inline-flex items-center gap-0.5 px-2 py-0.5 rounded-lg bg-[#0E1320] border border-[#243047] text-[11px] font-mono font-bold text-[#F1F5F9]">
                {metric.isPositiveTrend ? (
                  <ArrowUpRight className="w-3.5 h-3.5 text-[#10B981]" />
                ) : (
                  <ArrowDownRight className="w-3.5 h-3.5 text-[#EF4444]" />
                )}
                {metric.deltaText}
              </span>
            </div>

            <AreaSparklineSvg
              id={metric.id}
              points={metric.points}
              lineColor={metric.lineColor}
              fillColor={metric.fillColor}
            />

            <div className="flex items-center justify-between pt-3 mt-2 border-t border-[#243047]/60 text-xs">
              <span className="text-[#64748B]">{metric.footerLabel}</span>
              <span className="font-mono font-bold text-[#F1F5F9]">{metric.footerValue}</span>
            </div>
          </div>
        ))}
      </div>

      {/* Middle Row: Grouped Bar Chart + Provider Quick Grid */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
        <div className="xl:col-span-7 rounded-2xl bg-[#131927] border border-[#243047] p-5">
          <div className="flex flex-wrap items-center justify-between gap-2 mb-3">
            <div>
              <h2 className="text-base font-bold text-[#F1F5F9]">Token Savings Chart</h2>
              <p className="text-xs text-[#64748B]">Click any period to inspect breakdown</p>
            </div>
            <div className="flex items-center gap-3 text-[11px] text-[#94A3B8]">
              <LegendDot color="#EC4899" label="RTK Saved" />
              <LegendDot color="#F97316" label="Cache Hit" />
              <LegendDot color="#00F0FF" label="Free Tier" />
            </div>
          </div>

          <GroupedGradientBarSvg
            groups={snapshot.barGroups}
            selectedIndex={selectedBarIdx}
            onSelectGroup={setSelectedBarIdx}
          />

          {selectedGroup && (
            <div className="mt-3 rounded-xl bg-[#0E1320] border border-[#243047]/80 px-4 py-2.5 flex items-center justify-between text-xs">
              <div>
                <div className="font-bold text-[#00F0FF]">{selectedGroup.label} Summary</div>
                <div className="text-[#94A3B8]">
                  {formatCompact(selectedGroup.totalRequests)} requests routed
                </div>
              </div>
              <div className="text-right font-mono">
                <div className="font-bold text-[#10B981]">
                  {formatCompact(selectedGroup.totalTokensSaved)} saved
                </div>
                <div className="text-[11px] text-[#64748B]">
                  RTK {selectedGroup.rtkSavedPercent}% · Free {selectedGroup.freeRoutedPercent}%
                </div>
              </div>
            </div>
          )}
        </div>

        <div className="xl:col-span-5 rounded-2xl bg-[#131927] border border-[#243047] p-5">
          <div className="flex items-center justify-between mb-4">
            <h2 className="text-base font-bold text-[#F1F5F9]">Provider Traffic</h2>
            <div className="inline-flex rounded-lg bg-[#0E1320] p-0.5 border border-[#243047] text-xs">
              <button
                type="button"
                onClick={() => setShowLatency(false)}
                className={`px-2.5 py-1 rounded-md font-semibold cursor-pointer ${
                  !showLatency ? "bg-[#1B2335] text-[#00F0FF]" : "text-[#64748B]"
                }`}
              >
                Tokens
              </button>
              <button
                type="button"
                onClick={() => setShowLatency(true)}
                className={`px-2.5 py-1 rounded-md font-semibold cursor-pointer ${
                  showLatency ? "bg-[#1B2335] text-[#00F0FF]" : "text-[#64748B]"
                }`}
              >
                Latency
              </button>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            {snapshot.providerShares.map((item, idx) => {
              const isSelected = selectedProviderIdx === idx;
              return (
                <button
                  key={item.providerId}
                  type="button"
                  onClick={() => setSelectedProviderIdx(isSelected ? -1 : idx)}
                  style={{ borderColor: isSelected ? item.accent : undefined }}
                  className={`text-left rounded-xl p-3.5 border transition cursor-pointer ${
                    isSelected
                      ? "bg-[#1B2335]"
                      : "bg-[#0E1320] border-[#243047]/80 hover:border-[#334155]"
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2.5 min-w-0">
                      <span
                        className="h-8 w-8 rounded-full flex items-center justify-center font-mono text-xs font-extrabold shrink-0"
                        style={{
                          backgroundColor: `${item.accent}24`,
                          color: item.accent,
                          border: `1px solid ${item.accent}88`,
                        }}
                      >
                        {item.shortCode.slice(0, 1)}
                      </span>
                      <div className="min-w-0">
                        <div className="text-xs font-bold text-[#F1F5F9] truncate">
                          {item.providerName.split(" ")[0]}
                        </div>
                        <div className="text-[11px] font-mono text-[#64748B]">
                          {formatCompact(item.requests)} req
                        </div>
                      </div>
                    </div>
                    <div className="text-right font-mono shrink-0">
                      <div
                        className={`text-xs font-bold ${
                          showLatency ? "text-[#00F0FF]" : "text-[#10B981]"
                        }`}
                      >
                        {showLatency ? `${item.avgLatencyMs}ms` : formatCompact(item.tokensSaved)}
                      </div>
                      <div className="text-[10px] text-[#64748B]">
                        {showLatency ? "TTFT" : `$${Math.round(item.estCostSavedUsd)}`}
                      </div>
                    </div>
                  </div>
                </button>
              );
            })}
          </div>
        </div>
      </div>

      {/* Latency vs. Throughput Breakdown across Active LLM Providers */}
      {sortedPerformance.length > 0 && (
        <div className="rounded-2xl bg-[#131927] border border-[#243047] p-5">
          <div className="flex flex-wrap items-center justify-between gap-3 mb-3">
            <div>
              <h2 className="text-base font-bold text-[#F1F5F9]">Latency vs. Throughput</h2>
              <p className="text-xs text-[#64748B]">
                Active LLM provider median TTFT (ms) compared against streaming speed (tok/s)
              </p>
            </div>

            <div className="flex flex-wrap items-center gap-3">
              <div className="flex items-center gap-3 text-[11px] text-[#94A3B8]">
                <LegendDot color="#00F0FF" label="Latency (ms)" />
                <LegendDot color="#EC4899" label="Throughput (tok/s)" />
              </div>

              <div className="inline-flex rounded-lg bg-[#0E1320] p-0.5 border border-[#243047] text-xs">
                <button
                  type="button"
                  onClick={() => {
                    setSortByLatency(false);
                    setSelectedPerfIdx(0);
                  }}
                  className={`px-2.5 py-1 rounded-md font-semibold cursor-pointer ${
                    !sortByLatency ? "bg-[#1B2335] text-[#EC4899]" : "text-[#64748B]"
                  }`}
                >
                  tok/s
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setSortByLatency(true);
                    setSelectedPerfIdx(0);
                  }}
                  className={`px-2.5 py-1 rounded-md font-semibold cursor-pointer ${
                    sortByLatency ? "bg-[#1B2335] text-[#00F0FF]" : "text-[#64748B]"
                  }`}
                >
                  TTFT
                </button>
              </div>
            </div>
          </div>

          <ProviderLatencyThroughputSvg
            metrics={sortedPerformance}
            selectedIndex={Math.min(selectedPerfIdx, sortedPerformance.length - 1)}
            onSelectProvider={setSelectedPerfIdx}
          />

          {focusedPerf && (
            <div className="mt-3 rounded-xl bg-[#0E1320] border border-[#243047]/80 px-4 py-2.5 flex flex-wrap items-center justify-between gap-2 text-xs">
              <div>
                <div className="font-bold text-[#F1F5F9]">
                  {focusedPerf.providerName}{" "}
                  <span className="font-mono text-[#64748B]">({focusedPerf.circuitState})</span>
                </div>
                <div className="text-[#94A3B8] font-mono text-[11px]">
                  Caps: {formatCompact(focusedPerf.rpmLimit)} RPM ·{" "}
                  {formatCompact(focusedPerf.tpmLimit)} TPM
                </div>
              </div>
              <div className="flex items-center gap-4 font-mono">
                <div className="text-right">
                  <div className="font-bold text-[#00F0FF]">{focusedPerf.latencyMs} ms</div>
                  <div className="text-[10px] text-[#64748B]">Median TTFT</div>
                </div>
                <div className="text-right">
                  <div className="font-bold text-[#EC4899]">{focusedPerf.throughputTps} tok/s</div>
                  <div className="text-[10px] text-[#64748B]">Throughput</div>
                </div>
              </div>
            </div>
          )}
        </div>
      )}

      {/* Bottom Row: 2x2 Efficiency Donuts + Rose Pie Distribution */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
        <div className="xl:col-span-6 rounded-2xl bg-[#131927] border border-[#243047] p-5">
          <h2 className="text-base font-bold text-[#F1F5F9]">Savings Efficiency Rate</h2>
          <p className="text-xs text-[#64748B] mb-4">
            Per-provider RTK compression &amp; free-pool hit rate
          </p>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            {snapshot.providerShares.map((item, idx) => {
              const isSelected = selectedProviderIdx === idx;
              return (
                <button
                  key={item.providerId}
                  type="button"
                  onClick={() => setSelectedProviderIdx(isSelected ? -1 : idx)}
                  style={{ borderColor: isSelected ? item.accent : undefined }}
                  className="flex items-center justify-between rounded-xl bg-[#0E1320] border border-[#243047]/80 hover:border-[#334155] p-3.5 text-left transition cursor-pointer"
                >
                  <div>
                    <div className="text-[11px] font-semibold text-[#94A3B8]">
                      {item.shortCode} rate
                    </div>
                    <div className="text-sm font-bold text-[#F1F5F9]">
                      {item.providerName.split(" ")[0]}
                    </div>
                    <div className="text-[11px] font-mono text-[#64748B]">
                      {Math.round(item.sharePercent)}% traffic
                    </div>
                  </div>
                  <EfficiencyDonutSvg
                    percentage={item.efficiencyPercent}
                    primaryColor={item.accent}
                    secondaryColor={item.secondaryAccent}
                  />
                </button>
              );
            })}
          </div>
        </div>

        <div className="xl:col-span-6 rounded-2xl bg-[#131927] border border-[#243047] p-5">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h2 className="text-base font-bold text-[#F1F5F9]">Traffic Distribution</h2>
              <p className="text-xs text-[#64748B]">Click a slice to inspect provider insights</p>
            </div>
            {focusedProvider && (
              <button
                type="button"
                onClick={() => setSelectedProviderIdx(-1)}
                className="text-xs font-bold text-[#00F0FF] hover:underline cursor-pointer"
              >
                Reset to Overall
              </button>
            )}
          </div>

          <div className="flex flex-col sm:flex-row items-center gap-5">
            <div className="flex flex-col items-center">
              <VariableRadiusRosePieSvg
                shares={snapshot.providerShares}
                selectedIndex={selectedProviderIdx}
                onSelectSlice={(i) => setSelectedProviderIdx(selectedProviderIdx === i ? -1 : i)}
              />
              <span className="text-xs text-[#94A3B8] mt-1.5">
                {focusedProvider ? focusedProvider.providerName : "Overall Share"}
              </span>
            </div>

            <div className="flex-1 space-y-3">
              {focusedProvider ? (
                <>
                  <span
                    className="inline-block px-2.5 py-1 rounded-md text-xs font-bold"
                    style={{
                      backgroundColor: `${focusedProvider.accent}24`,
                      color: focusedProvider.accent,
                    }}
                  >
                    {focusedProvider.providerName} · {Math.round(focusedProvider.sharePercent)}%
                  </span>
                  <p className="text-xs text-[#CBD5E1] leading-relaxed">
                    {focusedProvider.insightSummary}
                  </p>
                  <div className="text-xs font-mono font-semibold text-[#10B981]">
                    Saved: {formatCompact(focusedProvider.tokensSaved)} tok ·{" "}
                    {focusedProvider.avgLatencyMs}ms TTFT
                  </div>
                </>
              ) : (
                <p className="text-xs text-[#CBD5E1] leading-relaxed">
                  {snapshot.overallSummary}
                </p>
              )}

              <div className="grid grid-cols-2 gap-2 pt-1">
                {snapshot.providerShares.map((s) => (
                  <LegendDot
                    key={s.providerId}
                    color={s.accent}
                    label={`${s.shortCode} ${Math.round(s.sharePercent)}%`}
                  />
                ))}
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Cost Estimation Tool & ROI Projection */}
      <CostEstimationCard />

      {/* Recent Routed Activities synced from Firestore */}
      <div className="rounded-2xl bg-[#131927] border border-[#243047] p-5">
        <div className="flex items-center justify-between mb-3">
          <h2 className="text-base font-bold text-[#F1F5F9]">Recent Synced Activities</h2>
          <button
            type="button"
            onClick={onOpenInspector}
            className="inline-flex items-center gap-1 text-xs font-semibold text-[#00F0FF] hover:underline cursor-pointer"
          >
            Inspector <ArrowRight className="w-3.5 h-3.5" />
          </button>
        </div>

        {logs.length === 0 ? (
          <p className="text-xs text-[#64748B] py-4">
            Send a prompt in the Web or Android Playground to populate real-time Firestore telemetry
            here.
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-[#243047] text-[#64748B]">
                  <th className="py-2 pr-3 font-medium">Provider / Model</th>
                  <th className="py-2 px-3 font-medium">Saved</th>
                  <th className="py-2 px-3 font-medium">Latency</th>
                  <th className="py-2 px-3 font-medium">Client</th>
                  <th className="py-2 pl-3 font-medium text-right">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#243047]/50">
                {logs.slice(0, 6).map((log) => (
                  <tr key={log.id} className="hover:bg-[#1B2335]/40">
                    <td className="py-2.5 pr-3">
                      <div className="font-semibold text-[#F1F5F9]">{log.provider}</div>
                      <div className="text-[11px] font-mono text-[#64748B]">{log.model}</div>
                    </td>
                    <td className="py-2.5 px-3 font-mono font-semibold text-[#10B981]">
                      +{log.savedTokens} tok
                    </td>
                    <td className="py-2.5 px-3 font-mono text-[#00F0FF]">{log.latencyMs}ms</td>
                    <td className="py-2.5 px-3 font-mono text-[#94A3B8]">{log.clientAgent}</td>
                    <td className="py-2.5 pl-3 text-right">
                      <span
                        className={`inline-block px-2 py-0.5 rounded-md font-mono font-bold text-[10px] ${
                          log.fallbackTriggered
                            ? "bg-[#F59E0B]/15 text-[#F59E0B]"
                            : "bg-[#10B981]/15 text-[#10B981]"
                        }`}
                      >
                        {log.fallbackTriggered ? "FAILOVER" : `${log.statusCode} OK`}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}

function LegendDot({ color, label }: { color: string; label: string }) {
  return (
    <span className="inline-flex items-center gap-1.5 text-[11px] text-[#94A3B8]">
      <span className="h-2.5 w-2.5 rounded-full shrink-0" style={{ backgroundColor: color }} />
      {label}
    </span>
  );
}

function CostEstimationCard() {
  const [projectedTokens, setProjectedTokens] = useState(5_000_000);
  const [tierIdx, setTierIdx] = useState(0);
  const pricingTiers = [
    { label: "Commercial GPT-4 / Claude", pricePer1k: 0.03, desc: "High-end reasoning" },
    { label: "Standard Flash Tier", pricePer1k: 0.005, desc: "Standard production" },
    { label: "Open-Source / LPU Tier", pricePer1k: 0.0015, desc: "Groq & open weights" },
  ];
  const tier = pricingTiers[tierIdx];
  const costWithoutOmni = (projectedTokens / 1000) * tier.pricePer1k;
  const costWithOmni = costWithoutOmni * (1 - 0.893) * 0.05;
  const monthlySavings = Math.max(0, costWithoutOmni - costWithOmni);

  return (
    <div className="rounded-2xl bg-[#131927] border border-[#10B981]/50 p-5">
      <div className="flex flex-wrap items-center justify-between gap-3 mb-3">
        <div>
          <h2 className="text-base font-bold text-[#F1F5F9]">Cost Estimation Tool</h2>
          <p className="text-xs text-[#64748B]">
            Projected monthly spend based on pricing tiers &amp; RTK compression
          </p>
        </div>
        <span className="px-2.5 py-1 rounded-lg bg-[#10B981]/15 text-[#10B981] text-xs font-bold">
          ROI Optimizer
        </span>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5 mb-4">
        {pricingTiers.map((t, idx) => {
          const selected = idx === tierIdx;
          return (
            <button
              key={t.label}
              type="button"
              onClick={() => setTierIdx(idx)}
              className={`text-left rounded-xl p-3 border transition cursor-pointer ${
                selected ? "bg-[#1B2335] border-[#10B981]" : "bg-[#0E1320] border-[#243047]"
              }`}
            >
              <div className="text-xs font-bold text-[#F1F5F9]">{t.label}</div>
              <div className="text-[11px] font-mono text-[#10B981] mt-0.5">
                ${t.pricePer1k.toFixed(3)}/1k
              </div>
            </button>
          );
        })}
      </div>

      <div className="space-y-2 mb-4">
        <div className="flex justify-between text-xs">
          <span className="text-[#94A3B8]">Projected Monthly Volume</span>
          <span className="font-mono font-bold text-[#00F0FF]">
            {formatCompact(projectedTokens)} tokens
          </span>
        </div>
        <input
          type="range"
          min={500_000}
          max={50_000_000}
          step={500_000}
          value={projectedTokens}
          onChange={(e) => setProjectedTokens(Number(e.target.value))}
          className="w-full accent-[#00F0FF] cursor-pointer"
        />
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-3 border-t border-[#243047]">
        <div className="rounded-xl bg-[#0E1320] border border-[#EF4444]/40 p-3.5">
          <div className="text-xs text-[#94A3B8]">Without OmniRoute</div>
          <div className="text-xl font-extrabold font-mono text-[#EF4444] mt-0.5">
            ${costWithoutOmni.toFixed(2)}
          </div>
          <div className="text-[10px] text-[#64748B]">Standard commercial API spend</div>
        </div>
        <div className="rounded-xl bg-[#0E1320] border border-[#10B981]/50 p-3.5">
          <div className="text-xs text-[#94A3B8]">With OmniRoute RTK</div>
          <div className="text-xl font-extrabold font-mono text-[#10B981] mt-0.5">
            ${costWithOmni.toFixed(2)}
          </div>
          <div className="text-[10px] font-mono font-bold text-[#00F0FF]">
            Save ${monthlySavings.toFixed(2)}/mo
          </div>
        </div>
      </div>
    </div>
  );
}
