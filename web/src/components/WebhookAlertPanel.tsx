import { useState } from "react";
import { Bell, CheckCircle2, ChevronDown, ChevronUp, Lock, Send, Trash2 } from "lucide-react";
import {
  clearWebhookConfig,
  maskWebhookUrl,
  readWebhookConfig,
  saveWebhookConfig,
  sendTestWebhookAlert,
  validateWebhookUrl,
  type WebhookAlertConfig,
  type WebhookPlatform,
} from "../lib/webhookAlerts";

export function WebhookAlertPanel() {
  const [expanded, setExpanded] = useState(false);
  const [saved, setSaved] = useState<WebhookAlertConfig>(() => readWebhookConfig());
  const [platform, setPlatform] = useState<WebhookPlatform>(saved.platform);
  const [urlInput, setUrlInput] = useState("");
  const [testing, setTesting] = useState(false);
  const [status, setStatus] = useState<{ ok: boolean; message: string } | null>(null);

  function handleSave() {
    const targetUrl = urlInput.trim() || saved.webhookUrl;
    const validationError = validateWebhookUrl(targetUrl, platform);
    if (validationError) {
      setStatus({ ok: false, message: validationError });
      return;
    }
    const next: WebhookAlertConfig = {
      enabled: true,
      platform,
      webhookUrl: targetUrl,
    };
    saveWebhookConfig(next);
    setSaved(next);
    setUrlInput("");
    setStatus({
      ok: true,
      message: `${platform === "DISCORD" ? "Discord" : "Slack"} webhook saved locally (not synced to Firestore).`,
    });
  }

  function handleToggleEnabled() {
    if (!saved.webhookUrl) {
      setStatus({ ok: false, message: "Save a valid webhook URL before enabling alerts." });
      return;
    }
    const next = { ...saved, enabled: !saved.enabled };
    saveWebhookConfig(next);
    setSaved(next);
    setStatus({
      ok: true,
      message: next.enabled ? "Webhook trip alerts enabled." : "Webhook trip alerts paused.",
    });
  }

  function handleClear() {
    clearWebhookConfig();
    setSaved({ enabled: false, platform, webhookUrl: "" });
    setUrlInput("");
    setStatus({ ok: true, message: "Webhook URL cleared from local storage." });
  }

  async function handleTest() {
    const targetUrl = urlInput.trim() || saved.webhookUrl;
    setTesting(true);
    setStatus(null);
    try {
      const result = await sendTestWebhookAlert(platform, targetUrl);
      setStatus(result);
    } finally {
      setTesting(false);
    }
  }

  return (
    <div className="rounded-2xl bg-[#131927] border border-[#243047] overflow-hidden">
      <button
        type="button"
        onClick={() => setExpanded((v) => !v)}
        className="w-full px-5 py-4 flex flex-wrap items-center justify-between gap-3 text-left cursor-pointer hover:bg-[#1B2335]/40 transition"
      >
        <div className="flex items-center gap-3">
          <div
            className="h-9 w-9 rounded-xl flex items-center justify-center shrink-0"
            style={{
              backgroundColor: saved.enabled ? "rgba(16, 185, 129, 0.16)" : "var(--omni-accent-soft)",
            }}
          >
            <Bell
              className="w-4 h-4"
              style={{ color: saved.enabled ? "#10B981" : "var(--omni-accent)" }}
            />
          </div>
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-sm font-bold text-[#F1F5F9]">Webhook Trip Alerts</span>
              <span
                className={`px-2 py-0.5 rounded-md font-mono text-[10px] font-bold ${
                  saved.enabled
                    ? "bg-[#10B981]/15 text-[#10B981]"
                    : "bg-[#1B2335] text-[#94A3B8]"
                }`}
              >
                {saved.enabled ? `${saved.platform} ON` : "OFF"}
              </span>
            </div>
            <div className="text-xs text-[#64748B]">
              {saved.webhookUrl
                ? `${maskWebhookUrl(saved.webhookUrl)} · local device only`
                : "Notify Discord or Slack when a circuit breaker trips to OPEN"}
            </div>
          </div>
        </div>
        {expanded ? (
          <ChevronUp className="w-4 h-4 text-[#94A3B8]" />
        ) : (
          <ChevronDown className="w-4 h-4 text-[#94A3B8]" />
        )}
      </button>

      {expanded && (
        <div className="px-5 pb-5 pt-3 border-t border-[#243047] space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="inline-flex rounded-xl bg-[#0E1320] border border-[#243047] p-1">
              {(["DISCORD", "SLACK"] as const).map((id) => {
                const active = platform === id;
                return (
                  <button
                    key={id}
                    type="button"
                    onClick={() => {
                      setPlatform(id);
                      setStatus(null);
                    }}
                    className="px-3 py-1.5 rounded-lg text-xs font-bold transition cursor-pointer"
                    style={
                      active
                        ? {
                            backgroundColor: "var(--omni-accent-soft)",
                            color: "var(--omni-accent)",
                          }
                        : { color: "#94A3B8" }
                    }
                  >
                    {id === "DISCORD" ? "Discord" : "Slack"}
                  </button>
                );
              })}
            </div>

            <button
              type="button"
              onClick={handleToggleEnabled}
              aria-pressed={saved.enabled}
              className={`px-3 py-1.5 rounded-xl border text-xs font-bold cursor-pointer transition ${
                saved.enabled
                  ? "bg-[#10B981]/15 border-[#10B981]/50 text-[#10B981]"
                  : "bg-[#1B2335] border-[#243047] text-[#94A3B8]"
              }`}
            >
              {saved.enabled ? "Alerts Enabled" : "Alerts Paused"}
            </button>
          </div>

          <div className="space-y-1.5">
            <label className="block text-xs font-semibold text-[#94A3B8]">
              {platform === "DISCORD" ? "Discord" : "Slack"} Incoming Webhook URL (HTTPS only)
            </label>
            <input
              type="password"
              value={urlInput}
              onChange={(e) => {
                setUrlInput(e.target.value);
                setStatus(null);
              }}
              placeholder={
                saved.webhookUrl
                  ? "Saved securely — paste a new URL to replace..."
                  : platform === "DISCORD"
                    ? "https://discord.com/api/webhooks/ID/TOKEN"
                    : "https://hooks.slack.com/services/T.../B.../..."
              }
              autoComplete="off"
              className="w-full rounded-xl bg-[#0E1320] border border-[#243047] px-3.5 py-2.5 text-xs font-mono text-[#F1F5F9] placeholder-[#64748B] focus:outline-none focus:border-[#00F0FF]"
            />
            <div className="flex items-center gap-1.5 text-[10px] text-[#64748B]">
              <Lock className="w-3 h-3 shrink-0" />
              <span>
                Zero hardcoded URLs · verified against official {platform === "DISCORD" ? "Discord" : "Slack"} HTTPS domains · stored locally (never synced to Firestore)
              </span>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            <button
              type="button"
              onClick={handleSave}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-[#0B0F19] cursor-pointer"
              style={{ backgroundColor: "var(--omni-accent)" }}
            >
              <CheckCircle2 className="w-3.5 h-3.5" />
              Save Webhook
            </button>
            <button
              type="button"
              onClick={handleTest}
              disabled={testing || (!urlInput.trim() && !saved.webhookUrl)}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border border-[#243047] bg-[#1B2335] hover:bg-[#243047] disabled:opacity-45 text-xs font-bold text-[#F1F5F9] cursor-pointer"
            >
              <Send className="w-3.5 h-3.5" />
              {testing ? "Sending..." : "Send Test Alert"}
            </button>
            {saved.webhookUrl && (
              <button
                type="button"
                onClick={handleClear}
                className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-[#EF4444]/40 text-[#EF4444] hover:bg-[#EF4444]/10 text-xs font-semibold cursor-pointer ml-auto"
              >
                <Trash2 className="w-3.5 h-3.5" />
                Remove
              </button>
            )}
          </div>

          {status && (
            <div
              className={`rounded-xl border px-3 py-2 text-xs font-medium ${
                status.ok
                  ? "bg-[#10B981]/15 border-[#10B981]/45 text-[#10B981]"
                  : "bg-[#EF4444]/15 border-[#EF4444]/45 text-[#EF4444]"
              }`}
            >
              {status.message}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
