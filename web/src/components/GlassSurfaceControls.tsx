import { Sparkles } from "lucide-react";

export type BlurIntensity = "off" | "subtle" | "medium" | "strong";
export type GlassPresetId = "cyberpunk" | "midnight-minimal" | "frosted-glass";

export interface GlassGradientConfig {
  enabled: boolean;
  startColor: string;
  endColor: string;
  angle: number;
  opacity: number;
}

export interface GlassUiPrefs {
  highContrastBorders: boolean;
  blurIntensity: BlurIntensity;
  preset?: GlassPresetId | "custom";
  gradient?: GlassGradientConfig;
}

const STORAGE_KEY = "omniroute_glass_ui_prefs";

export const DEFAULT_GLASS_GRADIENT: GlassGradientConfig = {
  enabled: false,
  startColor: "#00f0ff",
  endColor: "#a855f7",
  angle: 135,
  opacity: 0.14,
};

const DEFAULT_GLASS_PREFS: GlassUiPrefs = {
  highContrastBorders: false,
  blurIntensity: "subtle",
  preset: "custom",
  gradient: DEFAULT_GLASS_GRADIENT,
};

const HEX_COLOR_RE = /^#[0-9a-fA-F]{6}$/;

function sanitizeHexColor(value: unknown, fallback: string): string {
  return typeof value === "string" && HEX_COLOR_RE.test(value.trim())
    ? value.trim().toLowerCase()
    : fallback;
}

function sanitizeGradientConfig(raw: unknown): GlassGradientConfig {
  if (!raw || typeof raw !== "object") return { ...DEFAULT_GLASS_GRADIENT };
  const g = raw as Partial<GlassGradientConfig>;
  const angleNum = Number(g.angle);
  const opacityNum = Number(g.opacity);
  return {
    enabled: Boolean(g.enabled),
    startColor: sanitizeHexColor(g.startColor, DEFAULT_GLASS_GRADIENT.startColor),
    endColor: sanitizeHexColor(g.endColor, DEFAULT_GLASS_GRADIENT.endColor),
    angle: Number.isFinite(angleNum) ? Math.min(360, Math.max(0, Math.round(angleNum))) : 135,
    opacity: Number.isFinite(opacityNum)
      ? Math.min(0.45, Math.max(0, Math.round(opacityNum * 100) / 100))
      : 0.14,
  };
}

function hexToRgba(hex: string, alpha: number): string {
  const safeHex = sanitizeHexColor(hex, "#00f0ff").slice(1);
  const r = parseInt(safeHex.slice(0, 2), 16);
  const g = parseInt(safeHex.slice(2, 4), 16);
  const b = parseInt(safeHex.slice(4, 6), 16);
  const clampedAlpha = Math.min(0.45, Math.max(0, alpha));
  return `rgba(${r}, ${g}, ${b}, ${clampedAlpha.toFixed(2)})`;
}

export function buildGlassGradientCss(gradient?: GlassGradientConfig): string {
  if (!gradient || !gradient.enabled || gradient.opacity <= 0) return "none";
  const safe = sanitizeGradientConfig(gradient);
  const start = hexToRgba(safe.startColor, safe.opacity);
  const end = hexToRgba(safe.endColor, safe.opacity * 0.85);
  return `linear-gradient(${safe.angle}deg, ${start} 0%, ${end} 100%)`;
}

const GLASS_PRESETS: {
  id: GlassPresetId;
  label: string;
  desc: string;
  highContrastBorders: boolean;
  blurIntensity: BlurIntensity;
}[] = [
  {
    id: "cyberpunk",
    label: "Cyberpunk",
    desc: "Neon glow · 20px",
    highContrastBorders: true,
    blurIntensity: "strong",
  },
  {
    id: "midnight-minimal",
    label: "Midnight",
    desc: "Flat matte · 0px",
    highContrastBorders: false,
    blurIntensity: "off",
  },
  {
    id: "frosted-glass",
    label: "Frosted",
    desc: "Crisp frost · 12px",
    highContrastBorders: true,
    blurIntensity: "medium",
  },
];

const BLUR_OPTIONS: { id: BlurIntensity; label: string; px: string }[] = [
  { id: "off", label: "Off", px: "0px" },
  { id: "subtle", label: "Subtle", px: "6px" },
  { id: "medium", label: "Medium", px: "12px" },
  { id: "strong", label: "Strong", px: "20px" },
];

function inferPreset(
  highContrastBorders: boolean,
  blurIntensity: BlurIntensity
): GlassPresetId | "custom" {
  const match = GLASS_PRESETS.find(
    (p) =>
      p.highContrastBorders === highContrastBorders && p.blurIntensity === blurIntensity
  );
  return match ? match.id : "custom";
}

