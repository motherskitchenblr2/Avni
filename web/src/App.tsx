import { useEffect, useRef, useState } from "react";
import { onAuthStateChanged, signOut, type User } from "firebase/auth";
import {
  Activity,
  BarChart3,
  Cloud,
  GitBranch,
  LayoutDashboard,
  LogOut,
  Menu,
  MessageSquareCode,
  Network,
  Router,
  Sparkles,
  X,
} from "lucide-react";
import { auth, isFirebaseConfigured } from "./lib/firebase";
import {
  appendTelemetryLogInCloud,
  countTelemetryLogsOlderThanDaysInCloud,
  createCustomComboInCloud,
  DEFAULT_COMBOS_SEED,
  DEFAULT_PROVIDERS_SEED,
  deleteTelemetryLogInCloud,
  ensureUserWorkspaceSeeded,
  pingProviderInCloud,
  pruneTelemetryLogsOlderThanDaysInCloud,
  resetAllCircuitsInCloud,
  saveProviderKeyMaskInCloud,
  saveProviderRateLimitsInCloud,
  setProviderCircuitStateInCloud,
  subscribeWorkspace,
  updateWorkspaceFields,
} from "./lib/firestoreSync";
import { AuthGate } from "./components/AuthGate";
import type { AccentThemeId } from "./components/AccentThemePicker";
import {
  playCircuitTripAlertSound,
  readCircuitAlertSoundPref,
  saveCircuitAlertSoundPref,
  unlockCircuitAlertAudio,
} from "./lib/audioAlert";
import {
  buildGlassGradientCss,
  GlassSurfaceControls,
  readGlassPrefs,
  saveGlassPrefs,
  type GlassUiPrefs,
} from "./components/GlassSurfaceControls";
import { dispatchCircuitOpenWebhook } from "./lib/webhookAlerts";
import { UsageDashboardView } from "./components/UsageDashboardView";
import {
  CombosView,
  DashboardView,
  InspectorView,
  PlaygroundView,
  ProvidersView,
} from "./components/GatewayViews";
import {
  STRATEGY_LABEL_MAP,
  type ChatMessage,
  type ComboConfig,
  type ComboTarget,
  type NavTab,
  type ProviderConfig,
  type TelemetryEntry,
  type UserWorkspace,
} from "./types/omniroute";

const NAV_ITEMS: { id: NavTab; label: string; icon: React.ComponentType<{ className?: string }> }[] = [
  { id: "dashboard", label: "Dashboard", icon: LayoutDashboard },
  { id: "usage", label: "Usage", icon: BarChart3 },
  { id: "providers", label: "Providers", icon: Network },
  { id: "combos", label: "Combos", icon: GitBranch },
  { id: "playground", label: "Playground", icon: MessageSquareCode },
  { id: "inspector", label: "Inspector", icon: Activity },
];

export default function App() {
  const [user, setUser] = useState<User | null>(null);
  const [authReady, setAuthReady] = useState(!isFirebaseConfigured);

  useEffect(() => {
    if (!auth) return;
    return onAuthStateChanged(auth, (u) => {
      setUser(u);
      setAuthReady(true);
    });
  }, []);

  if (!authReady) {
    return (
      <div className="min-h-screen bg-[#0B0F19] flex items-center justify-center text-sm font-mono text-[#00F0FF]">
        Initializing OmniRoute Gateway...
      </div>
    );
  }

  if (!user) {
    return <AuthGate />;
  }

  return <AuthenticatedConsole key={user.uid} user={user} />;
}

