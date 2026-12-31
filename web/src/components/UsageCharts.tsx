import type {
  ProviderPercentileMetric,
  ProviderPerformanceMetric,
  ProviderShare,
  TokenSavingsBarGroup,
} from "../lib/usageAnalytics";

export function AreaSparklineSvg({
  id,
  points,
  lineColor,
  fillColor,
}: {
  id: string;
  points: number[];
  lineColor: string;
  fillColor: string;
}) {
  const width = 260;
  const height = 82;
  const leftPad = 24;
  const topPad = 6;
  const bottomPad = 6;
  const chartW = width - leftPad - 6;
  const chartH = height - topPad - bottomPad;

  const coords = points.map((val, idx) => {
    const x = leftPad + (idx / Math.max(1, points.length - 1)) * chartW;
    const y = topPad + chartH * (1 - Math.max(0, Math.min(100, val)) / 100);
    return { x, y };
  });

  let lineD = `M ${coords[0].x} ${coords[0].y}`;
  for (let i = 1; i < coords.length; i++) {
    const prev = coords[i - 1];
    const curr = coords[i];
    const midX = (prev.x + curr.x) / 2;
    lineD += ` C ${midX} ${prev.y}, ${midX} ${curr.y}, ${curr.x} ${curr.y}`;
  }
  const fillD = `${lineD} L ${coords[coords.length - 1].x} ${topPad + chartH} L ${coords[0].x} ${topPad + chartH} Z`;
  const last = coords[coords.length - 1];
  const gradId = `spark-grad-${id}`;

  return (
    <svg viewBox={`0 0 ${width} ${height}`} className="w-full h-20 overflow-visible">
      <defs>
        <linearGradient id={gradId} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor={fillColor} stopOpacity="0.48" />
          <stop offset="100%" stopColor={fillColor} stopOpacity="0.02" />
        </linearGradient>
      </defs>
      {[
        { label: "100", frac: 0 },
        { label: "50", frac: 0.5 },
        { label: "25", frac: 0.85 },
      ].map((tick) => {
        const y = topPad + chartH * tick.frac;
        return (
          <g key={tick.label}>
            <text x={0} y={y + 3} fontSize="8" fill="#64748B" fontFamily="monospace">
              {tick.label}
            </text>
            <line
              x1={leftPad}
              y1={y}
              x2={width}
              y2={y}
              stroke="#243047"
              strokeOpacity="0.45"
              strokeWidth="0.8"
            />
          </g>
        );
      })}
      <path d={fillD} fill={`url(#${gradId})`} />
      <path d={lineD} fill="none" stroke={lineColor} strokeWidth="2.2" strokeLinecap="round" />
      <circle cx={last.x} cy={last.y} r="5" fill={lineColor} fillOpacity="0.28" />
      <circle cx={last.x} cy={last.y} r="2.6" fill={lineColor} />
    </svg>
  );
}