export function readGlassPrefs(): GlassUiPrefs {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_GLASS_PREFS;
    const parsed = JSON.parse(raw) as Partial<GlassUiPrefs>;
    const blurIntensity: BlurIntensity =
      parsed.blurIntensity === "off" ||
      parsed.blurIntensity === "subtle" ||
      parsed.blurIntensity === "medium" ||
      parsed.blurIntensity === "strong"
        ? parsed.blurIntensity
        : "subtle";
    const highContrastBorders = Boolean(parsed.highContrastBorders);
    const savedPreset =
      parsed.preset === "cyberpunk" ||
      parsed.preset === "midnight-minimal" ||
      parsed.preset === "frosted-glass" ||
      parsed.preset === "custom"
        ? parsed.preset
        : inferPreset(highContrastBorders, blurIntensity);
    return {
      highContrastBorders,
      blurIntensity,
      preset: savedPreset,
      gradient: sanitizeGradientConfig(parsed.gradient),
    };
  } catch {
    return DEFAULT_GLASS_PREFS;
  }
}

export function saveGlassPrefs(prefs: GlassUiPrefs): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(prefs));
  } catch {
    // ignore storage errors
  }
}

export function GlassSurfaceControls({
  prefs,
  onChange,
}: {
  prefs: GlassUiPrefs;
  onChange: (next: GlassUiPrefs) => void;
}) {
  const activePreset = prefs.preset ?? inferPreset(prefs.highContrastBorders, prefs.blurIntensity);
  const gradient = sanitizeGradientConfig(prefs.gradient);
  const previewGradientCss =
    gradient.opacity > 0
      ? `linear-gradient(${gradient.angle}deg, ${hexToRgba(gradient.startColor, gradient.opacity)} 0%, ${hexToRgba(gradient.endColor, gradient.opacity * 0.85)} 100%)`
      : "none";

  function updateGradient(patch: Partial<GlassGradientConfig>) {
    onChange({
      ...prefs,
      gradient: sanitizeGradientConfig({ ...gradient, ...patch }),
    });
  }

  return (
    <div className="glass-controls-panel w-80 rounded-2xl bg-[#0E1320]/95 backdrop-blur-md border border-[#243047] shadow-2xl p-4 space-y-3.5 max-h-[82vh] overflow-y-auto transition-all duration-200 ease-out">
      <div className="flex items-center gap-2">
        <Sparkles
          className="w-4 h-4 shrink-0 transition-transform duration-300 ease-out"
          style={{
            color: "var(--omni-accent)",
            transform: gradient.enabled ? "rotate(12deg) scale(1.08)" : "rotate(0deg) scale(1)",
          }}
        />
        <div>
          <div className="text-xs font-bold text-[#F1F5F9]">Glass Surface Controls</div>
          <div className="text-[10px] text-[#64748B]">Saved locally · dark aesthetic preserved</div>
        </div>
      </div>

      {/* One-Tap Quick-Switch Presets */}
      <div className="space-y-1.5 pt-2 border-t border-[#243047]/80">
        <div className="flex items-center justify-between text-[11px]">
          <span className="font-semibold text-[#F1F5F9]">Style Presets</span>
          <span className="font-mono text-[10px] uppercase text-[#64748B] transition-colors duration-200">
            {activePreset === "custom" ? "Custom" : activePreset.replace("-", " ")}
          </span>
        </div>
        <div className="grid grid-cols-3 gap-1.5">
          {GLASS_PRESETS.map((preset) => {
            const selected = activePreset === preset.id;
            return (
              <button
                key={preset.id}
                type="button"
                aria-pressed={selected}
                onClick={() =>
                  onChange({
                    ...prefs,
                    highContrastBorders: preset.highContrastBorders,
                    blurIntensity: preset.blurIntensity,
                    preset: preset.id,
                  })
                }
                className="rounded-xl border px-2 py-2 text-left transition-all duration-200 ease-out active:scale-95 cursor-pointer"
                style={
                  selected
                    ? {
                        backgroundColor: "var(--omni-accent-soft)",
                        borderColor: "var(--omni-accent)",
                        boxShadow: "0 0 12px -4px var(--omni-accent-glow)",
                      }
                    : {
                        backgroundColor: "#131927",
                        borderColor: "#243047",
                      }
                }
              >
                <div
                  className="text-[10px] font-bold leading-tight truncate transition-colors duration-200"
                  style={{ color: selected ? "var(--omni-accent)" : "#F1F5F9" }}
                >
                  {preset.label}
                </div>
                <div className="text-[9px] text-[#64748B] leading-tight mt-0.5 truncate">
                  {preset.desc}
                </div>
              </button>
            );
          })}
        </div>
      </div>

      <div className="flex items-center justify-between gap-3 pt-2 border-t border-[#243047]/80">
        <div>
          <div className="text-xs font-semibold text-[#F1F5F9]">High-Contrast Borders</div>
          <div className="text-[10px] text-[#64748B]">Crisp glassmorphic card edges</div>
        </div>
        <button
          type="button"
          onClick={() => {
            const nextContrast = !prefs.highContrastBorders;
            onChange({
              ...prefs,
              highContrastBorders: nextContrast,
              preset: inferPreset(nextContrast, prefs.blurIntensity),
            });
          }}
          aria-pressed={prefs.highContrastBorders}
          className="px-2.5 py-1 rounded-lg border text-[11px] font-bold transition-all duration-200 ease-out active:scale-95 cursor-pointer shrink-0"
          style={
            prefs.highContrastBorders
              ? {
                  backgroundColor: "var(--omni-accent-soft)",
                  borderColor: "var(--omni-accent)",
                  color: "var(--omni-accent)",
                  boxShadow: "0 0 10px -3px var(--omni-accent-glow)",
                }
              : {
                  backgroundColor: "#131927",
                  borderColor: "#243047",
                  color: "#94A3B8",
                }
          }
        >
          {prefs.highContrastBorders ? "ON" : "OFF"}
        </button>
      </div>

      <div className="space-y-1.5 pt-2 border-t border-[#243047]/80">
        <div className="flex items-center justify-between text-[11px]">
          <span className="font-semibold text-[#F1F5F9]">Backdrop Blur Intensity</span>
          <span className="font-mono text-[#94A3B8] transition-all duration-200">
            {BLUR_OPTIONS.find((o) => o.id === prefs.blurIntensity)?.px ?? "6px"}
          </span>
        </div>
        <div className="grid grid-cols-4 gap-1 bg-[#131927] border border-[#243047] rounded-xl p-1">
          {BLUR_OPTIONS.map((opt) => {
            const active = prefs.blurIntensity === opt.id;
            return (
              <button
                key={opt.id}
                type="button"
                onClick={() =>
                  onChange({
                    ...prefs,
                    blurIntensity: opt.id,
                    preset: inferPreset(prefs.highContrastBorders, opt.id),
                  })
                }
                aria-pressed={active}
                className="px-1.5 py-1 rounded-lg text-[10px] font-bold transition-all duration-200 ease-out active:scale-95 cursor-pointer"
                style={
                  active
                    ? {
                        backgroundColor: "var(--omni-accent-soft)",
                        color: "var(--omni-accent)",
                        boxShadow: "inset 0 0 0 1px var(--omni-accent)",
                      }
                    : { color: "#94A3B8" }
                }
              >
                {opt.label}
              </button>
            );
          })}
        </div>
      </div>

      {/* Custom Glassmorphic Gradient Builder */}
      <div className="space-y-2.5 pt-2 border-t border-[#243047]/80">
        <div className="flex items-center justify-between gap-2">
          <div>
            <div className="text-xs font-semibold text-[#F1F5F9]">Custom Surface Gradient</div>
            <div className="text-[10px] text-[#64748B]">Tint overlay across dark cards</div>
          </div>
          <button
            type="button"
            onClick={() => updateGradient({ enabled: !gradient.enabled })}
            aria-pressed={gradient.enabled}
            aria-expanded={gradient.enabled}
            aria-label="Toggle custom glassmorphic surface gradient"
            className="px-2.5 py-1 rounded-lg border text-[11px] font-bold transition-all duration-200 ease-out active:scale-95 cursor-pointer shrink-0"
            style={
              gradient.enabled
                ? {
                    backgroundColor: "var(--omni-accent-soft)",
                    borderColor: "var(--omni-accent)",
                    color: "var(--omni-accent)",
                    boxShadow: "0 0 10px -3px var(--omni-accent-glow)",
                  }
                : {
                    backgroundColor: "#131927",
                    borderColor: "#243047",
                    color: "#94A3B8",
                  }
            }
          >
            {gradient.enabled ? "ON" : "OFF"}
          </button>
        </div>

        {/* Live Gradient Swatch */}
        <div
          className="glass-swatch-animated h-9 rounded-xl border bg-[#131927] px-3 flex items-center justify-between text-[10px] font-mono"
          style={{
            backgroundImage: gradient.enabled ? previewGradientCss : "none",
            borderColor: gradient.enabled ? "var(--omni-accent-glow)" : "#243047",
            boxShadow: gradient.enabled
              ? `0 0 16px -6px ${hexToRgba(gradient.startColor, 0.4)}`
              : "none",
            opacity: gradient.enabled ? 1 : 0.78,
            transform: gradient.enabled ? "scale(1)" : "scale(0.99)",
          }}
        >
          <span className="text-[#F1F5F9]/90 transition-opacity duration-200">
            {gradient.enabled ? `${gradient.angle}° · ${Math.round(gradient.opacity * 100)}%` : "Gradient disabled"}
          </span>
          <span className="text-[#CBD5E1]/80 uppercase flex items-center gap-1.5">
            <span
              className="inline-block w-2 h-2 rounded-full transition-colors duration-200"
              style={{ backgroundColor: gradient.startColor }}
            />
            {gradient.startColor} → {gradient.endColor}
            <span
              className="inline-block w-2 h-2 rounded-full transition-colors duration-200"
              style={{ backgroundColor: gradient.endColor }}
            />
          </span>
        </div>

        {/* Animated Collapse/Expand Controls Container */}
        <div
          className="glass-gradient-collapse"
          data-open={gradient.enabled ? "true" : "false"}
          aria-hidden={!gradient.enabled}
        >
          <div className="glass-gradient-collapse-inner space-y-2.5 pt-0.5">
            <div className="grid grid-cols-2 gap-2">
              <label className="rounded-xl bg-[#131927] border border-[#243047] hover:border-[#334155] px-2.5 py-1.5 flex items-center justify-between gap-2 cursor-pointer transition-colors duration-200">
                <span className="flex flex-col">
                  <span className="text-[10px] font-semibold text-[#94A3B8]">Start</span>
                  <span className="text-[10px] font-mono uppercase text-[#F1F5F9]">{gradient.startColor}</span>
                </span>
                <input
                  type="color"
                  value={gradient.startColor}
                  tabIndex={gradient.enabled ? 0 : -1}
                  onChange={(e) => updateGradient({ startColor: e.target.value, enabled: true })}
                  aria-label="Gradient start color"
                  className="w-6 h-6 rounded border-0 bg-transparent cursor-pointer transition-transform duration-150 hover:scale-110"
                />
              </label>
              <label className="rounded-xl bg-[#131927] border border-[#243047] hover:border-[#334155] px-2.5 py-1.5 flex items-center justify-between gap-2 cursor-pointer transition-colors duration-200">
                <span className="flex flex-col">
                  <span className="text-[10px] font-semibold text-[#94A3B8]">End</span>
                  <span className="text-[10px] font-mono uppercase text-[#F1F5F9]">{gradient.endColor}</span>
                </span>
                <input
                  type="color"
                  value={gradient.endColor}
                  tabIndex={gradient.enabled ? 0 : -1}
                  onChange={(e) => updateGradient({ endColor: e.target.value, enabled: true })}
                  aria-label="Gradient end color"
                  className="w-6 h-6 rounded border-0 bg-transparent cursor-pointer transition-transform duration-150 hover:scale-110"
                />
              </label>
            </div>

            <div className="space-y-1">
              <div className="flex items-center justify-between text-[10px]">
                <span className="text-[#94A3B8] font-semibold">Angle</span>
                <span className="font-mono text-[#F1F5F9] transition-all duration-150">{gradient.angle}°</span>
              </div>
              <input
                type="range"
                min={0}
                max={360}
                step={5}
                tabIndex={gradient.enabled ? 0 : -1}
                value={gradient.angle}
                onChange={(e) => updateGradient({ angle: Number(e.target.value) })}
                aria-label="Gradient angle in degrees"
                className="w-full accent-[#00F0FF] cursor-pointer transition-opacity duration-200"
              />
            </div>

            <div className="space-y-1">
              <div className="flex items-center justify-between text-[10px]">
                <span className="text-[#94A3B8] font-semibold">Opacity Overlay</span>
                <span className="font-mono text-[#F1F5F9] transition-all duration-150">
                  {Math.round(gradient.opacity * 100)}%
                </span>
              </div>
              <input
                type="range"
                min={0}
                max={45}
                step={1}
                tabIndex={gradient.enabled ? 0 : -1}
                value={Math.round(gradient.opacity * 100)}
                onChange={(e) => updateGradient({ opacity: Number(e.target.value) / 100 })}
                aria-label="Gradient overlay opacity percentage"
                className="w-full accent-[#A855F7] cursor-pointer transition-opacity duration-200"
              />
            </div>

            <div className="flex justify-end">
              <button
                type="button"
                tabIndex={gradient.enabled ? 0 : -1}
                onClick={() => updateGradient({ ...DEFAULT_GLASS_GRADIENT })}
                className="text-[10px] font-semibold text-[#94A3B8] hover:text-[#F1F5F9] underline cursor-pointer transition-colors duration-150"
              >
                Reset Gradient
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
