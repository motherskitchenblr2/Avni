export type RotationIntervalDays = 30 | 60 | 90;

export interface KeyRotationSchedule {
  providerId: string;
  enabled: boolean;
  intervalDays: RotationIntervalDays;
  lastRotatedAtMs: number;
  maskedHint: string;
}

export interface KeyRotationStatus {
  daysRemaining: number;
  isDue: boolean;
  isDueSoon: boolean;
  countdownLabel: string;
  badgeLabel: "ROTATION DUE" | "DUE SOON" | null;
}

const STORAGE_KEY = "omniroute_key_rotation_schedules";
const DAY_MS = 86_400_000;
export const ROTATION_INTERVAL_OPTIONS: RotationIntervalDays[] = [30, 60, 90];
export const DUE_SOON_THRESHOLD_DAYS = 7;

export function sanitizeIntervalDays(days: unknown): RotationIntervalDays {
  return days === 30 || days === 60 || days === 90 ? days : 90;
}

/**
 * Ensures only short masked hints are ever stored locally — never raw API keys.
 */
export function sanitizeMaskedHint(raw: unknown): string {
  if (typeof raw !== "string") return "No key mask";
  const trimmed = raw.trim();
  if (!trimmed) return "No key mask";
  if (trimmed.includes("•") || trimmed.includes("*")) {
    return trimmed.slice(0, 24);
  }
  if (
    trimmed === "No key mask" ||
    trimmed === "Configured" ||
    trimmed === "Not configured"
  ) {
    return trimmed;
  }
  return `••••${trimmed.slice(-4)}`;
}

export function readKeyRotationSchedules(): Record<string, KeyRotationSchedule> {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw) as Record<string, Partial<KeyRotationSchedule>>;
    if (!parsed || typeof parsed !== "object") return {};
    const result: Record<string, KeyRotationSchedule> = {};
    for (const [providerId, item] of Object.entries(parsed)) {
      if (!item || typeof item !== "object") continue;
      const lastMs = Number(item.lastRotatedAtMs);
      result[providerId] = {
        providerId,
        enabled: Boolean(item.enabled),
        intervalDays: sanitizeIntervalDays(item.intervalDays),
        lastRotatedAtMs: Number.isFinite(lastMs) && lastMs > 0 ? Math.floor(lastMs) : 0,
        maskedHint: sanitizeMaskedHint(item.maskedHint),
      };
    }
    return result;
  } catch {
    return {};
  }
}

export function saveKeyRotationSchedules(
  schedules: Record<string, KeyRotationSchedule>
): void {
  try {
    const sanitized: Record<string, KeyRotationSchedule> = {};
    for (const [providerId, item] of Object.entries(schedules)) {
      sanitized[providerId] = {
        providerId,
        enabled: Boolean(item.enabled),
        intervalDays: sanitizeIntervalDays(item.intervalDays),
        lastRotatedAtMs: Math.max(0, Math.floor(item.lastRotatedAtMs)),
        maskedHint: sanitizeMaskedHint(item.maskedHint),
      };
    }
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(sanitized));
  } catch {
    // ignore storage errors
  }
}

export function computeKeyRotationStatus(
  schedule: KeyRotationSchedule | undefined,
  nowMs: number = Date.now()
): KeyRotationStatus {
  if (!schedule || !schedule.enabled || schedule.lastRotatedAtMs <= 0) {
    return {
      daysRemaining: schedule?.intervalDays ?? 90,
      isDue: false,
      isDueSoon: false,
      countdownLabel: "Schedule off",
      badgeLabel: null,
    };
  }
  const safeInterval = sanitizeIntervalDays(schedule.intervalDays);
  const nextDueMs = schedule.lastRotatedAtMs + safeInterval * DAY_MS;
  const daysRemaining = Math.ceil((nextDueMs - nowMs) / DAY_MS);

  if (daysRemaining <= 0) {
    return {
      daysRemaining,
      isDue: true,
      isDueSoon: false,
      countdownLabel: daysRemaining === 0 ? "Due today" : `Overdue ${-daysRemaining}d`,
      badgeLabel: "ROTATION DUE",
    };
  }
  if (daysRemaining <= DUE_SOON_THRESHOLD_DAYS) {
    return {
      daysRemaining,
      isDue: false,
      isDueSoon: true,
      countdownLabel: `Due in ${daysRemaining}d`,
      badgeLabel: "DUE SOON",
    };
  }
  return {
    daysRemaining,
    isDue: false,
    isDueSoon: false,
    countdownLabel: `Next in ${daysRemaining}d`,
    badgeLabel: null,
  };
}