export function GroupedGradientBarSvg({
  groups,
  selectedIndex,
  onSelectGroup,
}: {
  groups: TokenSavingsBarGroup[];
  selectedIndex: number;
  onSelectGroup: (index: number) => void;
}) {
  const width = 460;
  const height = 210;
  const leftAxis = 36;
  const topPad = 22;
  const bottomAxis = 26;
  const chartW = width - leftAxis - 8;
  const chartH = height - topPad - bottomAxis;
  const baseY = topPad + chartH;
  const groupW = chartW / Math.max(1, groups.length);
  const barW = 20;
  const gap = 8;
  const totalBarsW = barW * 3 + gap * 2;

  return (
    <svg viewBox={`0 0 ${width} ${height}`} className="w-full h-52 select-none">
      <defs>
        <linearGradient id="bar-rtk" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#EC4899" />
          <stop offset="100%" stopColor="#A855F7" stopOpacity="0.6" />
        </linearGradient>
        <linearGradient id="bar-cache" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#F97316" />
          <stop offset="100%" stopColor="#F59E0B" stopOpacity="0.55" />
        </linearGradient>
        <linearGradient id="bar-free" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#00F0FF" />
          <stop offset="100%" stopColor="#38BDF8" stopOpacity="0.55" />
        </linearGradient>
      </defs>

      {[100, 80, 60, 40, 20].map((pct) => {
        const y = topPad + chartH * (1 - pct / 100);
        return (
          <g key={pct}>
            <text x={0} y={y + 3} fontSize="9.5" fill="#64748B" fontFamily="monospace">
              {pct}%
            </text>
            <line
              x1={leftAxis}
              y1={y}
              x2={width - 4}
              y2={y}
              stroke="#243047"
              strokeDasharray="4 4"
              strokeWidth="0.9"
            />
          </g>
        );
      })}

      <line x1={leftAxis} y1={topPad} x2={leftAxis} y2={baseY} stroke="#243047" strokeWidth="1" />
      <line x1={leftAxis} y1={baseY} x2={width - 4} y2={baseY} stroke="#243047" strokeWidth="1" />

      {groups.map((group, gIdx) => {
        const startX = leftAxis + gIdx * groupW;
        const isSelected = gIdx === selectedIndex;
        const barsStartX = startX + (groupW - totalBarsW) / 2;
        const vals = [
          { pct: group.rtkSavedPercent, fill: "url(#bar-rtk)" },
          { pct: group.cacheHitPercent, fill: "url(#bar-cache)" },
          { pct: group.freeRoutedPercent, fill: "url(#bar-free)" },
        ];

        return (
          <g
            key={group.label}
            onClick={() => onSelectGroup(gIdx)}
            className="cursor-pointer"
          >
            <rect
              x={startX + 6}
              y={topPad - 8}
              width={groupW - 12}
              height={chartH + 10}
              rx={10}
              fill={isSelected ? "#1B2335" : "transparent"}
              fillOpacity={isSelected ? 0.65 : 0}
            />
            {vals.map((bar, bIdx) => {
              const h = Math.max(4, chartH * (bar.pct / 100));
              const x = barsStartX + bIdx * (barW + gap);
              const y = baseY - h;
              return (
                <g key={bIdx}>
                  <rect x={x} y={y} width={barW} height={h} rx={5} fill={bar.fill} />
                  <text
                    x={x + barW / 2}
                    y={y - 5}
                    textAnchor="middle"
                    fontSize="9"
                    fill="#CBD5E1"
                    fontFamily="monospace"
                  >
                    {Math.round(bar.pct)}%
                  </text>
                </g>
              );
            })}
            <text
              x={startX + groupW / 2}
              y={baseY + 17}
              textAnchor="middle"
              fontSize="11"
              fontWeight={isSelected ? "700" : "500"}
              fill={isSelected ? "#00F0FF" : "#94A3B8"}
            >
              {group.label}
            </text>
          </g>
        );
      })}
    </svg>
  );
}

export function EfficiencyDonutSvg({
  percentage,
  primaryColor,
  secondaryColor,
}: {
  percentage: number;
  primaryColor: string;
  secondaryColor: string;
}) {
  const size = 68;
  const stroke = 7;
  const r = (size - stroke) / 2;
  const circ = 2 * Math.PI * r;
  const dash = (Math.max(0, Math.min(100, percentage)) / 100) * circ;

  return (
    <div className="relative w-16 h-16 shrink-0 flex items-center justify-center">
      <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} className="-rotate-90">
        <circle
          cx={size / 2}
          cy={size / 2}
          r={r}
          fill="none"
          stroke={secondaryColor}
          strokeOpacity="0.28"
          strokeWidth={stroke}
        />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={r}
          fill="none"
          stroke={primaryColor}
          strokeWidth={stroke}
          strokeLinecap="round"
          strokeDasharray={`${dash} ${circ - dash}`}
        />
      </svg>
      <span className="absolute text-xs font-bold font-mono text-[#F1F5F9]">
        {percentage}%
      </span>
    </div>
  );
}

