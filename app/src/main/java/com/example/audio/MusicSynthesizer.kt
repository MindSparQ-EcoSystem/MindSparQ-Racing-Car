package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.MusicTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time procedural synthwave & outrun racing soundtrack synthesizer.
 *
 * Generates 3 full musical arrangements (kick drum, snare, hi-hat, driving analog bass,
 * warm pad chords, and soaring melodic arpeggios/leads) on a dedicated background audio
 * thread with zero external audio assets or network dependencies. Dynamically adapts its
 * energy between chill Menu/Garage cruising and high-energy alpine racing.
 */
class MusicSynthesizer {

    private companion object {
        const val SAMPLE_RATE = 22050
        const val BUFFER_SAMPLES = 1024
        const val TWO_PI = 2.0 * PI
    }

    @Volatile private var running = false
    @Volatile private var appInForeground = true
    @Volatile private var enabled = true
    @Volatile private var volume = 0.62f
    @Volatile private var masterVolume = 0.78f
    @Volatile private var track: MusicTrack = MusicTrack.ALPINE_SYNTHWAVE
    @Volatile private var racingIntensity = 0.45f // 0.45 menu/garage -> 1.0 full driving energy
    @Volatile private var speedBoost = 0f         // 0..1 slight intensity lift at high speed

    private var audioThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    fun start() {
        if (running) return
        running = true
        audioThread = thread(name = "MindSparQ-MusicSynth", isDaemon = true) {
            runMusicLoop()
        }
    }

