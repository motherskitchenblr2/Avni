package com.example.omniroute.ui.security

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import kotlin.math.ceil

enum class RotationIntervalDays(val days: Int, val label: String) {
    DAYS_30(30, "30d"),
    DAYS_60(60, "60d"),
    DAYS_90(90, "90d");

    companion object {
        fun fromDays(days: Int): RotationIntervalDays = when (days) {
            30 -> DAYS_30
            60 -> DAYS_60
            90 -> DAYS_90
            else -> DAYS_90
        }
    }
}

data class KeyRotationSchedule(
    val providerId: String,
    val enabled: Boolean = false,
    val intervalDays: Int = 90,
    val lastRotatedAtMs: Long = 0L,
    val maskedHint: String = "No key mask"
)

data class KeyRotationStatus(
    val daysRemaining: Int,
    val isDue: Boolean,
    val isDueSoon: Boolean,
    val countdownLabel: String,
    val badgeLabel: String?
)

/**
 * Local-only API key rotation schedule store.
 * Strictly stores rotation metadata and masked hints — NEVER raw API keys.
 * Kept local in SharedPreferences to avoid modifying strict Firestore security rules.
 */
class KeyRotationManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAll(): Map<String, KeyRotationSchedule> {
        val raw = prefs.getString(KEY_SCHEDULES, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, KeyRotationSchedule>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val providerId = keys.next()
                val obj = root.optJSONObject(providerId) ?: continue
                val interval = sanitizeInterval(obj.optInt("intervalDays", 90))
                val lastRotated = obj.optLong("lastRotatedAtMs", 0L).coerceAtLeast(0L)
                val enabled = obj.optBoolean("enabled", false)
                val maskedHint = sanitizeMaskedHint(obj.optString("maskedHint", ""))
                result[providerId] = KeyRotationSchedule(
                    providerId = providerId,
                    enabled = enabled,
                    intervalDays = interval,
                    lastRotatedAtMs = lastRotated,
                    maskedHint = maskedHint
                )
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun setEnabled(
        providerId: String,
        enabled: Boolean,
        currentMaskedHint: String,
        nowMs: Long = System.currentTimeMillis()
    ): Map<String, KeyRotationSchedule> {
        val map = loadAll().toMutableMap()
        val existing = map[providerId] ?: KeyRotationSchedule(
            providerId = providerId,
            intervalDays = 90,
            lastRotatedAtMs = nowMs,
            maskedHint = sanitizeMaskedHint(currentMaskedHint)
        )
        map[providerId] = existing.copy(
            enabled = enabled,
            lastRotatedAtMs = if (existing.lastRotatedAtMs > 0L) existing.lastRotatedAtMs else nowMs,
            maskedHint = sanitizeMaskedHint(currentMaskedHint.ifBlank { existing.maskedHint })
        )
        persist(map)
        return map
    }

    fun setIntervalDays(
        providerId: String,
        days: Int,
        currentMaskedHint: String,
        nowMs: Long = System.currentTimeMillis()
    ): Map<String, KeyRotationSchedule> {
        val map = loadAll().toMutableMap()
        val existing = map[providerId] ?: KeyRotationSchedule(
            providerId = providerId,
            enabled = true,
            lastRotatedAtMs = nowMs,
            maskedHint = sanitizeMaskedHint(currentMaskedHint)
        )
        map[providerId] = existing.copy(
            enabled = true,
            intervalDays = sanitizeInterval(days),
            lastRotatedAtMs = if (existing.lastRotatedAtMs > 0L) existing.lastRotatedAtMs else nowMs,
            maskedHint = sanitizeMaskedHint(currentMaskedHint.ifBlank { existing.maskedHint })
        )
        persist(map)
        return map
    }

    fun markRotated(
        providerId: String,
        currentMaskedHint: String,
        nowMs: Long = System.currentTimeMillis()
    ): Map<String, KeyRotationSchedule> {
        val map = loadAll().toMutableMap()
        val existing = map[providerId] ?: KeyRotationSchedule(
            providerId = providerId,
            enabled = true,
            intervalDays = 90
        )
        map[providerId] = existing.copy(
            enabled = true,
            lastRotatedAtMs = nowMs,
            maskedHint = sanitizeMaskedHint(currentMaskedHint.ifBlank { existing.maskedHint })
        )
        persist(map)
        return map
    }

    private fun persist(map: Map<String, KeyRotationSchedule>) {
        val root = JSONObject()
        map.forEach { (id, item) ->
            val obj = JSONObject()
                .put("enabled", item.enabled)
                .put("intervalDays", sanitizeInterval(item.intervalDays))
                .put("lastRotatedAtMs", item.lastRotatedAtMs.coerceAtLeast(0L))
                .put("maskedHint", sanitizeMaskedHint(item.maskedHint))
            root.put(id, obj)
        }
        prefs.edit().putString(KEY_SCHEDULES, root.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "omniroute_key_rotation"
        private const val KEY_SCHEDULES = "schedules_json"
        private const val DAY_MS = 86_400_000L
        const val DUE_SOON_THRESHOLD_DAYS = 7

        fun sanitizeInterval(days: Int): Int = when (days) {
            30, 60, 90 -> days
            else -> 90
        }

        /**
         * Ensures only a short masked hint is ever persisted — never raw credentials.
         */
        fun sanitizeMaskedHint(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return "No key mask"
            val alreadyMasked = trimmed.contains('•') || trimmed.contains('*')
            if (alreadyMasked) {
                return trimmed.take(24)
            }
            if (trimmed.equals("No key mask", ignoreCase = true) ||
                trimmed.equals("Configured", ignoreCase = true) ||
                trimmed.equals("Not configured", ignoreCase = true)
            ) {
                return trimmed
            }
            // Fallback defensive masking if unmasked text is ever supplied
            val tail = trimmed.takeLast(4)
            return "••••$tail"
        }

        fun computeStatus(
            schedule: KeyRotationSchedule?,
            nowMs: Long = System.currentTimeMillis()
        ): KeyRotationStatus {
            if (schedule == null || !schedule.enabled || schedule.lastRotatedAtMs <= 0L) {
                return KeyRotationStatus(
                    daysRemaining = schedule?.intervalDays ?: 90,
                    isDue = false,
                    isDueSoon = false,
                    countdownLabel = "Schedule off",
                    badgeLabel = null
                )
            }
            val safeInterval = sanitizeInterval(schedule.intervalDays)
            val nextDueMs = schedule.lastRotatedAtMs + safeInterval * DAY_MS
            val remainingMs = nextDueMs - nowMs
            val daysRemaining = ceil(remainingMs.toDouble() / DAY_MS.toDouble()).toInt()
            return when {
                daysRemaining <= 0 -> KeyRotationStatus(
                    daysRemaining = daysRemaining,
                    isDue = true,
                    isDueSoon = false,
                    countdownLabel = if (daysRemaining == 0) "Due today" else "Overdue ${-daysRemaining}d",
                    badgeLabel = "ROTATION DUE"
                )
                daysRemaining <= DUE_SOON_THRESHOLD_DAYS -> KeyRotationStatus(
                    daysRemaining = daysRemaining,
                    isDue = false,
                    isDueSoon = true,
                    countdownLabel = "Due in ${daysRemaining}d",
                    badgeLabel = "DUE SOON"
                )
                else -> KeyRotationStatus(
                    daysRemaining = daysRemaining,
                    isDue = false,
                    isDueSoon = false,
                    countdownLabel = "Next in ${daysRemaining}d",
                    badgeLabel = null
                )
            }
        }
    }
}
