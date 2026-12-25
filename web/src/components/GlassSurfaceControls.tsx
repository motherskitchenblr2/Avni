import { Sparkles } from "lucide-react";

export type BlurIntensity = "off" | "subtle" | "medium" | "strong";

export interface GlassUiPrefs {
  highContrastBorders: boolean;
  blurIntensity: BlurIntensity;
}

const STORAGE_KEY = "omniroute_glass_ui_prefs";

const DEFAULT_GLASS_PREFS: GlassUiPrefs = {
  highContrastBorders: false,
  blurIntensity: "subtle",
};

const BLUR_OPTIONS: { id: BlurIntensity; label: string; px: string }[] = [
  { id: "off", label: "Off", px: "0px" },
  { id: "subtle", label: "Subtle", px: "6px" },
  { id: "medium", label: "Medium", px: "12px" },
  { id: "strong", label: "Strong", px: "20px" },
];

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
    return {
      highContrastBorders: Boolean(parsed.highContrastBorders),
      blurIntensity,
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
  return (
    <div className="w-72 rounded-2xl bg-[#0E1320]/95 backdrop-blur-md border border-[#243047] shadow-2xl p-4 space-y-3.5">
      <div className="flex items-center gap-2">
        <Sparkles className="w-4 h-4 shrink-0" style={{ color: "var(--omni-accent)" }} />
        <div>
          <div className="text-xs font-bold text-[#F1F5F9]">Glass Surface Controls</div>
          <div className="text-[10px] text-[#64748B]">Saved locally · dark aesthetic preserved</div>
        </div>
      </div>

      <div className="flex items-center justify-between gap-3 pt-2 border-t border-[#243047]/80">
        <div>
          <div className="text-xs font-semibold text-[#F1F5F9]">High-Contrast Borders</div>
          <div className="text-[10px] text-[#64748B]">Crisp glassmorphic card edges</div>
        </div>
        <button
          type="button"
          onClick={() =>
            onChange({ ...prefs, highContrastBorders: !prefs.highContrastBorders })
          }
          aria-pressed={prefs.highContrastBorders}
          className="px-2.5 py-1 rounded-lg border text-[11px] font-bold transition cursor-pointer shrink-0"
          style={
            prefs.highContrastBorders
              ? {
                  backgroundColor: "var(--omni-accent-soft)",
                  borderColor: "var(--omni-accent)",
                  color: "var(--omni-accent)",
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
          <span className="font-mono text-[#94A3B8]">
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
                onClick={() => onChange({ ...prefs, blurIntensity: opt.id })}
                aria-pressed={active}
                className="px-1.5 py-1 rounded-lg text-[10px] font-bold transition cursor-pointer"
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
    </div>
  );
}