    fun stop() {
        running = false
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        } catch (_: Throwable) {
            // Safe shutdown
        }
        audioTrack = null
        audioThread = null
    }

    fun setAppForeground(inForeground: Boolean) {
        appInForeground = inForeground
    }

    fun updateSettings(
        musicEnabled: Boolean,
        musicVol: Float,
        globalMasterVol: Float,
        selectedTrack: MusicTrack
    ) {
        enabled = musicEnabled
        volume = musicVol.coerceIn(0f, 1f)
        masterVolume = globalMasterVol.coerceIn(0f, 1f)
        track = selectedTrack
    }

    fun updateDrivingState(isDriving: Boolean, speedKmh: Float, paused: Boolean) {
        racingIntensity = when {
            paused -> 0.30f
            isDriving -> 1.0f
            else -> 0.52f
        }
        speedBoost = if (isDriving && !paused) (speedKmh / 240f).coerceIn(0f, 1f) else 0f
    }

    private fun midiToHz(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

    private fun runMusicLoop() {
        // Brief startup yield so first UI/GL frames never compete with audio track creation
        try {
            Thread.sleep(240L)
        } catch (_: InterruptedException) {
            return
        }

        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(BUFFER_SAMPLES * 4)

        val player = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            return
        }

        audioTrack = player
        val pcm = ShortArray(BUFFER_SAMPLES)
        val rng = Random(2026)

        // Musical scales & chord progressions per track (4 bars x 16 sixteenth-steps = 64 steps per loop)
        // Track 0: Alpine Synthwave (Am - F - C - G, 124 BPM)
        val t0Bass = intArrayOf(45, 45, 45, 45, 41, 41, 41, 41, 48, 48, 48, 48, 43, 43, 43, 43)
        val t0Arp = intArrayOf(
            57, 60, 64, 69, 64, 60, 57, 64,
            53, 57, 60, 65, 60, 57, 53, 60,
            60, 64, 67, 72, 67, 64, 60, 67,
            55, 59, 62, 67, 62, 59, 55, 62
        )
        val t0Lead = intArrayOf(
            72, 0, 76, 0, 79, 0, 76, 74,
            72, 0, 69, 0, 72, 0, 0, 0,
            76, 0, 79, 0, 81, 0, 79, 76,
            74, 0, 71, 0, 74, 0, 76, 0
        )

        // Track 1: Sunset Outrun (Dm - Bb - C - Am, 118 BPM)
        val t1Bass = intArrayOf(38, 38, 38, 38, 46, 46, 46, 46, 48, 48, 48, 48, 45, 45, 45, 45)
        val t1Arp = intArrayOf(
            50, 53, 57, 62, 57, 53, 50, 57,
            58, 62, 65, 70, 65, 62, 58, 65,
            60, 64, 67, 72, 67, 64, 60, 67,
            57, 60, 64, 69, 64, 60, 57, 64
        )
        val t1Lead = intArrayOf(
            69, 0, 74, 0, 77, 0, 76, 74,
            70, 0, 74, 0, 77, 0, 0, 0,
            72, 0, 76, 0, 79, 0, 76, 72,
            76, 0, 74, 0, 72, 0, 69, 0
        )

        // Track 2: Midnight Drift (Em - C - D - B, 132 BPM)
        val t2Bass = intArrayOf(40, 40, 40, 40, 48, 48, 48, 48, 50, 50, 50, 50, 47, 47, 47, 47)
        val t2Arp = intArrayOf(
            52, 55, 59, 64, 59, 55, 52, 59,
            60, 64, 67, 72, 67, 64, 60, 67,
            62, 66, 69, 74, 69, 66, 62, 69,
            59, 63, 66, 71, 66, 63, 59, 66
        )
        val t2Lead = intArrayOf(
            76, 76, 0, 79, 83, 0, 79, 76,
            79, 0, 76, 72, 76, 0, 0, 0,
            78, 78, 0, 81, 86, 0, 81, 78,
            83, 0, 79, 78, 76, 0, 74, 0
        )

        var bassPhase = 0.0
        var arpPhase = 0.0
        var leadPhase = 0.0
        var padPhase1 = 0.0
        var padPhase2 = 0.0
        var stepTime = 0.0
        var stepIndex = 0
        var kickTime = 1.0
        var snareTime = 1.0
        var hatTime = 1.0
        var arpEnvTime = 1.0
        var leadEnvTime = 1.0
        var bassEnvTime = 1.0
        var currentBassHz = midiToHz(45)
        var currentArpHz = midiToHz(57)
        var currentLeadHz = midiToHz(72)
        var currentPad1Hz = midiToHz(57)
        var currentPad2Hz = midiToHz(64)
        var leadActive = false
        var lpState = 0.0
        var isPlaying = false

        val dt = 1.0 / SAMPLE_RATE

        while (running) {
            val shouldPlay = appInForeground && enabled && volume > 0.01f && masterVolume > 0.01f
            if (!shouldPlay) {
                if (isPlaying) {
                    try {
                        player.pause()
                        player.flush()
                    } catch (_: Throwable) {
                        // Ignore state race
                    }
                    isPlaying = false
                }
                try {
                    Thread.sleep(60L)
                } catch (_: InterruptedException) {
                    break
                }
                continue
            }

            if (!isPlaying) {
                try {
                    player.play()
                    isPlaying = true
                } catch (_: Throwable) {
                    break
                }
            }

            val curTrack = track
            val bpm = when (curTrack) {
                MusicTrack.ALPINE_SYNTHWAVE -> 124.0
                MusicTrack.SUNSET_OUTRUN -> 118.0
                MusicTrack.MIDNIGHT_DRIFT -> 132.0
            }
            val stepDur = 60.0 / (bpm * 4.0) // 16th note duration in seconds

            val bassSeq = when (curTrack) {
                MusicTrack.ALPINE_SYNTHWAVE -> t0Bass
                MusicTrack.SUNSET_OUTRUN -> t1Bass
                MusicTrack.MIDNIGHT_DRIFT -> t2Bass
            }
            val arpSeq = when (curTrack) {
                MusicTrack.ALPINE_SYNTHWAVE -> t0Arp
                MusicTrack.SUNSET_OUTRUN -> t1Arp
                MusicTrack.MIDNIGHT_DRIFT -> t2Arp
            }
            val leadSeq = when (curTrack) {
                MusicTrack.ALPINE_SYNTHWAVE -> t0Lead
                MusicTrack.SUNSET_OUTRUN -> t1Lead
                MusicTrack.MIDNIGHT_DRIFT -> t2Lead
            }

            val energy = racingIntensity.toDouble()
            val boost = speedBoost.toDouble()
            val outGain = (volume * masterVolume * 0.44f).toDouble()

            for (i in 0 until BUFFER_SAMPLES) {
                stepTime += dt
                if (stepTime >= stepDur) {
                    stepTime -= stepDur
                    stepIndex = (stepIndex + 1) % 64
                    val barStep = stepIndex % 16
                    val chordIdx = stepIndex / 4 // 0..15

                    // Kick on every quarter note (steps 0, 4, 8, 12)
                    if (barStep % 4 == 0) kickTime = 0.0
                    // Snare on beats 2 & 4 (steps 4, 12)
                    if (barStep == 4 || barStep == 12) snareTime = 0.0
                    // Crisp 8th / 16th hi-hat
                    if (barStep % 2 == 1 || (energy > 0.7 && barStep % 2 == 0)) hatTime = 0.0

                    // Driving 16th-note octave synth bass
                    val bassMidi = bassSeq[chordIdx] + if (stepIndex % 2 == 1) 12 else 0
                    currentBassHz = midiToHz(bassMidi)
                    bassEnvTime = 0.0

                    // Sparkling 8th-note synthwave arpeggio
                    if (stepIndex % 2 == 0) {
                        val arpNote = arpSeq[(stepIndex / 2) % arpSeq.size]
                        currentArpHz = midiToHz(arpNote)
                        arpEnvTime = 0.0

                        // Warm sustaining chord pad root & fifth
                        val padRoot = bassSeq[chordIdx] + 12
                        currentPad1Hz = midiToHz(padRoot)
                        currentPad2Hz = midiToHz(padRoot + 7)

                        // Melodic lead phrase
                        val leadNote = leadSeq[(stepIndex / 2) % leadSeq.size]
                        if (leadNote > 0) {
                            currentLeadHz = midiToHz(leadNote)
                            leadEnvTime = 0.0
                            leadActive = true
                        }
                    }
                }

                kickTime += dt
                snareTime += dt
                hatTime += dt
                bassEnvTime += dt
                arpEnvTime += dt
                leadEnvTime += dt

                // 1. Punchy 808/Synthwave Kick Drum
                var kick = 0.0
                if (kickTime < 0.16) {
                    val kickFreq = 46.0 + 118.0 * exp(-kickTime * 34.0)
                    val kickEnv = exp(-kickTime * 19.0)
                    kick = sin(TWO_PI * kickFreq * kickTime) * kickEnv * (0.48 + 0.34 * energy)
                }

                // 2. Crisp Filtered Noise Snare
                var snare = 0.0
                if (snareTime < 0.14 && energy > 0.4) {
                    val snareEnv = exp(-snareTime * 24.0)
                    val noise = (rng.nextDouble() * 2.0 - 1.0)
                    val body = sin(TWO_PI * 195.0 * snareTime) * exp(-snareTime * 38.0)
                    snare = (noise * 0.42 + body * 0.35) * snareEnv * (0.30 * energy)
                }

                // 3. Shimmering Hi-Hat
                var hat = 0.0
                if (hatTime < 0.045) {
                    val hatEnv = exp(-hatTime * 85.0)
                    hat = (rng.nextDouble() * 2.0 - 1.0) * hatEnv * (0.10 + 0.10 * energy)
                }

                // 4. Rolling Analog Sawtooth Bass (soft-filtered)
                bassPhase = (bassPhase + currentBassHz * dt) % 1.0
                val rawBass = (2.0 * bassPhase - 1.0) * 0.65 + sin(TWO_PI * bassPhase) * 0.55
                val bassEnv = exp(-bassEnvTime * 9.5)
                val bass = rawBass * bassEnv * (0.32 + 0.18 * energy)

                // 5. Sparkling Arpeggio Pluck
                arpPhase = (arpPhase + currentArpHz * dt) % 1.0
                val triArp = 1.0 - 4.0 * kotlin.math.abs(arpPhase - 0.5)
                val arpEnv = exp(-arpEnvTime * 8.0)
                val arp = (triArp * 0.65 + sin(TWO_PI * arpPhase) * 0.35) * arpEnv * (0.20 + 0.12 * boost)

                // 6. Warm Stereo-feel Pad Chords
                padPhase1 = (padPhase1 + currentPad1Hz * dt) % 1.0
                padPhase2 = (padPhase2 + currentPad2Hz * dt) % 1.0
                val pad = (sin(TWO_PI * padPhase1) + sin(TWO_PI * padPhase2) * 0.7) * 0.11

                // 7. Soaring Retro Lead Melody (prominent when driving, subtle on menu)
                var lead = 0.0
                if (leadActive && leadEnvTime < 0.45) {
                    leadPhase = (leadPhase + currentLeadHz * dt) % 1.0
                    val leadWave = sin(TWO_PI * leadPhase) * 0.65 + (if (leadPhase < 0.42) 0.35 else -0.35)
                    val leadEnv = (1.0 - exp(-leadEnvTime * 55.0)) * exp(-leadEnvTime * 4.5)
                    lead = leadWave * leadEnv * (0.12 + 0.14 * energy + 0.06 * boost)
                }

                // Warm analog low-pass polish on synth bus + punchy drum mix
                val synthBus = bass + arp + pad + lead
                lpState += (synthBus - lpState) * (0.28 + 0.24 * energy)
                val mixed = (kick + snare + hat + lpState * 1.15) * outGain

                // Soft limiter to prevent digital clipping
                val softClipped = (mixed / (1.0 + kotlin.math.abs(mixed) * 0.45)).coerceIn(-0.96, 0.96)
                pcm[i] = (softClipped * Short.MAX_VALUE).toInt().toShort()
            }

            try {
                player.write(pcm, 0, pcm.size)
            } catch (_: Throwable) {
                break
            }
        }
    }
}
