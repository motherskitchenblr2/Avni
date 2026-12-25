export type WebhookPlatform = "DISCORD" | "SLACK";

export interface WebhookAlertConfig {
  enabled: boolean;
  platform: WebhookPlatform;
  webhookUrl: string;
}

const STORAGE_KEY = "omniroute_webhook_alert_cfg";
const DISCORD_HOSTS = new Set([
  "discord.com",
  "discordapp.com",
  "ptb.discord.com",
  "canary.discord.com",
]);
const SLACK_HOST = "hooks.slack.com";
const DISPATCH_COOLDOWN_MS = 10_000;
const lastSentByProvider = new Map<string, number>();

export function readWebhookConfig(): WebhookAlertConfig {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return { enabled: false, platform: "DISCORD", webhookUrl: "" };
    const parsed = JSON.parse(raw) as Partial<WebhookAlertConfig>;
    const platform: WebhookPlatform = parsed.platform === "SLACK" ? "SLACK" : "DISCORD";
    const webhookUrl = typeof parsed.webhookUrl === "string" ? parsed.webhookUrl : "";
    const valid = validateWebhookUrl(webhookUrl, platform) === null;
    return {
      enabled: Boolean(parsed.enabled) && valid,
      platform,
      webhookUrl: valid ? webhookUrl : "",
    };
  } catch {
    return { enabled: false, platform: "DISCORD", webhookUrl: "" };
  }
}

export function saveWebhookConfig(cfg: WebhookAlertConfig): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(cfg));
  } catch {
    // ignore storage errors
  }
}

export function clearWebhookConfig(): void {
  try {
    window.localStorage.removeItem(STORAGE_KEY);
  } catch {
    // ignore storage errors
  }
}

export function validateWebhookUrl(rawUrl: string, platform: WebhookPlatform): string | null {
  const trimmed = rawUrl.trim();
  if (!trimmed) return `Enter a valid ${platform === "DISCORD" ? "Discord" : "Slack"} HTTPS webhook URL.`;
  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    return "Invalid URL format.";
  }
  if (parsed.protocol !== "https:") {
    return "Only HTTPS webhook URLs are permitted.";
  }
  if (parsed.username || parsed.password) {
    return "Webhook URLs must not contain embedded credentials.";
  }
  const host = parsed.hostname.toLowerCase();
  if (platform === "DISCORD") {
    if (!DISCORD_HOSTS.has(host) || !parsed.pathname.startsWith("/api/webhooks/")) {
      return "Use an official Discord webhook URL (https://discord.com/api/webhooks/...).";
    }
    return null;
  }
  if (host !== SLACK_HOST || !parsed.pathname.startsWith("/services/")) {
    return "Use an official Slack webhook URL (https://hooks.slack.com/services/...).";
  }
  return null;
}

export function maskWebhookUrl(url: string): string {
  if (!url) return "";
  try {
    const parsed = new URL(url);
    const parts = parsed.pathname.split("/").filter(Boolean).slice(0, 2).join("/");
    return `https://${parsed.hostname}/${parts}/••••${url.slice(-6)}`;
  } catch {
    return "••••";
  }
}

function buildWebhookPayload(
  platform: WebhookPlatform,
  title: string,
  description: string,
  providerName: string,
  latencyMs: number,
  isTest: boolean
): string {
  const timestamp = new Date().toISOString().replace(/\.\d{3}Z$/, "Z");
  if (platform === "DISCORD") {
    return JSON.stringify({
      username: "OmniRoute Alerts",
      embeds: [
        {
          title,
          description,
          color: isTest ? 0x00f0ff : 0xef4444,
          timestamp,
          fields: [
            { name: "Provider", value: providerName, inline: true },
            { name: "Status", value: isTest ? "TEST" : "OPEN (429)", inline: true },
            ...(latencyMs > 0
              ? [{ name: "Latency", value: `${latencyMs} ms`, inline: true }]
              : []),
          ],
          footer: { text: "OmniRoute Gateway Alerts" },
        },
      ],
    });
  }
  const statusLabel = isTest ? "TEST" : "OPEN (429)";
  const latLine = latencyMs > 0 ? ` · Latency: ${latencyMs}ms` : "";
  return JSON.stringify({
    text: `*${title}*\n${description}\nProvider: \`${providerName}\` · Status: \`${statusLabel}\`${latLine} · \`${timestamp}\``,
  });
}

async function postWebhook(
  url: string,
  platform: WebhookPlatform,
  body: string
): Promise<{ ok: boolean; message: string }> {
  const validationError = validateWebhookUrl(url, platform);
  if (validationError) return { ok: false, message: validationError };

  try {
    const res = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body,
      redirect: "error",
    });
    if (res.ok) {
      return {
        ok: true,
        message: `${platform === "DISCORD" ? "Discord" : "Slack"} alert delivered (HTTP ${res.status}).`,
      };
    }
    return {
      ok: false,
      message: `${platform === "DISCORD" ? "Discord" : "Slack"} rejected alert (HTTP ${res.status}). Check the webhook URL.`,
    };
  } catch {
    return {
      ok: false,
      message:
        platform === "SLACK"
          ? "Browser blocked direct Slack webhook call (CORS policy). Test delivery from the OmniRoute Android app."
          : "Could not reach Discord webhook. Check network connectivity and URL.",
    };
  }
}

export async function sendTestWebhookAlert(
  platform: WebhookPlatform,
  url: string
): Promise<{ ok: boolean; message: string }> {
  const payload = buildWebhookPayload(
    platform,
    "OmniRoute Test Alert",
    "Test notification verified from OmniRoute Web Console. Alerts fire automatically when a circuit breaker trips to OPEN.",
    "Connectivity Check",
    0,
    true
  );
  return postWebhook(url, platform, payload);
}

export async function dispatchCircuitOpenWebhook(
  providerId: string,
  providerName: string,
  latencyMs: number
): Promise<{ ok: boolean; message: string } | null> {
  const cfg = readWebhookConfig();
  if (!cfg.enabled || !cfg.webhookUrl) return null;
  const now = Date.now();
  const prev = lastSentByProvider.get(providerId) ?? 0;
  if (now - prev < DISPATCH_COOLDOWN_MS) return null;
  lastSentByProvider.set(providerId, now);

  const payload = buildWebhookPayload(
    cfg.platform,
    "Circuit Breaker Tripped: OPEN",
    `Upstream HTTP 429 triggered failover protection on ${providerName}. Traffic is routing to the next healthy target.`,
    providerName,
    latencyMs,
    false
  );
  return postWebhook(cfg.webhookUrl, cfg.platform, payload);
}