export function VariableRadiusRosePieSvg({
  shares,
  selectedIndex,
  onSelectSlice,
}: {
  shares: ProviderShare[];
  selectedIndex: number;
  onSelectSlice: (idx: number) => void;
}) {
  const size = 168;
  const cx = size / 2;
  const cy = size / 2;
  const maxR = 72;
  const total = Math.max(1, shares.reduce((acc, s) => acc + s.sharePercent, 0));
  const maxShare = Math.max(1, ...shares.map((s) => s.sharePercent));

  let startDeg = -90;

  return (
    <svg viewBox={`0 0 ${size} ${size}`} className="w-40 h-40 shrink-0 select-none">
      {shares.map((share, idx) => {
        const sweep = (share.sharePercent / total) * 360;
        const endDeg = startDeg + sweep;
        const isSelected = idx === selectedIndex;
        const ratio = Math.max(0.45, Math.min(1, share.sharePercent / maxShare));
        const r = Math.min(maxR, maxR * (0.62 + 0.32 * ratio) + (isSelected ? 5 : 0));

        const startRad = (startDeg * Math.PI) / 180;
        const endRad = (endDeg * Math.PI) / 180;
        const x1 = cx + r * Math.cos(startRad);
        const y1 = cy + r * Math.sin(startRad);
        const x2 = cx + r * Math.cos(endRad);
        const y2 = cy + r * Math.sin(endRad);
        const largeArc = sweep > 180 ? 1 : 0;
        const d = `M ${cx} ${cy} L ${x1} ${y1} A ${r} ${r} 0 ${largeArc} 1 ${x2} ${y2} Z`;

        const midRad = ((startDeg + sweep / 2) * Math.PI) / 180;
        const lx = cx + r * 0.6 * Math.cos(midRad);
        const ly = cy + r * 0.6 * Math.sin(midRad);

        startDeg = endDeg;

        return (
          <g
            key={share.providerId}
            onClick={() => onSelectSlice(idx)}
            className="cursor-pointer transition-opacity hover:opacity-95"
          >
            <path
              d={d}
              fill={share.accent}
              stroke={isSelected ? "#F1F5F9" : "#0B0F19"}
              strokeWidth={isSelected ? 2 : 1.5}
            />
            {sweep >= 24 && (
              <text
                x={lx}
                y={ly + 3}
                textAnchor="middle"
                fontSize="10"
                fontWeight="700"
                fill="#0B0F19"
                fontFamily="monospace"
              >
                {Math.round(share.sharePercent)}%
              </text>
            )}
          </g>
        );
      })}
      <circle cx={cx} cy={cy} r={8} fill="#0B0F19" stroke="#243047" strokeWidth="1.2" />
    </svg>
  );
}

