package com.example.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Tactile haptic feedback controller for MindSparQ Racing.
 * Produces distinct, rate-limited vibrations for apex curbs, gear shifts,
 * race countdown lights, and guardrail/car collisions.
 */
class HapticFeedbackManager(context: Context) {

    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Throwable) {
        null
    }

    @Volatile var enabled: Boolean = true

    private var lastCurbPulseMs: Long = 0L
    private var lastShiftPulseMs: Long = 0L
    private var lastImpactPulseMs: Long = 0L

    fun pulseGearShift() {
        if (!enabled) return
        val now = System.currentTimeMillis()
        if (now - lastShiftPulseMs < 110L) return
        lastShiftPulseMs = now
        vibrateOneShot(durationMs = 18L, amplitude = 95)
    }

    fun pulseCurbRumble(speedNorm: Float) {
        if (!enabled) return
        val now = System.currentTimeMillis()
        val minInterval = (115L - (speedNorm.coerceIn(0f, 1f) * 45L)).toLong()
        if (now - lastCurbPulseMs < minInterval) return
        lastCurbPulseMs = now
        val amp = (55 + (speedNorm.coerceIn(0f, 1f) * 75f)).toInt().coerceIn(45, 145)
        vibrateOneShot(durationMs = 22L, amplitude = amp)
    }

    fun pulseCollision(intensity: Float) {
        if (!enabled) return
        val now = System.currentTimeMillis()
        if (now - lastImpactPulseMs < 130L) return
        lastImpactPulseMs = now
        val clamped = intensity.coerceIn(0.1f, 1f)
        val duration = (32L + (clamped * 78f).toLong()).coerceIn(32L, 115L)
        val amp = (110 + (clamped * 145f).toInt()).coerceIn(100, 255)
        vibrateOneShot(durationMs = duration, amplitude = amp)
    }

    fun pulseCountdown(isGo: Boolean) {
        if (!enabled) return
        if (isGo) {
            vibrateOneShot(durationMs = 65L, amplitude = 210)
        } else {
            vibrateOneShot(durationMs = 24L, amplitude = 115)
        }
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        val vib = vibrator ?: return
        try {
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (vib.hasAmplitudeControl()) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        } catch (_: Throwable) {
            // Ignore devices where vibrator hardware is unavailable
        }
    }
}
