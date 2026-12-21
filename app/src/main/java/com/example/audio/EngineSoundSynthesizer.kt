package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.VehicleBodyStyle
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time procedural motorsport audio synthesizer using Android AudioTrack.
 * Generates multi-harmonic engine tone matched to vehicle engine architecture (S6 inline-6,
 * V10 high-revving scream, Classic throaty boxer), tire screech during slip/drift,
 * speed-proportional aerodynamic wind rush, rain patter, collision impact thumps,
 * gear-shift exhaust burbles, and FIA-style 3-2-1-GO countdown tones.
 */
class EngineSoundSynthesizer {
    @Volatile private var running = false
    @Volatile private var muted = false
    @Volatile private var active = false
    @Volatile private var masterVolume = 0.72f

    @Volatile private var rpm = 950f
    @Volatile private var maxRpm = 7800f
    @Volatile private var throttle = 0f
    @Volatile private var speedKmh = 0f
    @Volatile private var slipRatio = 0f
    @Volatile private var basePitchHz = 62f
    @Volatile private var bodyStyle = VehicleBodyStyle.COUPE_S6
    @Volatile private var raining = false
    @Volatile private var inTunnel = false
    @Volatile private var impactEnergy = 0f
    @Volatile private var shiftPopEnergy = 0f

    // Countdown tone trigger state
    @Volatile private var beepRemainingSamples = 0
    @Volatile private var beepFreqHz = 520.0
    @Volatile private var beepIsGo = false

    private var workerThread: Thread? = null

    fun start() {
        if (running) return
        running = true
        workerThread = Thread({ audioLoop() }, "MindSparQAudioSynth").apply {
            priority = Thread.NORM_PRIORITY + 1
            start()
        }
    }

    fun updateParameters(
        rpm: Float,
        maxRpm: Float,
        throttle: Float,
        speedKmh: Float,
        slipRatio: Float,
        basePitchHz: Float,
        bodyStyle: VehicleBodyStyle,
        raining: Boolean,
        inTunnel: Boolean,
        active: Boolean,
        muted: Boolean,
        masterVolume: Float
    ) {
        this.rpm = rpm
        this.maxRpm = maxRpm
        this.throttle = throttle
        this.speedKmh = speedKmh
        this.slipRatio = slipRatio
        this.basePitchHz = basePitchHz
        this.bodyStyle = bodyStyle
        this.raining = raining
        this.inTunnel = inTunnel
        this.active = active
        this.muted = muted
        this.masterVolume = masterVolume
    }

    fun triggerCollision(intensity: Float) {
        impactEnergy = maxOf(impactEnergy, intensity.coerceIn(0f, 1f))
    }

    fun triggerGearShiftPop() {
        shiftPopEnergy = 0.85f
    }

    fun triggerCountdownTone(isGo: Boolean) {
        beepIsGo = isGo
        beepFreqHz = if (isGo) 980.0 else 520.0
        beepRemainingSamples = if (isGo) 9200 else 3600 // ~0.42s for GO, ~0.16s for 3-2-1
    }

    fun stop() {
        running = false
        try {
            workerThread?.join(250)
        } catch (_: InterruptedException) {
        }
        workerThread = null
    }

    private fun audioLoop() {
        val sampleRate = 22050
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            running = false
            return
        }

        val chunkSamples = 512
        val pcm = ShortArray(chunkSamples)
        var phase1 = 0.0
        var phase2 = 0.0
        var phase3 = 0.0
        var screechPhase = 0.0
        var lowPassWind = 0.0
        var impactPhase = 0.0
        var shiftPhase = 0.0
        var beepPhase = 0.0
        var smoothRpm = 950.0
        val rng = Random(42)

