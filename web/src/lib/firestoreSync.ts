import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  limit,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  where,
  writeBatch,
  type Unsubscribe,
} from "firebase/firestore";
import type { User } from "firebase/auth";
import { db } from "./firebase";
import type {
  CircuitState,
  ComboConfig,
  ComboTarget,
  ProviderCategory,
  ProviderConfig,
  ProviderRateLimits,
  TelemetryEntry,
  UserWorkspace,
} from "../types/omniroute";

const DEFAULT_MODELS: Record<string, { id: string; name: string; contextWindow: string }[]> = {
  gemini: [
    { id: "gemini-2.5-flash", name: "Gemini 2.5 Flash", contextWindow: "1M" },
    { id: "gemini-2.5-pro", name: "Gemini 2.5 Pro", contextWindow: "1M" },
  ],
  mistral: [
    { id: "mistral-large-latest", name: "Mistral Large 3", contextWindow: "128K" },
    { id: "codestral-latest", name: "Codestral", contextWindow: "256K" },
  ],
  groq: [
    { id: "llama-3.3-70b-versatile", name: "Llama 3.3 70B", contextWindow: "128K" },
    { id: "mixtral-8x7b-32768", name: "Mixtral 8x7B", contextWindow: "32K" },
  ],
  deepseek: [
    { id: "deepseek-reasoner", name: "DeepSeek R1", contextWindow: "128K" },
    { id: "deepseek-chat", name: "DeepSeek V3", contextWindow: "128K" },
  ],
  openrouter: [
    { id: "qwen/qwen-2.5-72b:free", name: "Qwen 2.5 72B", contextWindow: "128K" },
    { id: "meta-llama/llama-3.3-70b:free", name: "Llama 3.3 Free", contextWindow: "128K" },
  ],
  ollama: [
    { id: "qwen2.5-coder:14b", name: "Qwen 2.5 Coder 14B", contextWindow: "32K" },
    { id: "llama3.2:latest", name: "Llama 3.2 8B", contextWindow: "128K" },
  ],
};

export const DEFAULT_PROVIDERS_SEED: Omit<ProviderConfig, "id" | "userId">[] = [
  {
    providerId: "gemini",
    name: "Google Gemini",
    category: "FREE_TIER",
    description: "High-throughput 1M context free pool with multimodal reasoning",
    configured: true,
    keyMask: "Free Pool Active",
    circuitState: "CLOSED",
    latencyMs: 178,
    freeTokensQuota: "60M tok/mo",
    rpmLimit: 60,
    tpmLimit: 1_000_000,
    dailyTokenCap: 20_000_000,
    burstThresholdPercent: 85,
    models: DEFAULT_MODELS.gemini,
  },
  {
    providerId: "mistral",
    name: "Mistral AI",
    category: "FREE_TIER",
    description: "1B free monthly token pool for European & open-weights inference",
    configured: true,
    keyMask: "Free Pool Active",
    circuitState: "CLOSED",
    latencyMs: 208,
    freeTokensQuota: "1B tok/mo",
    rpmLimit: 30,
    tpmLimit: 500_000,
    dailyTokenCap: 35_000_000,
    burstThresholdPercent: 85,
    models: DEFAULT_MODELS.mistral,
  },
  {
    providerId: "groq",
    name: "Groq LPU",
    category: "FREE_TIER",
    description: "Sub-100ms LPU inference ideal for instant 429 burst failovers",
    configured: true,
    keyMask: "Free Pool Active",
    circuitState: "CLOSED",
    latencyMs: 94,
    freeTokensQuota: "14.4K req/day",
    rpmLimit: 30,
    tpmLimit: 131_072,
    dailyTokenCap: 5_000_000,
    burstThresholdPercent: 85,
    models: DEFAULT_MODELS.groq,
  },
  {
    providerId: "deepseek",
    name: "DeepSeek AI",
    category: "OPEN_SOURCE",
    description: "Deep reasoning R1 & V3 endpoints with aggressive prompt cache savings",
    configured: true,
    keyMask: "Free Pool Active",
    circuitState: "CLOSED",
    latencyMs: 312,
    freeTokensQuota: "5M tok/mo",
    rpmLimit: 60,
    tpmLimit: 400_000,
    dailyTokenCap: 5_000_000,
    burstThresholdPercent: 85,
    models: DEFAULT_MODELS.deepseek,
  },
  {
    providerId: "openrouter",
    name: "OpenRouter Free",
    category: "FREE_TIER",
    description: "Aggregated zero-cost community endpoints across 40+ open models",
    configured: false,
    keyMask: "",
    circuitState: "CLOSED",
    latencyMs: 226,
    freeTokensQuota: "200 req/day",
    rpmLimit: 20,
    tpmLimit: 200_000,
    dailyTokenCap: 2_000_000,
    burstThresholdPercent: 85,
    models: DEFAULT_MODELS.openrouter,
  },
  {
    providerId: "ollama",
    name: "Ollama Local",
    category: "LOCAL",
    description: "Zero-latency offline inference running on workstation GPU/NPU",
    configured: false,
    keyMask: "",
    circuitState: "CLOSED",
    latencyMs: 45,
    freeTokensQuota: "Unlimited Local",
    rpmLimit: 1_000,
    tpmLimit: 5_000_000,
    dailyTokenCap: 100_000_000,
    burstThresholdPercent: 90,
    models: DEFAULT_MODELS.ollama,
  },
];