export function ProviderLatencyThroughputSvg({
  metrics,
  selectedIndex,
  onSelectProvider,
}: {
  metrics: ProviderPerformanceMetric[];
  selectedIndex: number;
  onSelectProvider: (idx: number) => void;
}) {
  if (metrics.length === 0) return null;

  const maxLatency = Math.max(100, ...metrics.map((m) => m.latencyMs));
  const maxThroughput = Math.max(100, ...metrics.map((m) => m.throughputTps));

  const width = 560;
  const rowH = 54;
  const topPad = 14;
  const bottomPad = 16;
  const height = topPad + bottomPad + metrics.length * rowH;

  const leftColW = 104;
  const rightColW = 72;
  const trackX = leftColW;
  const trackW = width - leftColW - rightColW;

  return (
    <svg
      viewBox={`0 0 ${width} ${height}`}
      className="w-full h-auto select-none"
      role="img"
      aria-label="Provider latency and throughput comparison chart"
    >
      <defs>
        <linearGradient id="perf-lat-grad" x1="0" y1="0" x2="1" y2="0">
          <stop offset="0%" stopColor="#00F0FF" stopOpacity="0.65" />
          <stop offset="100%" stopColor="#38BDF8" />
        </linearGradient>
        <linearGradient id="perf-tps-grad" x1="0" y1="0" x2="1" y2="0">
          <stop offset="0%" stopColor="#A855F7" stopOpacity="0.7" />
          <stop offset="100%" stopColor="#EC4899" />
        </linearGradient>
      </defs>

      {[0.25, 0.5, 0.75, 1].map((frac) => {
        const x = trackX + trackW * frac;
        return (
          <line
            key={frac}
            x1={x}
            y1={topPad - 4}
            x2={x}
            y2={height - bottomPad + 4}
            stroke="#243047"
            strokeOpacity="0.6"
            strokeDasharray="4 4"
            strokeWidth="0.9"
          />
        );
      })}

      {metrics.map((item, idx) => {
        const rowY = topPad + idx * rowH;
        const isSelected = idx === selectedIndex;
        const latRatio = Math.max(0.06, Math.min(1, item.latencyMs / maxLatency));
        const tpsRatio = Math.max(0.06, Math.min(1, item.throughputTps / maxThroughput));
        const latW = trackW * latRatio;
        const tpsW = trackW * tpsRatio;

        const barH = 11;
        const latBarY = rowY + 11;
        const tpsBarY = latBarY + barH + 7;

        const statusColor =
          item.circuitState === "OPEN"
            ? "#EF4444"
            : item.circuitState === "HALF_OPEN"
              ? "#F59E0B"
              : "#10B981";

        return (
          <g
            key={item.providerId}
            onClick={() => onSelectProvider(idx)}
            className="cursor-pointer"
          >
            <rect
              x={2}
              y={rowY + 2}
              width={width - 4}
              height={rowH - 6}
              rx={10}
              fill={isSelected ? "#1B2335" : "transparent"}
              fillOpacity={isSelected ? 0.85 : 0}
              stroke={isSelected ? "#00F0FF" : "transparent"}
              strokeOpacity={isSelected ? 0.45 : 0}
              strokeWidth={1}
            />

            {/* Left provider label + circuit status dot */}
            <circle cx={14} cy={rowY + 18} r={3.5} fill={statusColor} />
            <text
              x={24}
              y={rowY + 21}
              fontSize="11.5"
              fontWeight="700"
              fill="#F1F5F9"
            >
              {item.shortCode}
            </text>
            <text
              x={14}
              y={rowY + 36}
              fontSize="9.5"
              fill="#94A3B8"
            >
              {item.providerName.split(" ")[0]}
            </text>

            {/* Latency track + bar */}
            <rect
              x={trackX}
              y={latBarY}
              width={trackW}
              height={barH}
              rx={5.5}
              fill="#0E1320"
            />
            <rect
              x={trackX}
              y={latBarY}
              width={latW}
              height={barH}
              rx={5.5}
              fill="url(#perf-lat-grad)"
              className="transition-all duration-500"
            />

            {/* Throughput track + bar */}
            <rect
              x={trackX}
              y={tpsBarY}
              width={trackW}
              height={barH}
              rx={5.5}
              fill="#0E1320"
            />
            <rect
              x={trackX}
              y={tpsBarY}
              width={tpsW}
              height={barH}
              rx={5.5}
              fill="url(#perf-tps-grad)"
              className="transition-all duration-500"
            />

            {/* Exact numeric readouts on right */}
            <text
              x={width - 10}
              y={latBarY + 9}
              textAnchor="end"
              fontSize="10"
              fontWeight="700"
              fontFamily="monospace"
              fill="#00F0FF"
            >
              {item.latencyMs}ms
            </text>
            <text
              x={width - 10}
              y={tpsBarY + 9}
              textAnchor="end"
              fontSize="10"
              fontWeight="700"
              fontFamily="monospace"
              fill="#EC4899"
            >
              {item.throughputTps} t/s
            </text>
          </g>
        );
      })}
    </svg>
  );
}