        var playing = false
        try {
            while (running) {
                if (!active || muted || masterVolume <= 0.01f) {
                    if (playing) {
                        try {
                            track.pause()
                            track.flush()
                        } catch (_: Throwable) {
                        }
                        playing = false
                    }
                    Thread.sleep(40)
                    continue
                }
                if (!playing) {
                    track.play()
                    playing = true
                }

                val targetRpm = rpm.toDouble()
                val rpmRatio = (smoothRpm / maxRpm.toDouble()).coerceIn(0.08, 1.0)
                val load = throttle.toDouble().coerceIn(0.0, 1.0)
                val slip = slipRatio.toDouble().coerceIn(0.0, 1.2)
                val windGain = ((speedKmh / 240.0).coerceIn(0.0, 1.0)) * 0.14
                val rainGain = if (raining) 0.075 else 0.0
                val tunnelBoost = if (inTunnel) 1.22 else 1.0
                val gain = masterVolume.toDouble() * 0.36 * tunnelBoost

                val (h2Mult, h3Mult, grit) = when (bodyStyle) {
                    VehicleBodyStyle.COUPE_S6 -> Triple(1.5, 3.0, 0.24)
                    VehicleBodyStyle.SUPERCAR_V10 -> Triple(2.5, 5.0, 0.34)
                    VehicleBodyStyle.CLASSIC_GT -> Triple(2.0, 1.33, 0.42)
                }

                var localImpact = impactEnergy.toDouble()
                var localShift = shiftPopEnergy.toDouble()
                var localBeepRem = beepRemainingSamples
                val localBeepFreq = beepFreqHz
                val localBeepGo = beepIsGo

                for (i in 0 until chunkSamples) {
                    smoothRpm += (targetRpm - smoothRpm) * 0.0025
                    val fundHz = (basePitchHz * (0.48 + 3.4 * (smoothRpm / maxRpm.toDouble()))).coerceIn(32.0, 520.0)
                    val dt = 1.0 / sampleRate

                    phase1 += 2.0 * PI * fundHz * dt
                    phase2 += 2.0 * PI * fundHz * h2Mult * dt
                    phase3 += 2.0 * PI * fundHz * h3Mult * dt
                    if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                    if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI
                    if (phase3 > 2.0 * PI) phase3 -= 2.0 * PI

                    // Rich harmonic engine waveform (fades to silence if engine stalls at 100% damage)
                    val engineRunningGain = ((smoothRpm - 120.0) / 380.0).coerceIn(0.0, 1.0)
                    val s1 = sin(phase1)
                    val s2 = sin(phase2) * (0.45 + 0.35 * load)
                    val s3 = sin(phase3) * (0.20 + 0.40 * rpmRatio * load)
                    val rawEngine = (s1 + s2 + s3) * (0.42 + 0.52 * load) * engineRunningGain
                    val engineSample = rawEngine - grit * rawEngine * rawEngine * rawEngine * 0.25

                    // Tire screech during lateral slip / handbrake drift
                    var screechSample = 0.0
                    if (slip > 0.22 && speedKmh > 18f) {
                        val screechHz = 760.0 + 340.0 * sin(screechPhase * 0.02)
                        screechPhase += 2.0 * PI * screechHz * dt
                        if (screechPhase > 2.0 * PI) screechPhase -= 2.0 * PI
                        val noise = rng.nextDouble(-1.0, 1.0)
                        screechSample = (sin(screechPhase) * 0.65 + noise * 0.35) * ((slip - 0.22) * 0.45)
                    }

                    // Aerodynamic wind & rain filtered noise
                    val white = rng.nextDouble(-1.0, 1.0)
                    lowPassWind += (white - lowPassWind) * 0.12
                    val envSample = lowPassWind * windGain + white * rainGain

                    // Collision low-frequency thud
                    var impactSample = 0.0
                    if (localImpact > 0.01) {
                        impactPhase += 2.0 * PI * 92.0 * dt
                        impactSample = (sin(impactPhase) * 0.7 + white * 0.3) * localImpact * 1.4
                        localImpact *= 0.9965
                    }

                    // Exhaust gear-shift pop / crackle
                    var shiftSample = 0.0
                    if (localShift > 0.01) {
                        shiftPhase += 2.0 * PI * 145.0 * dt
                        shiftSample = (sin(shiftPhase) * 0.55 + white * 0.45) * localShift * 0.45
                        localShift *= 0.9945
                    }

                    // FIA-style 3-2-1-GO starting gantry beep
                    var beepSample = 0.0
                    if (localBeepRem > 0) {
                        beepPhase += 2.0 * PI * localBeepFreq * dt
                        if (beepPhase > 2.0 * PI) beepPhase -= 2.0 * PI
                        val env = (localBeepRem / 800.0).coerceIn(0.0, 1.0)
                        val tone = if (localBeepGo) {
                            sin(beepPhase) * 0.72 + sin(beepPhase * 1.5) * 0.28
                        } else {
                            sin(beepPhase) * 0.85 + sin(beepPhase * 2.0) * 0.15
                        }
                        beepSample = tone * env * 0.75
                        localBeepRem--
                    }

                    val mixed = (engineSample + screechSample + envSample + impactSample + shiftSample) * gain +
                        beepSample * masterVolume.toDouble() * 0.32
                    val clipped = mixed.coerceIn(-0.98, 0.98)
                    pcm[i] = (clipped * Short.MAX_VALUE).toInt().toShort()
                }
                impactEnergy = localImpact.toFloat()
                shiftPopEnergy = localShift.toFloat()
                beepRemainingSamples = localBeepRem
                track.write(pcm, 0, pcm.size)
            }
        } catch (_: Throwable) {
        } finally {
            try {
                track.stop()
                track.release()
            } catch (_: Throwable) {
            }
        }
    }
}