const DEFAULT_PROVIDER_BY_ID = Object.fromEntries(
  DEFAULT_PROVIDERS_SEED.map((p) => [p.providerId, p])
);

export const DEFAULT_COMBOS_SEED: Omit<ComboConfig, "userId">[] = [
  {
    id: "combo-free-waterfall",
    name: "Free Tier Waterfall",
    description: "Zero-cost priority chain with instant sub-100ms Groq failover on HTTP 429",
    strategy: "PRIORITY",
    targets: [
      { providerId: "gemini", providerName: "Google Gemini", modelId: "gemini-2.5-flash", priority: 1 },
      { providerId: "groq", providerName: "Groq LPU", modelId: "llama-3.3-70b-versatile", priority: 2 },
      { providerId: "mistral", providerName: "Mistral AI", modelId: "mistral-large-latest", priority: 3 },
    ],
    retryCount: 3,
    timeoutMs: 15000,
    defaultCombo: true,
  },
  {
    id: "combo-auto-smart",
    name: "Auto-Combo 13-Factor",
    description: "Dynamically scores latency, free quota headroom, cache hits, and circuit health",
    strategy: "AUTO",
    targets: [
      { providerId: "mistral", providerName: "Mistral AI", modelId: "mistral-large-latest", priority: 1 },
      { providerId: "gemini", providerName: "Google Gemini", modelId: "gemini-2.5-flash", priority: 2 },
      { providerId: "deepseek", providerName: "DeepSeek AI", modelId: "deepseek-reasoner", priority: 3 },
    ],
    retryCount: 4,
    timeoutMs: 20000,
    defaultCombo: false,
  },
  {
    id: "combo-speed-burst",
    name: "Ultra-Low Latency P2C",
    description: "Power-of-Two-Choices routing optimized for real-time coding autocomplete",
    strategy: "P2C",
    targets: [
      { providerId: "groq", providerName: "Groq LPU", modelId: "llama-3.3-70b-versatile", priority: 1 },
      { providerId: "gemini", providerName: "Google Gemini", modelId: "gemini-2.5-flash", priority: 2 },
    ],
    retryCount: 2,
    timeoutMs: 10000,
    defaultCombo: false,
  },
];

function maskKey(key: string): string {
  const trimmed = key.trim();
  if (!trimmed) return "";
  if (trimmed.length <= 8) return `••••${trimmed.slice(-2)}`;
  return `${trimmed.slice(0, 4)}••••${trimmed.slice(-4)}`;
}

function asCircuitState(raw: unknown): CircuitState {
  if (raw === "OPEN" || raw === "HALF_OPEN" || raw === "CLOSED") return raw;
  return "CLOSED";
}

function asCategory(raw: unknown): ProviderCategory {
  if (raw === "FREE_TIER" || raw === "COMMERCIAL" || raw === "OPEN_SOURCE" || raw === "LOCAL") {
    return raw;
  }
  return "FREE_TIER";
}