function AuthenticatedConsole({ user }: { user: User }) {
  const [tab, setTab] = useState<NavTab>("dashboard");
  const [accentTheme, setAccentTheme] = useState<AccentThemeId>(() => {
    try {
      const saved = window.localStorage.getItem("omniroute_accent_theme");
      if (saved === "neon-cyan" || saved === "electric-purple" || saved === "emerald-green") {
        return saved;
      }
    } catch {
      // ignore storage errors
    }
    return "neon-cyan";
  });
  const [circuitAlertSound, setCircuitAlertSound] = useState<boolean>(() =>
    readCircuitAlertSoundPref()
  );
  const circuitAlertSoundRef = useRef(circuitAlertSound);
  circuitAlertSoundRef.current = circuitAlertSound;
  const prevCircuitStatesRef = useRef<Record<string, string> | null>(null);
  const lastSeenLogIdRef = useRef<string | null>(null);
  const logsInitializedRef = useRef(false);

  const [glassPrefs, setGlassPrefs] = useState<GlassUiPrefs>(() => readGlassPrefs());
  const [glassMenuOpen, setGlassMenuOpen] = useState(false);
  const glassMenuRef = useRef<HTMLDivElement | null>(null);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [syncError, setSyncError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);

  useEffect(() => {
    if (!glassMenuOpen) return;
    function onDocClick(e: MouseEvent) {
      if (glassMenuRef.current && !glassMenuRef.current.contains(e.target as Node)) {
        setGlassMenuOpen(false);
      }
    }
    document.addEventListener("mousedown", onDocClick);
    return () => document.removeEventListener("mousedown", onDocClick);
  }, [glassMenuOpen]);

  function handleGlassPrefsChange(next: GlassUiPrefs) {
    setGlassPrefs(next);
    saveGlassPrefs(next);
  }

  function handleSelectAccent(next: AccentThemeId) {
    setAccentTheme(next);
    try {
      window.localStorage.setItem("omniroute_accent_theme", next);
    } catch {
      // ignore storage errors
    }
  }

  function handleToggleCircuitAlertSound() {
    setCircuitAlertSound((prev) => {
      const next = !prev;
      saveCircuitAlertSoundPref(next);
      if (next) unlockCircuitAlertAudio();
      return next;
    });
  }

  function handleTestCircuitAlertSound() {
    unlockCircuitAlertAudio();
    playCircuitTripAlertSound(true);
  }

  const [workspace, setWorkspace] = useState<UserWorkspace>({
    userId: user.uid,
    displayName: user.displayName || user.email?.split("@")[0] || "Operator",
    email: user.email ?? undefined,
    activeComboId: "combo-free-waterfall",
    compressionEnabled: true,
    simulate429: false,
  });

  const [providers, setProviders] = useState<ProviderConfig[]>(() =>
    DEFAULT_PROVIDERS_SEED.map((p) => ({ ...p, id: p.providerId, userId: user.uid }))
  );

  const [combos, setCombos] = useState<ComboConfig[]>(() =>
    DEFAULT_COMBOS_SEED.map((c) => ({ ...c, userId: user.uid }))
  );

  const [logs, setLogs] = useState<TelemetryEntry[]>([]);

  const [messages, setMessages] = useState<ChatMessage[]>([
    {
      id: "welcome-web",
      role: "assistant",
      content:
        "OmniRoute Web OS is connected to Firebase Firestore. Prompts, combo switches, and 429 failover toggles sync in real time with your Android app.",
      providerUsed: "OmniRoute Router",
      modelUsed: "auto-combo-v3",
      latencyMs: 11,
      tokensPerSec: 440,
    },
  ]);

  useEffect(() => {
    let active = true;
    ensureUserWorkspaceSeeded(user).catch((err: unknown) => {
      if (active) setSyncError(err instanceof Error ? err.message : "Sync warning");
    });

    const unsub = subscribeWorkspace(user.uid, {
      onProfile: (p) => {
        setWorkspace(p);
        setSyncError(null);
      },
      onProviders: (list) => {
        if (list.length > 0) {
          const prior = prevCircuitStatesRef.current;
          if (prior) {
            const trippedProviders = list.filter((p) => {
              const prevState = prior[p.providerId];
              return prevState !== undefined && prevState !== "OPEN" && p.circuitState === "OPEN";
            });
            if (trippedProviders.length > 0) {
              if (circuitAlertSoundRef.current) {
                playCircuitTripAlertSound();
              }
              for (const tripped of trippedProviders) {
                void dispatchCircuitOpenWebhook(
                  tripped.providerId,
                  tripped.name,
                  tripped.latencyMs
                );
              }
            }
          }
          prevCircuitStatesRef.current = Object.fromEntries(
            list.map((p) => [p.providerId, p.circuitState])
          );
          setProviders(list);
        }
      },
      onCombos: (list) => {
        if (list.length > 0) setCombos(list);
      },
      onTelemetry: (entries) => {
        const newest = entries[0];
        if (!newest) {
          logsInitializedRef.current = true;
        } else if (newest.id !== lastSeenLogIdRef.current) {
          const isSubsequent = logsInitializedRef.current;
          logsInitializedRef.current = true;
          lastSeenLogIdRef.current = newest.id;
          if (
            isSubsequent &&
            circuitAlertSoundRef.current &&
            newest.circuitBreaker === "OPEN" &&
            (newest.statusCode === 429 || newest.fallbackTriggered)
          ) {
            playCircuitTripAlertSound();
          }
        }
        setLogs(entries);
      },
      onError: (msg) => setSyncError(msg),
    });

    return () => {
      active = false;
      unsub();
    };
  }, [user]);

  const activeCombo = combos.find((c) => c.id === workspace.activeComboId) ?? combos[0];

  async function handleSendPrompt(promptText: string) {
    setSending(true);
    try {
      const combo = activeCombo ?? combos[0];
      const primary = combo.targets[0];
      const fallback = combo.targets[1] ?? primary;

      const rawTokens = Math.max(18, Math.floor(promptText.length / 3)) + Math.floor(25 + Math.random() * 85);
      const compressedTokens = workspace.compressionEnabled
        ? Math.max(6, Math.floor(rawTokens * 0.14))
        : rawTokens;
      const savedTokens = Math.max(0, rawTokens - compressedTokens);
      const ratio = rawTokens > 0 ? (savedTokens * 100) / rawTokens : 0;

      setMessages((prev) => [
        ...prev,
        {
          id: `u-${crypto.randomUUID().slice(0, 8)}`,
          role: "user",
          content: promptText,
          originalTokens: workspace.compressionEnabled ? rawTokens : undefined,
          compressedTokens: workspace.compressionEnabled ? compressedTokens : undefined,
          compressionRatio: workspace.compressionEnabled ? ratio : undefined,
        },
      ]);

      await new Promise((r) => setTimeout(r, 340));

      const shouldFailover = workspace.simulate429;
      const dispatched = shouldFailover ? fallback : primary;
      const latencyMs = Math.floor(shouldFailover ? 110 + Math.random() * 85 : 92 + Math.random() * 90);
      const completionTokens = Math.floor(96 + Math.random() * 164);

      if (shouldFailover) {
        await setProviderCircuitStateInCloud(user.uid, primary.providerId, "OPEN");
      }

      const reply = shouldFailover
        ? `Primary target ${primary.providerName} (${primary.modelId}) returned HTTP 429. Circuit breaker tripped to OPEN and OmniRoute transparently failed over to ${dispatched.providerName} (${dispatched.modelId}).\n\nTelemetry event saved to Firebase Firestore and synced live to your Android device.`
        : `Dispatched via ${combo.name} (${STRATEGY_LABEL_MAP[combo.strategy] ?? combo.strategy}) → ${dispatched.providerName} / ${dispatched.modelId}.\n\n${
            workspace.compressionEnabled
              ? `RTK compression trimmed ${rawTokens} → ${compressedTokens} tokens (-${Math.round(ratio)}%, saved ${savedTokens} tok). `
              : ""
          }Telemetry synced live to Firebase Firestore.`;

      setMessages((prev) => [
        ...prev,
        {
          id: `a-${crypto.randomUUID().slice(0, 8)}`,
          role: "assistant",
          content: reply,
          providerUsed: dispatched.providerName,
          modelUsed: dispatched.modelId,
          latencyMs,
          tokensPerSec: Math.min(480, Math.max(80, completionTokens / (latencyMs / 1000))),
          fallbackOccurred: shouldFailover,
          fallbackReason: shouldFailover
            ? `HTTP 429 on ${primary.providerName} → Auto-Failover to ${dispatched.providerName}`
            : undefined,
        },
      ]);

      await appendTelemetryLogInCloud(user.uid, {
        endpoint: "/v1/chat/completions",
        model: dispatched.modelId,
        provider: dispatched.providerName,
        strategy: STRATEGY_LABEL_MAP[combo.strategy] ?? combo.strategy,
        statusCode: 200,
        latencyMs,
        promptTokens: compressedTokens,
        completionTokens,
        savedTokens,
        circuitBreaker: shouldFailover ? "OPEN" : "CLOSED",
        fallbackTriggered: shouldFailover,
        clientAgent: "OmniRoute-Web/1.0",
      });
    } finally {
      setSending(false);
    }
  }

  return (
    <div
      data-accent={accentTheme}
      data-glass-contrast={glassPrefs.highContrastBorders ? "high" : "standard"}
      data-glass-blur={glassPrefs.blurIntensity}
      data-glass-preset={glassPrefs.preset ?? "custom"}
      data-glass-gradient={glassPrefs.gradient?.enabled ? "on" : "off"}
      style={
        {
          "--omni-glass-gradient": buildGlassGradientCss(glassPrefs.gradient),
        } as React.CSSProperties
      }
      className="min-h-screen bg-[#0B0F19] text-[#F1F5F9] flex"
    >
      {/* Desktop Sidebar */}
      <aside className="hidden lg:flex lg:flex-col w-64 shrink-0 bg-[#131927] border-r border-[#243047] p-4 justify-between">
        <div className="space-y-6">
          <div className="flex items-center gap-2.5 px-2 pt-1">
            <div
              className="h-9 w-9 rounded-xl border flex items-center justify-center"
              style={{
                backgroundColor: "var(--omni-accent-soft)",
                borderColor: "var(--omni-accent)",
              }}
            >
              <Router className="w-5 h-5" style={{ color: "var(--omni-accent)" }} />
            </div>
            <div>
              <div className="text-sm font-extrabold tracking-tight">
                OmniRoute <span style={{ color: "var(--omni-accent)" }}>OS</span>
              </div>
              <div className="text-[10px] font-mono text-[#10B981]">FIREBASE SYNC LIVE</div>
            </div>
          </div>

          <nav className="space-y-1">
            {NAV_ITEMS.map(({ id, label, icon: Icon }) => {
              const active = tab === id;
              return (
                <button
                  key={id}
                  type="button"
                  onClick={() => setTab(id)}
                  className={`w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-semibold transition cursor-pointer border ${
                    active
                      ? ""
                      : "border-transparent text-[#94A3B8] hover:bg-[#1B2335] hover:text-[#F1F5F9]"
                  }`}
                  style={
                    active
                      ? {
                          backgroundColor: "var(--omni-accent-soft)",
                          color: "var(--omni-accent)",
                          borderColor: "var(--omni-accent-glow)",
                        }
                      : undefined
                  }
                >
                  <Icon className="w-4 h-4" />
                  {label}
                </button>
              );
            })}
          </nav>
        </div>

        <div className="pt-4 border-t border-[#243047] space-y-3">
          <div className="rounded-xl bg-[#0E1320] border border-[#243047] p-3">
            <div className="text-xs font-bold text-[#F1F5F9] truncate">{workspace.displayName}</div>
            <div className="text-[11px] text-[#64748B] truncate">{user.email}</div>
          </div>
          <button
            type="button"
            onClick={() => auth && signOut(auth)}
            className="w-full flex items-center justify-center gap-2 px-3 py-2 rounded-xl bg-[#1B2335] hover:bg-[#243047] text-xs font-semibold text-[#CBD5E1] cursor-pointer"
          >
            <LogOut className="w-4 h-4" />
            Log Out
          </button>
        </div>
      </aside>

      {/* Mobile Drawer */}
      {mobileMenuOpen && (
        <div className="fixed inset-0 z-50 lg:hidden flex">
          <div className="w-64 bg-[#131927] border-r border-[#243047] p-4 flex flex-col justify-between">
            <div className="space-y-4">
              <div className="flex items-center justify-between">
                <span className="text-sm font-extrabold text-[#00F0FF]">OmniRoute OS</span>
                <button
                  type="button"
                  onClick={() => setMobileMenuOpen(false)}
                  aria-label="Close navigation menu"
                  className="p-1.5 rounded-lg text-[#94A3B8]"
                >
                  <X className="w-5 h-5" />
                </button>
              </div>
              <nav className="space-y-1">
                {NAV_ITEMS.map(({ id, label, icon: Icon }) => (
                  <button
                    key={id}
                    type="button"
                    onClick={() => {
                      setTab(id);
                      setMobileMenuOpen(false);
                    }}
                    className={`w-full flex items-center gap-3 px-3 py-2.5 rounded-xl text-sm font-semibold ${
                      tab === id ? "bg-[#00F0FF]/15 text-[#00F0FF]" : "text-[#94A3B8]"
                    }`}
                  >
                    <Icon className="w-4 h-4" />
                    {label}
                  </button>
                ))}
              </nav>
            </div>
            <button
              type="button"
              onClick={() => auth && signOut(auth)}
              className="flex items-center justify-center gap-2 px-3 py-2 rounded-xl bg-[#1B2335] text-xs font-semibold text-[#CBD5E1]"
            >
              <LogOut className="w-4 h-4" />
              Log Out
            </button>
          </div>
          <div className="flex-1 bg-black/60" onClick={() => setMobileMenuOpen(false)} />
        </div>
      )}

      {/* Main Content Shell */}
      <div className="flex-1 flex flex-col min-w-0">
        <header className="h-14 border-b border-[#243047] bg-[#131927]/80 backdrop-blur px-4 sm:px-6 flex items-center justify-between sticky top-0 z-30">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              aria-label="Open navigation menu"
              className="lg:hidden p-2 rounded-lg text-[#94A3B8] hover:text-[#F1F5F9]"
            >
              <Menu className="w-5 h-5" />
            </button>
            <span className="text-xs font-mono text-[#94A3B8] hidden sm:inline">
              {new Date().toLocaleDateString(undefined, {
                weekday: "short",
                day: "numeric",
                month: "long",
                year: "numeric",
              })}
            </span>
          </div>

          <div className="flex items-center gap-3">
            <div ref={glassMenuRef} className="relative">
              <button
                type="button"
                onClick={() => setGlassMenuOpen((v) => !v)}
                aria-expanded={glassMenuOpen}
                aria-label="Toggle Glass UI controls"
                className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-[11px] font-semibold border border-[#243047] bg-[#0E1320] hover:bg-[#1B2335] text-[#CBD5E1] cursor-pointer transition"
              >
                <Sparkles className="w-3.5 h-3.5" style={{ color: "var(--omni-accent)" }} />
                <span className="hidden sm:inline">Glass UI</span>
              </button>
              {glassMenuOpen && (
                <div className="absolute right-0 mt-2 z-50">
                  <GlassSurfaceControls
                    prefs={glassPrefs}
                    onChange={handleGlassPrefsChange}
                  />
                </div>
              )}
            </div>

            <span
              className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-[11px] font-semibold border ${
                syncError
                  ? "bg-[#F59E0B]/10 border-[#F59E0B]/40 text-[#F59E0B]"
                  : "bg-[#10B981]/10 border-[#10B981]/40 text-[#10B981]"
              }`}
            >
              <Cloud className="w-3.5 h-3.5" />
              {syncError ? "Sync Retry" : "Firestore Synced"}
            </span>
            <span className="text-xs font-semibold text-[#CBD5E1] hidden sm:inline">
              {workspace.displayName}
            </span>
          </div>
        </header>

        <main className="flex-1 p-4 sm:p-6 lg:p-8 max-w-7xl w-full mx-auto">
          {tab === "dashboard" && (
            <UsageDashboardView
              logs={logs}
              providers={providers}
              accentTheme={accentTheme}
              onSelectAccentTheme={handleSelectAccent}
              onOpenInspector={() => setTab("inspector")}
            />
          )}

          {tab === "usage" && (
            <DashboardView
              workspace={workspace}
              providers={providers}
              activeCombo={activeCombo}
              logs={logs}
              accentTheme={accentTheme}
              onSelectAccentTheme={handleSelectAccent}
              circuitAlertSound={circuitAlertSound}
              onToggleCircuitAlertSound={handleToggleCircuitAlertSound}
              onTestCircuitAlertSound={handleTestCircuitAlertSound}
              operatorEmail={user.email ?? undefined}
              onToggle429={() =>
                updateWorkspaceFields(user.uid, { simulate429: !workspace.simulate429 })
              }
              onResetCircuits={() =>
                resetAllCircuitsInCloud(
                  user.uid,
                  providers.map((p) => p.providerId)
                )
              }
              onNavigateUsage={() => setTab("dashboard")}
              onNavigatePlayground={() => setTab("playground")}
            />
          )}

          {tab === "providers" && (
            <ProvidersView
              providers={providers}
              onPing={(pid) => pingProviderInCloud(user.uid, pid)}
              onSaveKeyMask={(pid, rawKey) => saveProviderKeyMaskInCloud(user.uid, pid, rawKey)}
              onSaveRateLimits={(pid, limits) =>
                saveProviderRateLimitsInCloud(user.uid, pid, limits)
              }
            />
          )}

          {tab === "combos" && (
            <CombosView
              combos={combos}
              activeComboId={workspace.activeComboId}
              onActivate={(cid) => updateWorkspaceFields(user.uid, { activeComboId: cid })}
              onCreateCombo={(n: string, d: string, s: string, t: ComboTarget[]) =>
                createCustomComboInCloud(user.uid, n, d, s, t)
              }
            />
          )}

          {tab === "playground" && (
            <PlaygroundView
              workspace={workspace}
              activeCombo={activeCombo}
              messages={messages}
              sending={sending}
              onToggleCompression={() =>
                updateWorkspaceFields(user.uid, {
                  compressionEnabled: !workspace.compressionEnabled,
                })
              }
              onToggle429={() =>
                updateWorkspaceFields(user.uid, { simulate429: !workspace.simulate429 })
              }
              onSendPrompt={handleSendPrompt}
              onClearChat={() =>
                setMessages([
                  {
                    id: `cleared-${crypto.randomUUID().slice(0, 6)}`,
                    role: "assistant",
                    content: "Playground session cleared. Ready for next routing test.",
                    providerUsed: "OmniRoute Router",
                    modelUsed: activeCombo?.name ?? "auto-combo-v3",
                  },
                ])
              }
            />
          )}

          {tab === "inspector" && (
            <InspectorView
              logs={logs}
              onDeleteLog={(logId) => deleteTelemetryLogInCloud(user.uid, logId)}
              onCountLogsOlderThan={(days) =>
                countTelemetryLogsOlderThanDaysInCloud(user.uid, days)
              }
              onPruneLogsOlderThan={async (days) => {
                const deleted = await pruneTelemetryLogsOlderThanDaysInCloud(user.uid, days);
                const cutoffMs = Date.now() - days * 86_400_000;
                setLogs((prev) => prev.filter((l) => l.createdAtMs >= cutoffMs));
                return deleted;
              }}
            />
          )}
        </main>
      </div>
    </div>
  );
}
