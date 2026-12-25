package com.example.omniroute.ui.audio

import android.media.AudioManager
import android.media.ToneGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lightweight zero-permission audio alert player for HTTP 429 circuit-breaker trips.
 * Synthesizes a short dual-pulse warning chime via [ToneGenerator].
 */
class CircuitBreakerAlertPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var lastPlayedAtMs: Long = 0L

    fun playCircuitTripAlert(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastPlayedAtMs < DEDUP_COOLDOWN_MS) return
        lastPlayedAtMs = now

        scope.launch {
            var generator: ToneGenerator? = null
            try {
                generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, ALERT_VOLUME_PCT)
                generator.startTone(ToneGenerator.TONE_CDMA_HIGH_L, 140)
                delay(180L)
                generator.startTone(ToneGenerator.TONE_CDMA_LOW_L, 180)
                delay(240L)
            } catch (_: Throwable) {
                // Gracefully ignore audio errors on headless devices or restricted audio sessions
            } finally {
                try {
                    generator?.release()
                } catch (_: Throwable) {
                    // no-op
                }
            }
        }
    }

    fun release() {
        scope.cancel()
    }

    private companion object {
        const val DEDUP_COOLDOWN_MS = 1200L
        const val ALERT_VOLUME_PCT = 78
    }
}
