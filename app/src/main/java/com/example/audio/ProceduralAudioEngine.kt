package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import com.example.data.SongTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Real-time procedural stereo PCM EDM / Phonk / Oriental / Synthwave / Techno synthesizer.
 * Renders Kick, Snare, Hi-Hat, Sub-Bass, Lead Melody, Arpeggio, Build-Up Risers, Beat Drops,
 * and seamless Endless DJ Mix crossfades directly to Android AudioTrack with zero external files.
 */
class ProceduralAudioEngine {

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val TWO_PI = 2.0 * PI
        private const val BUFFER_FRAMES = 512
        private const val STEPS_PER_CYCLE = 128 // 32 beats (8 bars) per build-up -> drop cycle
        private const val STEPS_PER_MIX_TRACK = 256 // 64 beats before DJ crossfade
    }

    // Telemetry exposed lock-free to the 60 FPS game loop & 3D visualizer
    @Volatile var currentBeatPosition: Double = 0.0
        private set
    @Volatile var bassEnergy: Float = 0f
        private set
    @Volatile var midEnergy: Float = 0f
        private set
    @Volatile var isDropPhase: Boolean = false
        private set
    @Volatile var isBuildUpPhase: Boolean = false
        private set
    @Volatile var activeTrack: SongTrack = SongTrack.CYBER_PHONK
        private set
    @Volatile var effectiveBpm: Double = 130.0
        private set
    @Volatile var beatDropCounter: Int = 0
        private set
    @Volatile var mixCycleCount: Int = 0
        private set

    @Volatile private var isRunning = false
    @Volatile private var isPaused = false
    @Volatile private var isMuted = false
    @Volatile private var selectedTrack: SongTrack = SongTrack.ENDLESS_MEGA_MIX
    @Volatile private var difficultySpeedMult: Double = 1.0

    // One-shot sparkling chime triggered on PERFECT hits
    @Volatile private var pendingChimeFreq: Double = 0.0

    private var audioThread: Thread? = null

    fun start(track: SongTrack, speedMultiplier: Float, muted: Boolean) {
        stop()
        selectedTrack = track
        difficultySpeedMult = speedMultiplier.toDouble().coerceIn(0.8, 1.4)
        isMuted = muted
        isPaused = false
        isRunning = true
        currentBeatPosition = 0.0
        beatDropCounter = 0
        mixCycleCount = 0
        activeTrack = if (track.isEndlessMix) SongTrack.mixSequence.first() else track
        effectiveBpm = activeTrack.bpm * difficultySpeedMult

        audioThread = Thread(::runSynthLoop, "NeonPulseAudioSynth").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun setPaused(paused: Boolean) {
        isPaused = paused
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
    }

    fun triggerPerfectChime(combo: Int) {
        // Pentatonic ascending sparkle based on combo
        val pentatonic = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1174.66, 1318.51)
        pendingChimeFreq = pentatonic[combo.coerceAtLeast(0) % pentatonic.size]
    }

    fun stop() {
        isRunning = false
        audioThread?.let { thread ->
            try {
                thread.join(250)
            } catch (_: InterruptedException) {
                // Ignore
            }
        }
        audioThread = null
        bassEnergy = 0f
        midEnergy = 0f
        isDropPhase = false
        isBuildUpPhase = false
    }

    private fun runSynthLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)

        val minBufBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(BUFFER_FRAMES * 4)

        val audioTrack = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBufBytes * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Exception) {
            return
        }

        val pcmBuffer = ShortArray(BUFFER_FRAMES * 2)
        val rng = Random(42)

        // Voice states
        var kickTime = 10.0
        var snareTime = 10.0
        var hiHatTime = 10.0
        var hiHatIsOpen = false
        var subPhase = 0.0
        var subFreq = 55.0
        var subEnv = 0.0
        var leadPhase1 = 0.0
        var leadPhase2 = 0.0
        var leadFreq = 220.0
        var leadEnv = 0.0
        var arpPhase = 0.0
        var arpFreq = 440.0
        var arpEnv = 0.0
        var riserPhase = 0.0
        var dropImpactTime = 10.0
        var chimePhase = 0.0
        var chimeFreq = 880.0
        var chimeEnv = 0.0

        var beatPos = 0.0
        var lastStepIndex = -1L
        var mixTrackIndex = 0
        var mixSpeedBoost = 1.0
        var smoothedBass = 0f
        var smoothedMid = 0f

        var currentPattern = TrackPatterns.forTrack(activeTrack)

        try {
            audioTrack.play()

            while (isRunning) {
                if (isPaused) {
                    pcmBuffer.fill(0)
                    audioTrack.write(pcmBuffer, 0, pcmBuffer.size)
                    bassEnergy *= 0.85f
                    midEnergy *= 0.85f
                    Thread.sleep(12)
                    continue
                }

                // Trigger chime if requested by game thread
                val reqChime = pendingChimeFreq
                if (reqChime > 0.0) {
                    chimeFreq = reqChime
                    chimeEnv = 0.42
                    chimePhase = 0.0
                    pendingChimeFreq = 0.0
                }

                val currentBpm = activeTrack.bpm * difficultySpeedMult * mixSpeedBoost
                effectiveBpm = currentBpm
                val beatsPerSample = (currentBpm / 60.0) / SAMPLE_RATE
                val dt = 1.0 / SAMPLE_RATE

                var blockBassPeak = 0f
                var blockMidPeak = 0f

                for (i in 0 until BUFFER_FRAMES) {
                    beatPos += beatsPerSample
                    val stepIndex = (beatPos * 4.0).toLong()

                    // Crossfade envelope for Endless Mega Mix
                    var crossfadeGain = 1.0
                    if (selectedTrack.isEndlessMix) {
                        val stepInMix = (stepIndex % STEPS_PER_MIX_TRACK).toInt()
                        if (stepInMix >= STEPS_PER_MIX_TRACK - 16) {
                            val fadeOutT = (stepInMix - (STEPS_PER_MIX_TRACK - 16)) / 16.0
                            crossfadeGain = (1.0 - fadeOutT * 0.55).coerceIn(0.45, 1.0)
                        } else if (stepInMix < 8 && stepIndex >= STEPS_PER_MIX_TRACK) {
                            val fadeInT = stepInMix / 8.0
                            crossfadeGain = (0.45 + fadeInT * 0.55).coerceIn(0.45, 1.0)
                        }
                    }

                    if (stepIndex != lastStepIndex) {
                        lastStepIndex = stepIndex

                        // Handle Endless Mega Mix track rotation every 64 beats
                        if (selectedTrack.isEndlessMix && stepIndex > 0 && stepIndex % STEPS_PER_MIX_TRACK == 0L) {
                            mixTrackIndex = (mixTrackIndex + 1) % SongTrack.mixSequence.size
                            if (mixTrackIndex == 0) {
                                mixCycleCount++
                            }
                            mixSpeedBoost = (1.0 + (stepIndex / STEPS_PER_MIX_TRACK) * 0.025).coerceAtMost(1.26)
                            activeTrack = SongTrack.mixSequence[mixTrackIndex]
                            currentPattern = TrackPatterns.forTrack(activeTrack)
                        }

                        val stepInCycle = (stepIndex % STEPS_PER_CYCLE).toInt()
                        val stepInBar = stepInCycle % 16
                        val barInCycle = stepInCycle / 16
                        val inBuildUp = barInCycle >= 6
                        val inDrop = barInCycle in 0..3 && stepIndex >= 16

                        isBuildUpPhase = inBuildUp
                        isDropPhase = inDrop

                        // Trigger Beat Drop impact & event on bar 0 after every build-up
                        if (stepInCycle == 0 && stepIndex > 0) {
                            dropImpactTime = 0.0
                            beatDropCounter++
                        }

                        // Kick trigger
                        val kickHit = if (inBuildUp) {
                            (barInCycle == 6 && stepInBar % 4 == 0) ||
                                (barInCycle == 7 && stepInBar < 12 && stepInBar % 2 == 0)
                        } else {
                            currentPattern.kick[stepInBar]
                        }
                        if (kickHit) kickTime = 0.0

                        // Snare / build-up roll trigger
                        val snareHit = if (inBuildUp) {
                            (barInCycle == 6 && stepInBar % 4 == 2) ||
                                (barInCycle == 7 && (stepInBar % 2 == 0 || stepInBar >= 10))
                        } else {
                            currentPattern.snare[stepInBar]
                        }
                        if (snareHit) snareTime = 0.0

                        // Hi-Hat trigger
                        val hatType = currentPattern.hiHat[stepInBar]
                        if (hatType > 0 && !inBuildUp) {
                            hiHatTime = 0.0
                            hiHatIsOpen = hatType == 2
                        }

                        // Sub-Bass note trigger
                        val bassMidi = currentPattern.bassNotes[stepInCycle % currentPattern.bassNotes.size]
                        if (bassMidi > 0 && !(barInCycle == 7 && stepInBar >= 12)) {
                            subFreq = midiToFreq(bassMidi)
                            subEnv = if (inDrop) 1.0 else 0.85
                        }

                        // Lead Melody trigger
                        val leadMidi = currentPattern.leadNotes[stepInCycle % currentPattern.leadNotes.size]
                        if (leadMidi > 0) {
                            leadFreq = midiToFreq(leadMidi)
                            leadEnv = if (inDrop) 1.0 else 0.78
                        }

                        // Arpeggio sparkle trigger
                        val arpMidi = currentPattern.arpNotes[stepInCycle % currentPattern.arpNotes.size]
                        if (arpMidi > 0) {
                            arpFreq = midiToFreq(arpMidi)
                            arpEnv = 0.65
                        }
                    }

                    // --- Synthesize Voices ---
                    // 1. Kick (pitch-swept punchy sine + transient click)
                    var kickSample = 0.0
                    if (kickTime < 0.28) {
                        val freq = 42.0 + 135.0 * exp(-kickTime * 34.0)
                        val env = exp(-kickTime * 11.5)
                        val click = exp(-kickTime * 180.0) * 0.35
                        kickSample = tanh((sin(TWO_PI * freq * kickTime) + click) * 1.65) * env * 0.72
                        kickTime += dt
                    }

                    // 2. Snare / Clap
                    var snareSample = 0.0
                    if (snareTime < 0.22) {
                        val noise = (rng.nextDouble() * 2.0 - 1.0) * exp(-snareTime * 22.0)
                        val tone = sin(TWO_PI * 195.0 * snareTime) * exp(-snareTime * 32.0)
                        snareSample = (noise * 0.55 + tone * 0.45) * 0.42
                        snareTime += dt
                    }

                    // 3. Hi-Hat
                    var hatSample = 0.0
                    val maxHat = if (hiHatIsOpen) 0.16 else 0.055
                    if (hiHatTime < maxHat) {
                        val decay = if (hiHatIsOpen) 16.0 else 65.0
                        val metallic = sin(TWO_PI * 7400.0 * hiHatTime) * 0.3 + (rng.nextDouble() * 2.0 - 1.0) * 0.7
                        hatSample = metallic * exp(-hiHatTime * decay) * 0.16
                        hiHatTime += dt
                    }

                    // 4. Sub-Bass (sidechained to kick)
                    val sidechain = if (kickTime < 0.12) (kickTime / 0.12).coerceIn(0.25, 1.0) else 1.0
                    subPhase = (subPhase + subFreq * dt) % 1.0
                    val subWave = sin(TWO_PI * subPhase) * 0.8 + sin(TWO_PI * subPhase * 2.0) * 0.25
                    val subDrive = if (activeTrack == SongTrack.CYBER_PHONK || activeTrack == SongTrack.HYPER_BASS) 1.8 else 1.25
                    val subSample = tanh(subWave * subDrive) * subEnv * sidechain * 0.36
                    subEnv *= 0.99985

                    // 5. Track-Specific Lead Melody (with stereo width!)
                    leadPhase1 = (leadPhase1 + leadFreq * dt) % 1.0
                    leadPhase2 = (leadPhase2 + (leadFreq * 1.007) * dt) % 1.0
                    val leadRawL: Double
                    val leadRawR: Double
                    when (activeTrack) {
                        SongTrack.CYBER_PHONK -> {
                            // Classic aggressive Phonk Cowbell FM timbre
                            val sq1 = if (leadPhase1 < 0.5) 1.0 else -1.0
                            val sq2 = if (((leadPhase2 * 1.498) % 1.0) < 0.5) 1.0 else -1.0
                            val cowbell = tanh((sq1 * 0.65 + sq2 * 0.45) * 1.6)
                            leadRawL = cowbell
                            leadRawR = cowbell * 0.92
                        }
                        SongTrack.ORIENTAL_ELECTRO -> {
                            // Plucked Oriental Hijaz lead with warm vibrato
                            val vib = sin(TWO_PI * 5.8 * beatPos) * 0.008
                            val saw1 = (2.0 * ((leadPhase1 + vib) % 1.0) - 1.0)
                            val tri = 1.0 - 4.0 * kotlin.math.abs(leadPhase2 - 0.5)
                            leadRawL = (saw1 * 0.6 + tri * 0.4)
                            leadRawR = (tri * 0.6 + saw1 * 0.4)
                        }
                        SongTrack.NEON_SUNSET -> {
                            // Lush detuned Synthwave supersaw
                            val sawL = 2.0 * leadPhase1 - 1.0
                            val sawR = 2.0 * leadPhase2 - 1.0
                            leadRawL = sawL * 0.7 + sawR * 0.3
                            leadRawR = sawR * 0.7 + sawL * 0.3
                        }
                        SongTrack.HYPER_BASS -> {
                            // Aggressive screech/stab square-saw hybrid
                            val sq = if (leadPhase1 < 0.35) 1.0 else -1.0
                            val saw = 2.0 * leadPhase2 - 1.0
                            leadRawL = tanh((sq * 0.6 + saw * 0.5) * 1.5)
                            leadRawR = tanh((saw * 0.6 + sq * 0.5) * 1.5)
                        }
                        else -> {
                            // Midnight Techno acid resonant saw
                            val res = sin(TWO_PI * leadPhase1 * 3.0) * 0.45
                            val saw = 2.0 * leadPhase1 - 1.0
                            leadRawL = tanh((saw + res) * 1.3)
                            leadRawR = tanh((2.0 * leadPhase2 - 1.0 - res) * 1.3)
                        }
                    }
                    val leadSampleL = leadRawL * leadEnv * 0.24
                    val leadSampleR = leadRawR * leadEnv * 0.24
                    leadEnv *= if (activeTrack == SongTrack.CYBER_PHONK) 0.9993 else 0.99965

                    // 6. Sparkle Arpeggio
                    arpPhase = (arpPhase + arpFreq * dt) % 1.0
                    val arpWave = 1.0 - 4.0 * kotlin.math.abs(arpPhase - 0.5)
                    val arpSample = arpWave * arpEnv * 0.14
                    arpEnv *= 0.9992

                    // 7. Build-up Riser & Beat Drop Impact
                    var riserSample = 0.0
                    if (isBuildUpPhase) {
                        val buildProgress = ((beatPos % 32.0) - 24.0).coerceIn(0.0, 8.0) / 8.0
                        val riserFreq = 180.0 + buildProgress * buildProgress * 1200.0
                        riserPhase = (riserPhase + riserFreq * dt) % 1.0
                        riserSample = (2.0 * riserPhase - 1.0) * buildProgress * 0.22
                    }
                    var impactSample = 0.0
                    if (dropImpactTime < 0.7) {
                        val crashNoise = (rng.nextDouble() * 2.0 - 1.0) * exp(-dropImpactTime * 5.0) * 0.24
                        val subBoom = sin(TWO_PI * (65.0 * exp(-dropImpactTime * 2.2)) * dropImpactTime) * exp(-dropImpactTime * 4.5) * 0.45
                        impactSample = crashNoise + subBoom
                        dropImpactTime += dt
                    }

                    // 8. Perfect Hit Crystalline Chime
                    var chimeSample = 0.0
                    if (chimeEnv > 0.002) {
                        chimePhase = (chimePhase + chimeFreq * dt) % 1.0
                        chimeSample = (sin(TWO_PI * chimePhase) * 0.7 + sin(TWO_PI * chimePhase * 2.0) * 0.3) * chimeEnv
                        chimeEnv *= 0.9991
                    }

                    // Mix Left & Right channels with soft limiter
                    val bassSum = kickSample + subSample + impactSample * 0.6
                    val midSum = snareSample + leadSampleL + arpSample + riserSample
                    val absBass = kotlin.math.abs(bassSum).toFloat()
                    val absMid = kotlin.math.abs(midSum).toFloat()
                    if (absBass > blockBassPeak) blockBassPeak = absBass
                    if (absMid > blockMidPeak) blockMidPeak = absMid

                    val masterGain = if (isMuted) 0.0 else 0.85 * crossfadeGain
                    val outL = tanh((kickSample + snareSample + hatSample + subSample + leadSampleL + arpSample * 0.85 + riserSample + impactSample + chimeSample) * 1.15) * masterGain
                    val outR = tanh((kickSample + snareSample + hatSample + subSample + leadSampleR + arpSample * 1.15 + riserSample + impactSample + chimeSample) * 1.15) * masterGain

                    pcmBuffer[i * 2] = (outL * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    pcmBuffer[i * 2 + 1] = (outR * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }

                // Publish beat position & visualizer energy atomically
                currentBeatPosition = beatPos
                val targetBass = (blockBassPeak * 1.25f).coerceIn(0f, 1f)
                val targetMid = (blockMidPeak * 1.4f).coerceIn(0f, 1f)
                smoothedBass = if (targetBass > smoothedBass) smoothedBass * 0.3f + targetBass * 0.7f else smoothedBass * 0.82f + targetBass * 0.18f
                smoothedMid = if (targetMid > smoothedMid) smoothedMid * 0.35f + targetMid * 0.65f else smoothedMid * 0.84f + targetMid * 0.16f
                bassEnergy = smoothedBass
                midEnergy = smoothedMid

                audioTrack.write(pcmBuffer, 0, pcmBuffer.size)
            }
        } catch (_: Exception) {
            // AudioTrack released or interrupted
        } finally {
            try {
                audioTrack.stop()
                audioTrack.release()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    private fun midiToFreq(midi: Int): Double {
        return 440.0 * 2.0.pow((midi - 69) / 12.0)
    }
}

private data class SongPattern(
    val kick: BooleanArray,
    val snare: BooleanArray,
    val hiHat: IntArray, // 0 = off, 1 = closed, 2 = open
    val bassNotes: IntArray, // MIDI note or 0
    val leadNotes: IntArray, // MIDI note or 0
    val arpNotes: IntArray   // MIDI note or 0
)

private object TrackPatterns {
    fun forTrack(track: SongTrack): SongPattern = when (track) {
        SongTrack.CYBER_PHONK -> SongPattern(
            kick = booleanArrayOf(true, false, false, false, true, false, false, true, true, false, false, false, true, false, true, false),
            snare = booleanArrayOf(false, false, false, false, true, false, false, false, false, false, false, false, true, false, false, false),
            hiHat = intArrayOf(1, 1, 2, 1, 1, 1, 2, 1, 1, 1, 2, 1, 1, 2, 1, 1),
            bassNotes = intArrayOf(
                33, 0, 0, 33, 33, 0, 36, 0, 33, 0, 0, 33, 38, 0, 36, 0,
                31, 0, 0, 31, 31, 0, 34, 0, 31, 0, 33, 0, 36, 0, 34, 0
            ),
            // Dark Memphis Phonk cowbell hook
            leadNotes = intArrayOf(
                69, 0, 72, 0, 76, 0, 72, 74, 69, 0, 67, 0, 69, 0, 0, 0,
                69, 0, 72, 0, 77, 0, 76, 72, 74, 0, 72, 0, 69, 0, 64, 0
            ),
            arpNotes = intArrayOf(
                57, 0, 60, 0, 64, 0, 60, 0, 57, 0, 64, 0, 67, 0, 64, 0
            )
        )

        SongTrack.ORIENTAL_ELECTRO -> SongPattern(
            // Oriental rhythmic bounce (Maqsum-inspired 4/4 electro kick/snare)
            kick = booleanArrayOf(true, false, false, true, false, false, true, false, true, false, false, false, true, false, false, false),
            snare = booleanArrayOf(false, false, false, false, true, false, false, true, false, false, true, false, true, false, false, false),
            hiHat = intArrayOf(1, 0, 1, 1, 2, 0, 1, 1, 1, 0, 1, 1, 2, 1, 1, 0),
            bassNotes = intArrayOf(
                38, 0, 0, 38, 0, 0, 39, 0, 38, 0, 0, 38, 45, 0, 42, 0,
                38, 0, 0, 39, 0, 0, 42, 0, 43, 0, 42, 0, 39, 0, 38, 0
            ),
            // Hijaz Arabic scale: D(62), Eb(63), F#(66), G(67), A(69), Bb(70), C(72), D(74)
            leadNotes = intArrayOf(
                69, 0, 67, 66, 63, 0, 62, 0, 62, 63, 66, 0, 67, 0, 69, 0,
                74, 0, 72, 70, 69, 0, 67, 66, 63, 0, 66, 63, 62, 0, 0, 0
            ),
            arpNotes = intArrayOf(
                62, 66, 69, 74, 69, 66, 63, 62, 62, 66, 69, 70, 69, 67, 66, 63
            )
        )

        SongTrack.NEON_SUNSET -> SongPattern(
            kick = booleanArrayOf(true, false, false, false, true, false, false, false, true, false, false, false, true, false, false, false),
            snare = booleanArrayOf(false, false, false, false, true, false, false, false, false, false, false, false, true, false, false, false),
            hiHat = intArrayOf(0, 0, 2, 0, 0, 0, 2, 0, 0, 0, 2, 0, 0, 1, 2, 0),
            // Driving 8th-note Synthwave bassline (Am - F - C - G)
            bassNotes = intArrayOf(
                33, 33, 45, 33, 33, 33, 45, 33, 29, 29, 41, 29, 29, 29, 41, 29,
                36, 36, 48, 36, 36, 36, 48, 36, 31, 31, 43, 31, 31, 31, 43, 31
            ),
            leadNotes = intArrayOf(
                69, 0, 0, 72, 76, 0, 74, 0, 72, 0, 0, 69, 65, 0, 0, 0,
                72, 0, 0, 76, 79, 0, 76, 0, 74, 0, 72, 0, 71, 0, 0, 0
            ),
            arpNotes = intArrayOf(
                57, 60, 64, 69, 64, 60, 57, 60, 53, 57, 60, 65, 60, 57, 53, 57,
                60, 64, 67, 72, 67, 64, 60, 64, 55, 59, 62, 67, 62, 59, 55, 59
            )
        )

        SongTrack.HYPER_BASS -> SongPattern(
            kick = booleanArrayOf(true, false, false, false, true, false, true, false, true, false, false, false, true, false, true, false),
            snare = booleanArrayOf(false, false, false, false, true, false, false, false, false, false, false, false, true, false, false, true),
            hiHat = intArrayOf(1, 1, 2, 1, 1, 1, 2, 1, 1, 1, 2, 1, 1, 1, 2, 2),
            bassNotes = intArrayOf(
                28, 0, 40, 28, 28, 0, 40, 0, 31, 0, 43, 31, 33, 0, 45, 0,
                28, 0, 40, 28, 35, 0, 47, 0, 33, 0, 31, 0, 30, 0, 28, 0
            ),
            leadNotes = intArrayOf(
                76, 76, 0, 79, 76, 0, 74, 71, 76, 0, 79, 0, 81, 0, 79, 76,
                74, 74, 0, 76, 74, 0, 71, 69, 71, 0, 74, 0, 76, 0, 79, 0
            ),
            arpNotes = intArrayOf(
                64, 67, 71, 76, 71, 67, 64, 71, 67, 71, 74, 79, 74, 71, 67, 71
            )
        )

        else -> SongPattern(
            // Midnight Techno Pulse
            kick = booleanArrayOf(true, false, false, false, true, false, false, false, true, false, false, false, true, false, false, false),
            snare = booleanArrayOf(false, false, false, false, true, false, false, false, false, false, false, false, true, false, false, false),
            hiHat = intArrayOf(1, 1, 2, 1, 1, 1, 2, 1, 1, 1, 2, 1, 1, 1, 2, 1),
            bassNotes = intArrayOf(
                36, 36, 0, 36, 36, 0, 39, 36, 36, 36, 0, 36, 43, 0, 41, 39,
                34, 34, 0, 34, 34, 0, 39, 34, 31, 31, 0, 31, 34, 0, 39, 36
            ),
            leadNotes = intArrayOf(
                60, 0, 63, 60, 0, 67, 60, 0, 70, 0, 67, 63, 0, 60, 63, 67,
                60, 0, 65, 63, 0, 67, 72, 0, 70, 67, 65, 63, 60, 0, 0, 0
            ),
            arpNotes = intArrayOf(
                48, 55, 60, 63, 48, 55, 60, 67, 48, 55, 60, 63, 48, 58, 63, 67
            )
        )
    }
}
