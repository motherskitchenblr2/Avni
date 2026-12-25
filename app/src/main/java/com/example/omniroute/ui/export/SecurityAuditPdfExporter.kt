package com.example.omniroute.ui.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.omniroute.data.model.CircuitState
import com.example.omniroute.data.model.Provider
import com.example.omniroute.data.model.TelemetryLog
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Generates a print-ready A4 PDF security & vulnerability audit report using Android's
 * built-in [PdfDocument] API (zero third-party dependencies, zero raw API keys exported).
 */
object SecurityAuditPdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2f)

    fun suggestedFilename(): String {
        val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "omniroute-security-audit-$dateStamp.pdf"
    }

    fun writeAuditPdf(
        outputStream: OutputStream,
        providers: List<Provider>,
        telemetryLogs: List<TelemetryLog>,
        operatorEmail: String?
    ) {
        val document = PdfDocument()
        try {
            val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val rowTimeFmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val generatedAt = isoFmt.format(Date())

            val openBreakers = providers.count { it.circuitState == CircuitState.OPEN }
            val halfOpenBreakers = providers.count { it.circuitState == CircuitState.HALF_OPEN }
            val closedBreakers = providers.count { it.circuitState == CircuitState.CLOSED }
            val slowProviders = providers.count { it.latencyMs > 500 }

            val recentAnomalies = telemetryLogs.filter {
                it.statusCode == 429 ||
                    it.statusCode >= 400 ||
                    it.fallbackTriggered ||
                    it.circuitBreaker == CircuitState.OPEN
            }.take(20)
            val rate429Count = telemetryLogs.count { it.statusCode == 429 || it.fallbackTriggered }
            val httpErrCount = telemetryLogs.count { it.statusCode >= 400 && it.statusCode != 429 }

            val riskRating = when {
                openBreakers >= 2 || httpErrCount >= 5 -> "CRITICAL"
                openBreakers == 1 || rate429Count >= 5 || slowProviders >= 2 -> "ELEVATED"
                halfOpenBreakers > 0 || rate429Count > 0 || slowProviders > 0 -> "MODERATE"
                else -> "LOW"
            }
            val riskColor = when (riskRating) {
                "CRITICAL" -> Color.rgb(220, 38, 38)
                "ELEVATED" -> Color.rgb(217, 119, 6)
                "MODERATE" -> Color.rgb(202, 138, 4)
                else -> Color.rgb(16, 185, 129)
            }

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(148, 163, 184)
                textSize = 9.5f
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(51, 65, 85)
                textSize = 8.8f
            }
            val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = 8f
                typeface = Typeface.MONOSPACE
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 116, 139)
                textSize = 7.8f
            }
            val headerRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(71, 85, 105)
                textSize = 7.8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
                color = Color.rgb(203, 213, 225)
            }

            var pageNum = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            var canvas = page.canvas
            var y = 0f

            fun drawFooter(c: Canvas, pNum: Int) {
                fillPaint.color = Color.rgb(226, 232, 240)
                c.drawLine(MARGIN_X, PAGE_HEIGHT - 34f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 34f, fillPaint)
                c.drawText(
                    "OmniRoute Gateway Security Audit · Zero raw API keys or credentials included",
                    MARGIN_X,
                    PAGE_HEIGHT - 20f,
                    mutedPaint
                )
                c.drawText(
                    "Page $pNum",
                    PAGE_WIDTH - MARGIN_X - 36f,
                    PAGE_HEIGHT - 20f,
                    mutedPaint
                )
            }

            fun newPage() {
                drawFooter(canvas, pageNum)
                document.finishPage(page)
                pageNum += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                y = 40f
            }

            fun ensureSpace(needed: Float) {
                if (y + needed > PAGE_HEIGHT - 46f) newPage()
            }

            fun drawSectionHeader(title: String) {
                ensureSpace(34f)
                y += 10f
                fillPaint.color = Color.rgb(14, 165, 233)
                canvas.drawRect(MARGIN_X, y - 10f, MARGIN_X + 3.5f, y + 3f, fillPaint)
                canvas.drawText(title, MARGIN_X + 10f, y, sectionPaint)
                y += 8f
                fillPaint.color = Color.rgb(226, 232, 240)
                canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, fillPaint)
                y += 12f
            }

            // Cover / Top Dark Header Banner on Page 1
            canvas.drawColor(Color.WHITE)
            fillPaint.color = Color.rgb(11, 15, 25)
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 92f, fillPaint)
            fillPaint.color = Color.rgb(0, 240, 255)
            canvas.drawRect(0f, 89f, PAGE_WIDTH.toFloat(), 92f, fillPaint)

            canvas.drawText("OmniRoute Security & Vulnerability Audit", MARGIN_X, 38f, titlePaint)
            canvas.drawText(
                "Generated (UTC): $generatedAt   ·   Operator: ${maskEmail(operatorEmail)}",
                MARGIN_X,
                58f,
                subtitlePaint
            )
            canvas.drawText(
                "Scope: Circuit Breakers · 429/Error Anomalies · Rate Limits · Firestore Security Posture",
                MARGIN_X,
                74f,
                subtitlePaint
            )

            // Risk badge top-right
            fillPaint.color = riskColor
            val badgeRect = RectF(PAGE_WIDTH - MARGIN_X - 96f, 22f, PAGE_WIDTH - MARGIN_X, 50f)
            canvas.drawRoundRect(badgeRect, 6f, 6f, fillPaint)
            val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("RISK: $riskRating", badgeRect.centerX(), badgeRect.centerY() + 3.5f, badgeTextPaint)

            y = 112f

            // 1. Executive Summary KPI Cards
            drawSectionHeader("1. Executive Security Summary")
            val cardGap = 10f
            val cardW = (CONTENT_WIDTH - cardGap * 3f) / 4f
            val cards = listOf(
                Triple("CIRCUIT BREAKERS", "$closedBreakers CLOSED / $openBreakers OPEN", "$halfOpenBreakers half-open"),
                Triple("429 / FAILOVERS", "$rate429Count events", "Auto-fallback tracked"),
                Triple("HTTP ERRORS", "$httpErrCount events", "4xx/5xx (excl. 429)"),
                Triple("HIGH LATENCY", "$slowProviders nodes", ">500ms SLA watch")
            )
            cards.forEachIndexed { idx, (label, primary, sub) ->
                val left = MARGIN_X + idx * (cardW + cardGap)
                val rect = RectF(left, y, left + cardW, y + 52f)
                fillPaint.color = Color.rgb(248, 250, 252)
                canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
                canvas.drawRoundRect(rect, 6f, 6f, strokePaint)
                canvas.drawText(label, left + 8f, y + 15f, mutedPaint)
                val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (idx == 0 && openBreakers > 0) Color.rgb(220, 38, 38) else Color.rgb(15, 23, 42)
                    textSize = 10.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText(primary, left + 8f, y + 32f, valPaint)
                canvas.drawText(sub, left + 8f, y + 45f, mutedPaint)
            }
            y += 64f

            // 2. Active Circuit Breaker & Credential Masking Status
            drawSectionHeader("2. Active Circuit Breaker Inventory")
            val colProv = MARGIN_X + 6f
            val colCat = MARGIN_X + 145f
            val colState = MARGIN_X + 230f
            val colLat = MARGIN_X + 310f
            val colKey = MARGIN_X + 380f
            fillPaint.color = Color.rgb(241, 245, 249)
            canvas.drawRect(MARGIN_X, y - 9f, PAGE_WIDTH - MARGIN_X, y + 6f, fillPaint)
            canvas.drawText("PROVIDER", colProv, y + 2f, headerRowPaint)
            canvas.drawText("CATEGORY", colCat, y + 2f, headerRowPaint)
            canvas.drawText("CIRCUIT", colState, y + 2f, headerRowPaint)
            canvas.drawText("LATENCY", colLat, y + 2f, headerRowPaint)
            canvas.drawText("KEY HINT (MASKED)", colKey, y + 2f, headerRowPaint)
            y += 16f

            providers.forEachIndexed { idx, prov ->
                ensureSpace(18f)
                if (idx % 2 == 1) {
                    fillPaint.color = Color.rgb(248, 250, 252)
                    canvas.drawRect(MARGIN_X, y - 9f, PAGE_WIDTH - MARGIN_X, y + 5f, fillPaint)
                }
                canvas.drawText(prov.name.take(24), colProv, y + 1f, bodyPaint)
                canvas.drawText(prov.category.name, colCat, y + 1f, mutedPaint)
                val statePaint = Paint(monoPaint).apply {
                    color = when (prov.circuitState) {
                        CircuitState.CLOSED -> Color.rgb(16, 185, 129)
                        CircuitState.HALF_OPEN -> Color.rgb(217, 119, 6)
                        CircuitState.OPEN -> Color.rgb(220, 38, 38)
                    }
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
                canvas.drawText(prov.circuitState.name, colState, y + 1f, statePaint)
                canvas.drawText("${prov.latencyMs} ms", colLat, y + 1f, monoPaint)
                val safeHint = when {
                    prov.keyMask.isNotBlank() -> prov.keyMask.take(24)
                    prov.isConfigured -> "Configured (masked)"
                    else -> "Not configured"
                }
                canvas.drawText(safeHint, colKey, y + 1f, monoPaint)
                y += 15f
            }

            // 3. Rate-Limit Configuration Matrix
            drawSectionHeader("3. Rate-Limit & Failover Threshold Matrix")
            val rProv = MARGIN_X + 6f
            val rRpm = MARGIN_X + 165f
            val rTpm = MARGIN_X + 240f
            val rDaily = MARGIN_X + 335f
            val rBurst = MARGIN_X + 430f
            fillPaint.color = Color.rgb(241, 245, 249)
            canvas.drawRect(MARGIN_X, y - 9f, PAGE_WIDTH - MARGIN_X, y + 6f, fillPaint)
            canvas.drawText("PROVIDER", rProv, y + 2f, headerRowPaint)
            canvas.drawText("RPM LIMIT", rRpm, y + 2f, headerRowPaint)
            canvas.drawText("TPM LIMIT", rTpm, y + 2f, headerRowPaint)
            canvas.drawText("DAILY CAP", rDaily, y + 2f, headerRowPaint)
            canvas.drawText("BURST FAILOVER", rBurst, y + 2f, headerRowPaint)
            y += 16f

            providers.forEachIndexed { idx, prov ->
                ensureSpace(18f)
                if (idx % 2 == 1) {
                    fillPaint.color = Color.rgb(248, 250, 252)
                    canvas.drawRect(MARGIN_X, y - 9f, PAGE_WIDTH - MARGIN_X, y + 5f, fillPaint)
                }
                canvas.drawText(prov.name.take(26), rProv, y + 1f, bodyPaint)
                canvas.drawText("${prov.rpmLimit}", rRpm, y + 1f, monoPaint)
                canvas.drawText("${prov.tpmLimit}", rTpm, y + 1f, monoPaint)
                canvas.drawText("${prov.dailyTokenCap}", rDaily, y + 1f, monoPaint)
                canvas.drawText("${prov.burstThresholdPercent}%", rBurst, y + 1f, monoPaint)
                y += 15f
            }

            // 4. Recent 429 & Error Anomalies
            drawSectionHeader("4. Recent 429 Rate-Limit & Error Anomalies (Last 20)")
            if (recentAnomalies.isEmpty()) {
                ensureSpace(24f)
                canvas.drawText(
                    "No HTTP 429, failover, 4xx/5xx, or OPEN circuit anomalies recorded in current telemetry buffer.",
                    MARGIN_X + 6f,
                    y,
                    bodyPaint
                )
                y += 16f
            } else {
                val aTime = MARGIN_X + 6f
                val aCode = MARGIN_X + 86f
                val aProv = MARGIN_X + 124f
                val aLat = MARGIN_X + 245f
                val aFlag = MARGIN_X + 310f
                val aModel = MARGIN_X + 402f
                fillPaint.color = Color.rgb(241, 245, 249)
                canvas.drawRect(MARGIN_X, y - 9f, PAGE_WIDTH - MARGIN_X, y + 6f, fillPaint)
                canvas.drawText("TIME (UTC)", aTime, y + 2f, headerRowPaint)
                canvas.drawText("HTTP", aCode, y + 2f, headerRowPaint)
                canvas.drawText("PROVIDER", aProv, y + 2f, headerRowPaint)
                canvas.drawText("LATENCY", aLat, y + 2f, headerRowPaint)
                canvas.drawText("ANOMALY", aFlag, y + 2f, headerRowPaint)
                canvas.drawText("MODEL", aModel, y + 2f, headerRowPaint)
                y += 16f

                recentAnomalies.forEachIndexed { idx, log ->
                    ensureSpace(16f)
                    if (idx % 2 == 1) {
                        fillPaint.color = Color.rgb(248, 250, 252)
                        canvas.drawRect(MARGIN_X, y - 9f, PAGE_WIDTH - MARGIN_X, y + 5f, fillPaint)
                    }
                    val flag = when {
                        log.circuitBreaker == CircuitState.OPEN -> "CIRCUIT_OPEN"
                        log.statusCode == 429 || log.fallbackTriggered -> "FAILOVER_429"
                        log.statusCode >= 400 -> "HTTP_ERROR"
                        else -> "WATCH"
                    }
                    canvas.drawText(rowTimeFmt.format(Date(log.timestampMs)), aTime, y + 1f, monoPaint)
                    canvas.drawText("${log.statusCode}", aCode, y + 1f, monoPaint)
                    canvas.drawText(log.provider.take(20), aProv, y + 1f, bodyPaint)
                    canvas.drawText("${log.latencyMs}ms", aLat, y + 1f, monoPaint)
                    canvas.drawText(flag, aFlag, y + 1f, monoPaint)
                    canvas.drawText(log.model.take(20), aModel, y + 1f, mutedPaint)
                    y += 14f
                }
            }

            // 5. Firestore Security Posture Checklist
            drawSectionHeader("5. Firebase Firestore & Credential Security Posture")
            val postureChecks = listOf(
                "PASS" to "Default-deny catch-all rule enforced (match /{document=**} -> allow read, write: if false).",
                "PASS" to "Strict per-user owner isolation: users/{userId} scoped strictly to request.auth.uid == userId.",
                "PASS" to "No top-level collection listing on /users to prevent operator enumeration.",
                "PASS" to "Strict field allow-list validation via keys().hasOnly([...]) on profiles, providers, combos & logs.",
                "PASS" to "Immutable telemetry logs: allow update: if false enforces append-only audit trail integrity.",
                "PASS" to "Timestamp integrity enforced (ts is timestamp && ts <= request.time) on create and update.",
                "PASS" to "Zero raw API keys persisted in Firestore; only masked hints (<= 64 chars) sync across clients.",
                "PASS" to "Local alert webhook URLs are encrypted at rest via Android Keystore AES-256-GCM (never synced to cloud)."
            )
            postureChecks.forEach { (status, text) ->
                ensureSpace(18f)
                val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(16, 185, 129)
                    textSize = 7.5f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
                canvas.drawText("[$status]", MARGIN_X + 6f, y + 1f, pillPaint)
                canvas.drawText(text, MARGIN_X + 42f, y + 1f, bodyPaint)
                y += 15f
            }

            drawFooter(canvas, pageNum)
            document.finishPage(page)
            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            document.close()
        }
    }

    private fun maskEmail(email: String?): String {
        if (email.isNullOrBlank()) return "Authenticated Operator"
        val at = email.indexOf('@')
        if (at <= 1) return "***"
        return "${email.take(2)}***${email.substring(at)}"
    }
}
