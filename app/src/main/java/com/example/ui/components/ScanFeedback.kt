package com.example.ui.components

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Plays a short, non-blocking counter feedback tone for successful or rejected QR scans.
 * Safe across all devices without needing any extra audio permissions.
 */
object ScanFeedback {
    fun playSuccessChime() {
        playTone(ToneGenerator.TONE_PROP_ACK, durationMs = 160, volume = 70)
    }

    fun playRewardChime() {
        playTone(ToneGenerator.TONE_PROP_BEEP2, durationMs = 240, volume = 80)
    }

    fun playErrorTone() {
        playTone(ToneGenerator.TONE_PROP_NACK, durationMs = 180, volume = 65)
    }

    private fun playTone(toneType: Int, durationMs: Int, volume: Int) {
        try {
            val generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, volume)
            generator.startTone(toneType, durationMs)
            Thread {
                try {
                    Thread.sleep((durationMs + 80).toLong())
                } catch (_: InterruptedException) {
                } finally {
                    try {
                        generator.release()
                    } catch (_: Exception) {
                    }
                }
            }.start()
        } catch (_: Exception) {
            // Gracefully ignore on devices/emulators without audio output
        }
    }
}