export function GatewayPercentileThroughputSvg({
  metrics,
  selectedProviderId,
  onSelectProvider,
}: {
  metrics: ProviderPercentileMetric[];
  selectedProviderId: string | null;
  onSelectProvider: (providerId: string) => void;
}) {
  if (metrics.length === 0) return null;

  const rawMax = Math.max(300, ...metrics.map((m) => m.p99Ms));
  const maxP99 = Math.ceil(rawMax / 100) * 100;
  const maxTps = Math.max(100, ...metrics.map((m) => m.throughputTps));

  const width = 580;
  const rowH = 50;
  const topPad = 24;
  const bottomPad = 14;
  const height = topPad + bottomPad + metrics.length * rowH;

  const leftColW = 92;
  const rightColW = 92;
  const trackX = leftColW;
  const trackW = width - leftColW - rightColW;

  return (
    <svg
      viewBox={`0 0 ${width} ${height}`}
      className="w-full h-auto select-none"
      role="img"
      aria-label="API gateway throughput and p50, p95, p99 latency percentile chart"
    >
      <defs>
        <linearGradient id="pct-tail-grad" x1="0" y1="0" x2="1" y2="0">
          <stop offset="0%" stopColor="#00F0FF" />
          <stop offset="55%" stopColor="#F59E0B" />
          <stop offset="100%" stopColor="#EF4444" />
        </linearGradient>
      </defs>

      {[0, 0.25, 0.5, 0.75, 1].map((frac) => {
        const x = trackX + trackW * frac;
        return (
          <g key={frac}>
            <line
              x1={x}
              y1={topPad - 4}
              x2={x}
              y2={height - bottomPad}
              stroke="#243047"
              strokeOpacity="0.55"
              strokeDasharray={frac === 0 || frac === 1 ? undefined : "4 4"}
              strokeWidth="0.9"
            />
            <text
              x={x}
              y={13}
              textAnchor={frac === 0 ? "start" : frac === 1 ? "end" : "middle"}
              fontSize="9"
              fontFamily="monospace"
              fill="#64748B"
            >
              {Math.round(maxP99 * frac)}ms
            </text>
          </g>
        );
      })}

      {metrics.map((item, idx) => {
        const rowY = topPad + idx * rowH;
        const centerY = rowY + rowH / 2 - 2;
        const isSelected = selectedProviderId === item.providerId;

        const x50 = trackX + trackW * Math.max(0, Math.min(1, item.p50Ms / maxP99));
        const x95 = trackX + trackW * Math.max(0, Math.min(1, item.p95Ms / maxP99));
        const x99 = trackX + trackW * Math.max(0, Math.min(1, item.p99Ms / maxP99));
        const spanW = Math.max(4, x99 - x50);

        const tpsW = 68 * Math.max(0.08, Math.min(1, item.throughputTps / maxTps));
        const statusColor =
          item.circuitState === "OPEN"
            ? "#EF4444"
            : item.circuitState === "HALF_OPEN"
              ? "#F59E0B"
              : "#10B981";

        return (
          <g
            key={item.providerId}
            onClick={() => onSelectProvider(item.providerId)}
            className="cursor-pointer"
          >
            <rect
              x={2}
              y={rowY + 2}
              width={width - 4}
              height={rowH - 8}
              rx={10}
              fill={isSelected ? "#1B2335" : "#0E1320"}
              fillOpacity={isSelected ? 0.92 : 0.65}
              stroke={isSelected ? "#00F0FF" : "#243047"}
              strokeOpacity={isSelected ? 0.65 : 0.55}
              strokeWidth={1}
            />

            {/* Provider code & source badge */}
            <circle cx={15} cy={centerY - 4} r={3.5} fill={statusColor} />
            <text
              x={25}
              y={centerY}
              fontSize="11"
              fontWeight="700"
              fontFamily="monospace"
              fill="#F1F5F9"
            >
              {item.shortCode}
            </text>
            <text
              x={25}
              y={centerY + 13}
              fontSize="8.5"
              fontFamily="monospace"
              fill={item.sourceLabel === "LIVE" ? "#10B981" : "#64748B"}
            >
              {item.sourceLabel}
            </text>

            {/* Full axis track */}
            <rect
              x={trackX}
              y={centerY - 3}
              width={trackW}
              height={6}
              rx={3}
              fill="#1B2335"
            />

            {/* p50 -> p99 tail ribbon */}
            <rect
              x={x50}
              y={centerY - 3.5}
              width={spanW}
              height={7}
              rx={3.5}
              fill="url(#pct-tail-grad)"
            />

            {/* p50 circle */}
            <circle cx={x50} cy={centerY} r={6} fill="#0B0F19" />
            <circle cx={x50} cy={centerY} r={4.2} fill="#00F0FF" />

            {/* p95 diamond */}
            <polygon
              points={`${x95},${centerY - 5.5} ${x95 + 5.5},${centerY} ${x95},${centerY + 5.5} ${x95 - 5.5},${centerY}`}
              fill="#F59E0B"
            />

            {/* p99 cap */}
            <rect
              x={x99 - 2}
              y={centerY - 8}
              width={4}
              height={16}
              rx={2}
              fill="#EF4444"
            />

            {/* Right throughput mini-gauge */}
            <text
              x={width - 12}
              y={centerY - 2}
              textAnchor="end"
              fontSize="10"
              fontWeight="700"
              fontFamily="monospace"
              fill="#EC4899"
            >
              {item.throughputTps} t/s
            </text>
            <rect
              x={width - 80}
              y={centerY + 5}
              width={68}
              height={4.5}
              rx={2.25}
              fill="#1B2335"
            />
            <rect
              x={width - 80}
              y={centerY + 5}
              width={tpsW}
              height={4.5}
              rx={2.25}
              fill="#EC4899"
            />
          </g>
        );
      })}
    </svg>
  );
}
