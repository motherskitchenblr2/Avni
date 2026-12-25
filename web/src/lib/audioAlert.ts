const STORAGE_KEY = "omniroute_circuit_alert_sound";
const DEDUP_COOLDOWN_MS = 1200;

let sharedCtx: AudioContext | null = null;
let lastPlayedAtMs = 0;

function getAudioContext(): AudioContext | null {
  if (typeof window === "undefined") return null;
  const AudioCtx =
    window.AudioContext ||
    (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (!AudioCtx) return null;
  if (!sharedCtx) {
    try {
      sharedCtx = new AudioCtx();
    } catch {
      return null;
    }
  }
  return sharedCtx;
}

export function readCircuitAlertSoundPref(): boolean {
  try {
    return window.localStorage.getItem(STORAGE_KEY) === "true";
  } catch {
    return false;
  }
}

export function saveCircuitAlertSoundPref(enabled: boolean): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, enabled ? "true" : "false");
  } catch {
    // ignore storage errors
  }
}

export function unlockCircuitAlertAudio(): void {
  const ctx = getAudioContext();
  if (ctx && ctx.state === "suspended") {
    ctx.resume().catch(() => {
      // ignore autoplay restriction errors
    });
  }
}

/**
 * Plays a short descending dual-pulse warning chime when a circuit breaker trips to OPEN.
 */
export function playCircuitTripAlertSound(force = false): void {
  const nowMs = Date.now();
  if (!force && nowMs - lastPlayedAtMs < DEDUP_COOLDOWN_MS) return;
  lastPlayedAtMs = nowMs;

  const ctx = getAudioContext();
  if (!ctx) return;

  try {
    if (ctx.state === "suspended") {
      ctx.resume().catch(() => {
        // ignore if browser blocks autoplay before user gesture
      });
    }

    const start = ctx.currentTime;
    const pulses: { freq: number; offset: number; duration: number }[] = [
      { freq: 880, offset: 0, duration: 0.13 },
      { freq: 587.33, offset: 0.17, duration: 0.18 },
    ];

    for (const pulse of pulses) {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = "triangle";
      osc.frequency.setValueAtTime(pulse.freq, start + pulse.offset);

      gain.gain.setValueAtTime(0.0001, start + pulse.offset);
      gain.gain.exponentialRampToValueAtTime(0.18, start + pulse.offset + 0.015);
      gain.gain.exponentialRampToValueAtTime(0.0001, start + pulse.offset + pulse.duration);

      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(start + pulse.offset);
      osc.stop(start + pulse.offset + pulse.duration + 0.02);
    }
  } catch {
    // ignore audio playback errors
  }
}