export async function ensureUserWorkspaceSeeded(user: User): Promise<void> {
  if (!db) return;
  const uid = user.uid;
  const userRef = doc(db, "users", uid);
  const snap = await getDoc(userRef);
  if (snap.exists()) return;

  const profilePayload: Record<string, unknown> = {
    userId: uid,
    displayName: (user.displayName || user.email?.split("@")[0] || "OmniRoute Operator").slice(0, 100),
    activeComboId: "combo-free-waterfall",
    compressionEnabled: true,
    simulate429: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (user.email) {
    profilePayload.email = user.email.slice(0, 200);
  }
  await setDoc(userRef, profilePayload);

  for (const prov of DEFAULT_PROVIDERS_SEED) {
    const provPayload: Record<string, unknown> = {
      userId: uid,
      providerId: prov.providerId,
      name: prov.name,
      category: prov.category,
      description: prov.description,
      configured: prov.configured,
      circuitState: prov.circuitState,
      latencyMs: prov.latencyMs,
      freeTokensQuota: prov.freeTokensQuota,
      rpmLimit: prov.rpmLimit,
      tpmLimit: prov.tpmLimit,
      dailyTokenCap: prov.dailyTokenCap,
      burstThresholdPercent: prov.burstThresholdPercent,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (prov.keyMask) {
      provPayload.keyMask = prov.keyMask;
    }
    await setDoc(doc(db, "users", uid, "providers", prov.providerId), provPayload);
  }

  for (const combo of DEFAULT_COMBOS_SEED) {
    await setDoc(doc(db, "users", uid, "combos", combo.id), {
      userId: uid,
      name: combo.name,
      description: combo.description,
      strategy: combo.strategy,
      targets: combo.targets,
      retryCount: combo.retryCount,
      timeoutMs: combo.timeoutMs,
      defaultCombo: combo.defaultCombo,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
}

export function subscribeWorkspace(
  uid: string,
  callbacks: {
    onProfile: (workspace: UserWorkspace) => void;
    onProviders: (providers: ProviderConfig[]) => void;
    onCombos: (combos: ComboConfig[]) => void;
    onTelemetry: (logs: TelemetryEntry[]) => void;
    onError: (err: string) => void;
  }
): Unsubscribe {
  if (!db) return () => {};

  const unsubs: Unsubscribe[] = [];

  unsubs.push(
    onSnapshot(
      doc(db, "users", uid),
      (snap) => {
        if (!snap.exists()) return;
        const d = snap.data();
        callbacks.onProfile({
          userId: uid,
          displayName: String(d.displayName ?? "OmniRoute Operator"),
          email: typeof d.email === "string" ? d.email : undefined,
          activeComboId: String(d.activeComboId ?? "combo-free-waterfall"),
          compressionEnabled: Boolean(d.compressionEnabled ?? true),
          simulate429: Boolean(d.simulate429 ?? false),
        });
      },
      (err) => callbacks.onError(err.message)
    )
  );

  unsubs.push(
    onSnapshot(
      collection(db, "users", uid, "providers"),
      (snap) => {
        const order = DEFAULT_PROVIDERS_SEED.map((p) => p.providerId);
        const list: ProviderConfig[] = snap.docs
          .map((d) => {
            const data = d.data();
            const pid = String(data.providerId ?? d.id);
            const fallback = DEFAULT_PROVIDER_BY_ID[pid];
            return {
              id: d.id,
              userId: uid,
              providerId: pid,
              name: String(data.name ?? pid),
              category: asCategory(data.category),
              description: String(data.description ?? ""),
              configured: Boolean(data.configured),
              keyMask: typeof data.keyMask === "string" ? data.keyMask : "",
              circuitState: asCircuitState(data.circuitState),
              latencyMs: Number(data.latencyMs ?? 150),
              freeTokensQuota: String(data.freeTokensQuota ?? "Free Pool"),
              rpmLimit: typeof data.rpmLimit === "number" ? data.rpmLimit : (fallback?.rpmLimit ?? 60),
              tpmLimit: typeof data.tpmLimit === "number" ? data.tpmLimit : (fallback?.tpmLimit ?? 500_000),
              dailyTokenCap:
                typeof data.dailyTokenCap === "number"
                  ? data.dailyTokenCap
                  : (fallback?.dailyTokenCap ?? 5_000_000),
              burstThresholdPercent:
                typeof data.burstThresholdPercent === "number"
                  ? data.burstThresholdPercent
                  : (fallback?.burstThresholdPercent ?? 85),
              models: DEFAULT_MODELS[pid] ?? [{ id: "default", name: "Default Model", contextWindow: "128K" }],
            };
          })
          .sort((a, b) => {
            const ia = order.indexOf(a.providerId);
            const ib = order.indexOf(b.providerId);
            return (ia === -1 ? 999 : ia) - (ib === -1 ? 999 : ib);
          });
        callbacks.onProviders(list);
      },
      (err) => callbacks.onError(err.message)
    )
  );

  unsubs.push(
    onSnapshot(
      collection(db, "users", uid, "combos"),
      (snap) => {
        const list: ComboConfig[] = snap.docs
          .map((d) => {
            const data = d.data();
            const rawTargets = Array.isArray(data.targets) ? data.targets : [];
            const targets: ComboTarget[] = rawTargets.map((t: Record<string, unknown>, idx: number) => ({
              providerId: String(t.providerId ?? "gemini"),
              providerName: String(t.providerName ?? "Google Gemini"),
              modelId: String(t.modelId ?? "gemini-2.5-flash"),
              priority: Number(t.priority ?? idx + 1),
            }));
            return {
              id: d.id,
              userId: uid,
              name: String(data.name ?? "Custom Combo"),
              description: String(data.description ?? ""),
              strategy: String(data.strategy ?? "PRIORITY"),
              targets: targets.length > 0 ? targets : DEFAULT_COMBOS_SEED[0].targets,
              retryCount: Number(data.retryCount ?? 3),
              timeoutMs: Number(data.timeoutMs ?? 15000),
              defaultCombo: Boolean(data.defaultCombo),
            };
          })
          .sort((a, b) => Number(b.defaultCombo) - Number(a.defaultCombo));
        callbacks.onCombos(list);
      },
      (err) => callbacks.onError(err.message)
    )
  );

  unsubs.push(
    onSnapshot(
      query(
        collection(db, "users", uid, "telemetryLogs"),
        orderBy("createdAt", "desc"),
        limit(50)
      ),
      (snap) => {
        const logs: TelemetryEntry[] = snap.docs.map((d) => {
          const data = d.data();
          const ts = data.createdAt as Timestamp | null | undefined;
          return {
            id: d.id,
            userId: uid,
            endpoint: String(data.endpoint ?? "/v1/chat/completions"),
            model: String(data.model ?? ""),
            provider: String(data.provider ?? ""),
            strategy: String(data.strategy ?? ""),
            statusCode: Number(data.statusCode ?? 200),
            latencyMs: Number(data.latencyMs ?? 0),
            promptTokens: Number(data.promptTokens ?? 0),
            completionTokens: Number(data.completionTokens ?? 0),
            savedTokens: Number(data.savedTokens ?? 0),
            circuitBreaker: asCircuitState(data.circuitBreaker),
            fallbackTriggered: Boolean(data.fallbackTriggered),
            clientAgent: String(data.clientAgent ?? "OmniRoute-Web/1.0"),
            createdAtMs: ts?.toMillis ? ts.toMillis() : Date.now(),
          };
        });
        callbacks.onTelemetry(logs);
      },
      (err) => callbacks.onError(err.message)
    )
  );

  return () => {
    unsubs.forEach((u) => u());
  };
}

export async function updateWorkspaceFields(
  uid: string,
  fields: Partial<Pick<UserWorkspace, "activeComboId" | "compressionEnabled" | "simulate429">>
): Promise<void> {
  if (!db) return;
  await updateDoc(doc(db, "users", uid), {
    ...fields,
    updatedAt: serverTimestamp(),
  });
}

export async function pingProviderInCloud(uid: string, providerId: string): Promise<number> {
  if (!db) return 120;
  const latencyMs = Math.floor(72 + Math.random() * 188);
  await updateDoc(doc(db, "users", uid, "providers", providerId), {
    latencyMs,
    circuitState: "CLOSED",
    updatedAt: serverTimestamp(),
  });
  return latencyMs;
}

export async function saveProviderKeyMaskInCloud(
  uid: string,
  providerId: string,
  rawKey: string
): Promise<void> {
  if (!db) return;
  const trimmed = rawKey.trim();
  const configured = trimmed.length > 0;
  await updateDoc(doc(db, "users", uid, "providers", providerId), {
    configured,
    keyMask: maskKey(trimmed),
    updatedAt: serverTimestamp(),
  });
}

export async function saveProviderRateLimitsInCloud(
  uid: string,
  providerId: string,
  limits: ProviderRateLimits
): Promise<void> {
  if (!db) return;
  const safeRpm = Math.min(100_000, Math.max(1, Math.round(limits.rpmLimit)));
  const safeTpm = Math.min(100_000_000, Math.max(1_000, Math.round(limits.tpmLimit)));
  const safeDailyCap = Math.min(1_000_000_000, Math.max(10_000, Math.round(limits.dailyTokenCap)));
  const safeBurst = Math.min(100, Math.max(50, Math.round(limits.burstThresholdPercent)));

  await updateDoc(doc(db, "users", uid, "providers", providerId), {
    rpmLimit: safeRpm,
    tpmLimit: safeTpm,
    dailyTokenCap: safeDailyCap,
    burstThresholdPercent: safeBurst,
    updatedAt: serverTimestamp(),
  });
}

export async function setProviderCircuitStateInCloud(
  uid: string,
  providerId: string,
  circuitState: CircuitState
): Promise<void> {
  if (!db) return;
  await updateDoc(doc(db, "users", uid, "providers", providerId), {
    circuitState,
    updatedAt: serverTimestamp(),
  });
}

export async function resetAllCircuitsInCloud(uid: string, providerIds: string[]): Promise<void> {
  const firestore = db;
  if (!firestore) return;
  await updateWorkspaceFields(uid, { simulate429: false });
  await Promise.all(
    providerIds.map((pid) =>
      updateDoc(doc(firestore, "users", uid, "providers", pid), {
        circuitState: "CLOSED",
        updatedAt: serverTimestamp(),
      })
    )
  );
}

export async function createCustomComboInCloud(
  uid: string,
  name: string,
  description: string,
  strategy: string,
  targets: ComboTarget[]
): Promise<void> {
  if (!db) return;
  const cleanName = name.trim().slice(0, 120);
  if (!cleanName || targets.length === 0) return;
  const comboId = `combo-${crypto.randomUUID().slice(0, 8)}`;
  await setDoc(doc(db, "users", uid, "combos", comboId), {
    userId: uid,
    name: cleanName,
    description: (description.trim() || `Custom ${strategy} routing chain`).slice(0, 300),
    strategy,
    targets: targets.slice(0, 10),
    retryCount: 3,
    timeoutMs: 15000,
    defaultCombo: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  await updateWorkspaceFields(uid, { activeComboId: comboId });
}

export async function appendTelemetryLogInCloud(
  uid: string,
  entry: Omit<TelemetryEntry, "id" | "userId" | "createdAtMs">
): Promise<void> {
  if (!db) return;
  const logId = `log-${crypto.randomUUID().slice(0, 12)}`;
  await setDoc(doc(db, "users", uid, "telemetryLogs", logId), {
    userId: uid,
    endpoint: entry.endpoint.slice(0, 128),
    model: entry.model.slice(0, 128),
    provider: entry.provider.slice(0, 100),
    strategy: entry.strategy.slice(0, 64),
    statusCode: Math.min(599, Math.max(100, entry.statusCode)),
    latencyMs: Math.min(120000, Math.max(0, entry.latencyMs)),
    promptTokens: Math.min(2000000, Math.max(0, entry.promptTokens)),
    completionTokens: Math.min(2000000, Math.max(0, entry.completionTokens)),
    savedTokens: Math.min(2000000, Math.max(0, entry.savedTokens)),
    circuitBreaker: entry.circuitBreaker,
    fallbackTriggered: entry.fallbackTriggered,
    clientAgent: entry.clientAgent.slice(0, 100),
    createdAt: serverTimestamp(),
  });
}

export async function deleteTelemetryLogInCloud(uid: string, logId: string): Promise<void> {
  if (!db) return;
  await deleteDoc(doc(db, "users", uid, "telemetryLogs", logId));
}

export async function countTelemetryLogsOlderThanDaysInCloud(
  uid: string,
  days: number
): Promise<number> {
  if (!db) return 0;
  const safeDays = Math.min(365, Math.max(1, Math.round(days)));
  const cutoffTs = Timestamp.fromMillis(Date.now() - safeDays * 86_400_000);
  const q = query(
    collection(db, "users", uid, "telemetryLogs"),
    where("createdAt", "<", cutoffTs)
  );
  const snap = await getDocs(q);
  return snap.size;
}

export async function pruneTelemetryLogsOlderThanDaysInCloud(
  uid: string,
  days: number
): Promise<number> {
  if (!db) return 0;
  const safeDays = Math.min(365, Math.max(1, Math.round(days)));
  const cutoffTs = Timestamp.fromMillis(Date.now() - safeDays * 86_400_000);
  const q = query(
    collection(db, "users", uid, "telemetryLogs"),
    where("createdAt", "<", cutoffTs)
  );
  const snap = await getDocs(q);
  const docs = snap.docs;
  for (let i = 0; i < docs.length; i += 400) {
    const batch = writeBatch(db);
    for (const d of docs.slice(i, i + 400)) {
      batch.delete(d.ref);
    }
    await batch.commit();
  }
  return docs.length;
}
