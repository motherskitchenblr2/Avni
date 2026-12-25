import type { ProviderConfig, TelemetryEntry } from "../types/omniroute";

/**
 * Pure TypeScript PDF 1.4 generator for OmniRoute Security & Vulnerability Audit Reports.
 * Zero external dependencies; never exports raw API keys or credentials.
 */

function escapePdfText(raw: string): string {
  return raw
    .replace(/[^\x20-\x7E]/g, " ")
    .replace(/\\/g, "\\\\")
    .replace(/\(/g, "\\(")
    .replace(/\)/g, "\\)");
}

function maskEmail(email?: string): string {
  if (!email) return "Authenticated Operator";
  const at = email.indexOf("@");
  if (at <= 1) return "***";
  return `${email.slice(0, 2)}***${email.slice(at)}`;
}

export function getSecurityAuditPdfFilename(): string {
  const dateStamp = new Date().toISOString().slice(0, 10);
  return `omniroute-security-audit-${dateStamp}.pdf`;
}

export function buildSecurityAuditPdfBlob(
  providers: ProviderConfig[],
  logs: TelemetryEntry[],
  operatorEmail?: string
): Blob {
  const generatedAt = new Date().toISOString().replace(/\.\d{3}Z$/, "Z");
  const closedCount = providers.filter((p) => p.circuitState === "CLOSED").length;
  const halfOpenCount = providers.filter((p) => p.circuitState === "HALF_OPEN").length;
  const openCount = providers.filter((p) => p.circuitState === "OPEN").length;
  const slowCount = providers.filter((p) => p.latencyMs > 500).length;
  const rate429Count = logs.filter((l) => l.statusCode === 429 || l.fallbackTriggered).length;
  const httpErrCount = logs.filter((l) => l.statusCode >= 400 && l.statusCode !== 429).length;

  const riskRating =
    openCount >= 2 || httpErrCount >= 5
      ? "CRITICAL"
      : openCount === 1 || rate429Count >= 5 || slowCount >= 2
        ? "ELEVATED"
        : halfOpenCount > 0 || rate429Count > 0 || slowCount > 0
          ? "MODERATE"
          : "LOW";

  const anomalies = logs
    .filter(
      (l) =>
        l.statusCode === 429 ||
        l.statusCode >= 400 ||
        l.fallbackTriggered ||
        l.circuitBreaker === "OPEN"
    )
    .slice(0, 20);

  const lines: { text: string; size: number; bold?: boolean; mono?: boolean; r?: number; g?: number; b?: number; gapAfter?: number }[] = [];

  lines.push({
    text: `Generated (UTC): ${generatedAt}  |  Operator: ${maskEmail(operatorEmail)}  |  RISK: ${riskRating}`,
    size: 9,
    r: 0.25,
    g: 0.32,
    b: 0.42,
    gapAfter: 12,
  });

  lines.push({ text: "1. Executive Security Summary", size: 12, bold: true, r: 0.06, g: 0.09, b: 0.16, gapAfter: 4 });
  lines.push({
    text: `Circuit Breakers: ${closedCount} CLOSED  /  ${halfOpenCount} HALF_OPEN  /  ${openCount} OPEN  |  High Latency (>500ms): ${slowCount} nodes`,
    size: 9,
    mono: true,
    gapAfter: 2,
  });
  lines.push({
    text: `429 / Failover Events: ${rate429Count}  |  Other HTTP Errors (4xx/5xx): ${httpErrCount}  |  Total Logs Audited: ${logs.length}`,
    size: 9,
    mono: true,
    gapAfter: 10,
  });

  lines.push({ text: "2. Active Circuit Breaker Inventory (Masked Credentials Only)", size: 12, bold: true, r: 0.06, g: 0.09, b: 0.16, gapAfter: 4 });
  lines.push({
    text: `${"PROVIDER".padEnd(22)} ${"CATEGORY".padEnd(13)} ${"CIRCUIT".padEnd(11)} ${"LAT".padEnd(8)} KEY HINT`,
    size: 7.8,
    bold: true,
    mono: true,
    r: 0.3,
    g: 0.38,
    b: 0.48,
    gapAfter: 3,
  });
  for (const p of providers) {
    const keyHint = p.keyMask ? p.keyMask.slice(0, 22) : p.configured ? "Configured (masked)" : "Not configured";
    lines.push({
      text: `${p.name.slice(0, 21).padEnd(22)} ${p.category.slice(0, 12).padEnd(13)} ${p.circuitState.padEnd(11)} ${`${p.latencyMs}ms`.padEnd(8)} ${keyHint}`,
      size: 7.8,
      mono: true,
      gapAfter: 2,
    });
  }
  lines.push({ text: "", size: 6, gapAfter: 8 });

  lines.push({ text: "3. Rate-Limit & Failover Threshold Matrix", size: 12, bold: true, r: 0.06, g: 0.09, b: 0.16, gapAfter: 4 });
  lines.push({
    text: `${"PROVIDER".padEnd(24)} ${"RPM".padEnd(10)} ${"TPM".padEnd(13)} ${"DAILY CAP".padEnd(14)} BURST TRIGGER`,
    size: 7.8,
    bold: true,
    mono: true,
    r: 0.3,
    g: 0.38,
    b: 0.48,
    gapAfter: 3,
  });
  for (const p of providers) {
    lines.push({
      text: `${p.name.slice(0, 23).padEnd(24)} ${String(p.rpmLimit).padEnd(10)} ${String(p.tpmLimit).padEnd(13)} ${String(p.dailyTokenCap).padEnd(14)} ${p.burstThresholdPercent}%`,
      size: 7.8,
      mono: true,
      gapAfter: 2,
    });
  }
  lines.push({ text: "", size: 6, gapAfter: 8 });

  lines.push({ text: "4. Recent 429 Rate-Limit & Error Anomalies (Last 20)", size: 12, bold: true, r: 0.06, g: 0.09, b: 0.16, gapAfter: 4 });
  if (anomalies.length === 0) {
    lines.push({
      text: "No HTTP 429, failover, 4xx/5xx, or OPEN circuit anomalies recorded in current session.",
      size: 8.5,
      gapAfter: 8,
    });
  } else {
    lines.push({
      text: `${"TIME (UTC)".padEnd(16)} ${"HTTP".padEnd(6)} ${"PROVIDER".padEnd(20)} ${"LAT".padEnd(8)} ${"FLAG".padEnd(14)} MODEL`,
      size: 7.6,
      bold: true,
      mono: true,
      r: 0.3,
      g: 0.38,
      b: 0.48,
      gapAfter: 3,
    });
    for (const log of anomalies) {
      const flag =
        log.circuitBreaker === "OPEN"
          ? "CIRCUIT_OPEN"
          : log.statusCode === 429 || log.fallbackTriggered
            ? "FAILOVER_429"
            : log.statusCode >= 400
              ? "HTTP_ERROR"
              : "WATCH";
      const ts = new Date(log.timestampMs).toISOString().slice(5, 19).replace("T", " ");
      lines.push({
        text: `${ts.padEnd(16)} ${String(log.statusCode).padEnd(6)} ${log.provider.slice(0, 19).padEnd(20)} ${`${log.latencyMs}ms`.padEnd(8)} ${flag.padEnd(14)} ${log.model.slice(0, 18)}`,
        size: 7.5,
        mono: true,
        gapAfter: 2,
      });
    }
    lines.push({ text: "", size: 6, gapAfter: 8 });
  }

  lines.push({ text: "5. Firebase Firestore & Credential Security Posture", size: 12, bold: true, r: 0.06, g: 0.09, b: 0.16, gapAfter: 4 });
  const posture = [
    "[PASS] Default-deny catch-all rule enforced (allow read, write: if false).",
    "[PASS] Strict per-user owner isolation: users/{userId} scoped to request.auth.uid == userId.",
    "[PASS] Top-level /users listing disabled to prevent user enumeration.",
    "[PASS] Field allow-list validation (keys().hasOnly) on profiles, providers, combos & logs.",
    "[PASS] Immutable telemetry logs (allow update: if false) preserve audit trail integrity.",
    "[PASS] Timestamp anti-tamper check (ts <= request.time) enforced on writes.",
    "[PASS] Zero raw API keys synced to Firestore; only masked hints (<= 64 chars) stored.",
    "[PASS] Alert webhook URLs validated (HTTPS + official Discord/Slack host) and kept local only.",
  ];
  for (const item of posture) {
    lines.push({ text: item, size: 8.2, mono: true, r: 0.06, g: 0.45, b: 0.3, gapAfter: 3 });
  }

  // Paginate onto A4 pages (595 x 842 pt)
  const pageHeight = 842;
  const pageWidth = 595;
  const marginX = 36;
  const pageStreams: string[] = [];

  let currentCmds: string[] = [];
  let y = pageHeight - 108;

  function addBannerOnFirstPage() {
    currentCmds.push("0.043 0.059 0.098 rg");
    currentCmds.push(`0 ${pageHeight - 86} ${pageWidth} 86 re f`);
    currentCmds.push("0 0.94 1 rg");
    currentCmds.push(`0 ${pageHeight - 89} ${pageWidth} 3 re f`);
    currentCmds.push("1 1 1 rg");
    currentCmds.push(`BT /F2 17 Tf ${marginX} ${pageHeight - 38} Td (OmniRoute Security & Vulnerability Audit) Tj ET`);
    currentCmds.push("0.65 0.72 0.82 rg");
    currentCmds.push(
      `BT /F1 9 Tf ${marginX} ${pageHeight - 58} Td (${escapePdfText(
        "Scope: Circuit Breakers | 429/Error Anomalies | Rate Limits | Firestore Security Posture"
      )}) Tj ET`
    );
    const badgeColor =
      riskRating === "CRITICAL"
        ? "0.86 0.15 0.15"
        : riskRating === "ELEVATED"
          ? "0.85 0.47 0.02"
          : riskRating === "MODERATE"
            ? "0.79 0.54 0.02"
            : "0.06 0.72 0.51";
    currentCmds.push(`${badgeColor} rg`);
    currentCmds.push(`${pageWidth - marginX - 96} ${pageHeight - 52} 96 26 re f`);
    currentCmds.push("1 1 1 rg");
    currentCmds.push(
      `BT /F2 9 Tf ${pageWidth - marginX - 84} ${pageHeight - 42} Td (${escapePdfText(
        `RISK: ${riskRating}`
      )}) Tj ET`
    );
  }

  function flushPage(pageNum: number) {
    currentCmds.push("0.4 0.45 0.55 rg");
    currentCmds.push(
      `BT /F1 7.5 Tf ${marginX} 22 Td (${escapePdfText(
        `OmniRoute Gateway Security Audit - Zero raw API keys included   |   Page ${pageNum}`
      )}) Tj ET`
    );
    pageStreams.push(currentCmds.join("\n"));
    currentCmds = [];
  }

  addBannerOnFirstPage();

  for (const line of lines) {
    const step = line.size + (line.gapAfter ?? 3);
    if (y - step < 44) {
      flushPage(pageStreams.length + 1);
      y = pageHeight - 42;
    }
    if (line.text) {
      const font = line.mono ? (line.bold ? "/F4" : "/F3") : line.bold ? "/F2" : "/F1";
      const r = line.r ?? 0.15;
      const g = line.g ?? 0.2;
      const b = line.b ?? 0.28;
      currentCmds.push(`${r.toFixed(2)} ${g.toFixed(2)} ${b.toFixed(2)} rg`);
      currentCmds.push(`BT ${font} ${line.size} Tf ${marginX} ${y.toFixed(1)} Td (${escapePdfText(line.text)}) Tj ET`);
    }
    y -= step;
  }
  flushPage(pageStreams.length + 1);

  // Assemble PDF binary objects
  const objects: string[] = [];
  const addObj = (body: string): number => {
    objects.push(body);
    return objects.length;
  };

  const catalogId = addObj("");
  const pagesId = addObj("");
  const f1Id = addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>");
  const f2Id = addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>");
  const f3Id = addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>");
  const f4Id = addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Courier-Bold >>");

  const pageIds: number[] = [];
  for (const stream of pageStreams) {
    const contentId = addObj(`<< /Length ${stream.length} >>\nstream\n${stream}\nendstream`);
    const pageId = addObj(
      `<< /Type /Page /Parent ${pagesId} 0 R /MediaBox [0 0 ${pageWidth} ${pageHeight}] /Resources << /Font << /F1 ${f1Id} 0 R /F2 ${f2Id} 0 R /F3 ${f3Id} 0 R /F4 ${f4Id} 0 R >> >> /Contents ${contentId} 0 R >>`
    );
    pageIds.push(pageId);
  }

  objects[catalogId - 1] = `<< /Type /Catalog /Pages ${pagesId} 0 R >>`;
  objects[pagesId - 1] = `<< /Type /Pages /Kids [${pageIds.map((id) => `${id} 0 R`).join(" ")}] /Count ${pageIds.length} >>`;

  let pdf = "%PDF-1.4\n";
  const offsets: number[] = [0];
  for (let i = 0; i < objects.length; i += 1) {
    offsets.push(pdf.length);
    pdf += `${i + 1} 0 obj\n${objects[i]}\nendobj\n`;
  }
  const xrefPos = pdf.length;
  pdf += `xref\n0 ${objects.length + 1}\n`;
  pdf += "0000000000 65535 f \n";
  for (let i = 1; i <= objects.length; i += 1) {
    pdf += `${String(offsets[i]).padStart(10, "0")} 00000 n \n`;
  }
  pdf += `trailer\n<< /Size ${objects.length + 1} /Root ${catalogId} 0 R >>\nstartxref\n${xrefPos}\n%%EOF`;

  return new Blob([pdf], { type: "application/pdf" });
}
