import { Check, Palette } from "lucide-react";

export type AccentThemeId = "neon-cyan" | "electric-purple" | "emerald-green";

export interface AccentThemeOption {
  id: AccentThemeId;
  label: string;
  shortLabel: string;
  hex: string;
}

export const ACCENT_THEME_OPTIONS: AccentThemeOption[] = [
  { id: "neon-cyan", label: "Neon Cyan", shortLabel: "Cyan", hex: "#00F0FF" },
  { id: "electric-purple", label: "Electric Purple", shortLabel: "Purple", hex: "#A855F7" },
  { id: "emerald-green", label: "Emerald Green", shortLabel: "Emerald", hex: "#10B981" },
];

export function AccentThemePicker({
  selected,
  onSelect,
}: {
  selected: AccentThemeId;
  onSelect: (id: AccentThemeId) => void;
}) {
  const activeOption =
    ACCENT_THEME_OPTIONS.find((opt) => opt.id === selected) ?? ACCENT_THEME_OPTIONS[0];

  return (
    <div
      className="rounded-2xl bg-[#0E1320] p-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-3 border"
      style={{ borderColor: `${activeOption.hex}55` }}
    >
      <div className="flex items-center gap-2.5">
        <div
          className="h-8 w-8 rounded-xl flex items-center justify-center shrink-0"
          style={{ backgroundColor: `${activeOption.hex}22` }}
        >
          <Palette className="w-4 h-4" style={{ color: activeOption.hex }} />
        </div>
        <div>
          <div className="text-xs font-bold text-[#F1F5F9]">Accent Theme</div>
          <div className="text-[11px] font-mono" style={{ color: activeOption.hex }}>
            {activeOption.label}
          </div>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        {ACCENT_THEME_OPTIONS.map((option) => {
          const isSelected = option.id === selected;
          return (
            <button
              key={option.id}
              type="button"
              onClick={() => onSelect(option.id)}
              aria-pressed={isSelected}
              className="inline-flex items-center gap-2 px-3 py-2 rounded-xl text-xs font-semibold transition cursor-pointer border"
              style={{
                backgroundColor: isSelected ? `${option.hex}26` : "#131927",
                borderColor: isSelected ? option.hex : "#243047",
                color: isSelected ? option.hex : "#94A3B8",
              }}
            >
              <span
                className="h-3.5 w-3.5 rounded-full flex items-center justify-center"
                style={{
                  backgroundColor: option.hex,
                  boxShadow: isSelected ? `0 0 0 2px #0B0F19, 0 0 0 3px ${option.hex}` : undefined,
                }}
              >
                {isSelected && <Check className="w-2.5 h-2.5 text-[#0B0F19] stroke-[3]" />}
              </span>
              {option.label}
            </button>
          );
        })}
      </div>
    </div>
  );
}
