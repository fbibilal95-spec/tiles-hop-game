package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import com.example.data.SongTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Real-time procedural stereo PCM EDM / Phonk / Oriental / Synthwave / Techno synthesizer.
 * Features hardware DAC latency compensation (AudioTimestamp / playbackHeadPosition) for
 * sub-millisecond jump-to-melody synchronization, track-scale harmonic landing accents,
 * and zero-allocation synthesis loops.
 */
class ProceduralAudioEngine {

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val TWO_PI = 2.0 * PI
        private const val BUFFER_FRAMES = 512
        private const val STEPS_PER_CYCLE = 128 // 32 beats (8 bars) per build-up -> drop cycle
        private const val STEPS_PER_MIX_TRACK = 256 // 64 beats before DJ crossfade
    }

    // Telemetry exposed lock-free to the game loop & 3D visualizer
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

    // Sub-millisecond audio-output-anchored clock (guarded by lightweight uncontended lock)
    private val clockLock = Any()
    private var anchorBeatPos: Double = 0.0
    private var anchorNanoTime: Long = 0L
    private var anchorBeatsPerSec: Double = 0.0

    @Volatile private var isRunning = false
    @Volatile private var isPaused = false
    @Volatile private var isMuted = false
    @Volatile private var selectedTrack: SongTrack = SongTrack.ENDLESS_MEGA_MIX
    @Volatile private var difficultySpeedMult: Double = 1.0

    // Scale-locked harmonic chime & melody boost triggered on tile landings
    @Volatile private var pendingChimeFreq: Double = 0.0
    @Volatile private var pendingChimeGain: Double = 0.0
    @Volatile private var pendingLeadBoost: Double = 0.0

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

        synchronized(clockLock) {
            anchorBeatPos = 0.0
            anchorNanoTime = System.nanoTime()
            anchorBeatsPerSec = effectiveBpm / 60.0
        }

        audioThread = Thread(::runSynthLoop, "NeonPulseAudioSynth").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun getBeatAtNanos(nowNanos: Long): Double {
        if (!isRunning) return currentBeatPosition
        val b0: Double
        val t0: Long
        val bps: Double
        synchronized(clockLock) {
            b0 = anchorBeatPos
            t0 = anchorNanoTime
            bps = anchorBeatsPerSec
        }
        if (isPaused || bps <= 0.0) return b0
        val elapsedSec = ((nowNanos - t0) / 1_000_000_000.0).coerceIn(0.0, 0.065)
        return (b0 + elapsedSec * bps).coerceAtLeast(0.0)
    }

    fun setPaused(paused: Boolean) {
        if (isPaused == paused) return
        isPaused = paused
        synchronized(clockLock) {
            anchorNanoTime = System.nanoTime()
            anchorBeatsPerSec = if (paused) 0.0 else (effectiveBpm / 60.0)
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
    }

    /**
     * Triggers a scale-harmonized crystalline pluck and subtly boosts the lead melody
     * on tile landings so player hits feel musically fused with the song.
     */
    fun triggerLandingAccent(isPerfect: Boolean, combo: Int) {
        val pattern = TrackPatterns.forTrack(activeTrack)
        val scale = pattern.harmonyMidiNotes
        val noteMidi = scale[combo.coerceAtLeast(0) % scale.size]
        pendingChimeFreq = midiToFreq(noteMidi)
        pendingChimeGain = if (isPerfect) 0.44 else 0.16
        if (isPerfect) {
            pendingLeadBoost = 0.28
        }
    }

    /**
     * Queries the active track's melody phrasing at [beatPos] to decide whether the next jump
     * should be a brisk 0.5-beat melody syncopation, a standard 1.0-beat groove jump, or a
     * soaring 1.5-beat pre-drop arc, plus returns normalized melody pitch contour (-1..1).
     */
    fun getMelodyJumpHint(beatPos: Double, trackHint: SongTrack): MelodyJumpHint {
        val track = if (trackHint.isEndlessMix) activeTrack else trackHint
        val pattern = TrackPatterns.forTrack(track)
        val stepInCycle = ((beatPos * 4.0).toInt()).let { ((it % STEPS_PER_CYCLE) + STEPS_PER_CYCLE) % STEPS_PER_CYCLE }
        val stepInBar = stepInCycle % 16
        val barInCycle = stepInCycle / 16
        val frac = (beatPos - kotlin.math.floor(beatPos)).toFloat()

        // Measure melody pitch contour across the upcoming beat
        val leadArr = pattern.leadNotes
        val currNote = findNearestActiveNote(leadArr, stepInCycle)
        val nextNote = findNearestActiveNote(leadArr, stepInCycle + 2)
        val contour = ((nextNote - currNote) / 7f).coerceIn(-1f, 1f)

        // Pre-drop soaring launch right before bar 0 beat drop (at beat 30.5 -> 32.0)
        val isPreDropLaunch = barInCycle == 7 && stepInBar == 10 && beatPos >= 16.0 && abs(frac - 0.5f) < 0.12f
        if (isPreDropLaunch) {
            return MelodyJumpHint(beatStep = 1.5, pitchContour = contour, isMelodyBurst = false)
        }

        // Fast 0.5-beat melody hop when the lead synth strikes a prominent 8th-note offbeat
        val onHalfStep = ((stepInCycle + 2) % leadArr.size)
        val hasOffbeatLead = leadArr[onHalfStep] > 0
        val alreadyOnHalfBeat = abs(frac - 0.5f) < 0.12f
        val allowBurst = beatPos >= 4.0 && (barInCycle != 7 || stepInBar < 8)
        val jumpStep = when {
            alreadyOnHalfBeat -> 0.5 // Always return cleanly to an integer beat
            allowBurst && hasOffbeatLead && (stepInCycle % 8 == 0 || (isDropPhase && stepInCycle % 4 == 0)) -> 0.5
            else -> 1.0
        }
        return MelodyJumpHint(
            beatStep = jumpStep,
            pitchContour = contour,
            isMelodyBurst = jumpStep < 0.9
        )
    }

    private fun findNearestActiveNote(notes: IntArray, startStep: Int): Int {
        for (offset in 0..4) {
            val n = notes[(startStep + offset) % notes.size]
            if (n > 0) return n
        }
        return 69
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
        synchronized(clockLock) {
            anchorBeatsPerSec = 0.0
        }
    }

    private fun runSynthLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)

        val minBufBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(BUFFER_FRAMES * 4)

        val bufBytes = (minBufBytes * 2).coerceAtLeast(BUFFER_FRAMES * 8)
        val maxBufFrames = (bufBytes / 4L).coerceAtLeast(BUFFER_FRAMES.toLong())

        val audioTrack = try {
            val builder = AudioTrack.Builder()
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
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }
            builder.build()
        } catch (_: Exception) {
            return
        }

        val pcmBuffer = ShortArray(BUFFER_FRAMES * 2)
        val rng = Random(42)
        val audioTimestamp = AudioTimestamp()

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
        var totalFramesWritten = 0L
        var lastStepIndex = -1L
        var mixTrackIndex = 0
        var mixSpeedBoost = 1.0
        var smoothedBass = 0f
        var smoothedMid = 0f
        var smoothedLatencyFrames = (minBufBytes / 4L).toDouble()

        var currentPattern = TrackPatterns.forTrack(activeTrack)

        try {
            audioTrack.play()

            while (isRunning) {
                if (isPaused) {
                    pcmBuffer.fill(0)
                    audioTrack.write(pcmBuffer, 0, pcmBuffer.size)
                    bassEnergy *= 0.85f
                    midEnergy *= 0.85f
                    synchronized(clockLock) {
                        anchorNanoTime = System.nanoTime()
                        anchorBeatsPerSec = 0.0
                    }
                    Thread.sleep(10)
                    continue
                }

                // Trigger landing chime & lead boost if requested by game thread
                val reqChime = pendingChimeFreq
                if (reqChime > 0.0) {
                    chimeFreq = reqChime
                    chimeEnv = pendingChimeGain
                    chimePhase = 0.0
                    pendingChimeFreq = 0.0
                }
                val reqLeadBoost = pendingLeadBoost
                if (reqLeadBoost > 0.0) {
                    leadEnv = (leadEnv + reqLeadBoost).coerceAtMost(1.15)
                    pendingLeadBoost = 0.0
                }

                val currentBpm = activeTrack.bpm * difficultySpeedMult * mixSpeedBoost
                effectiveBpm = currentBpm
                val beatsPerSec = currentBpm / 60.0
                val beatsPerSample = beatsPerSec / SAMPLE_RATE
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
                            leadEnv = if (inDrop) 1.0 else 0.80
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

                    // 5. Track-Specific Lead Melody (stereo width)
                    leadPhase1 = (leadPhase1 + leadFreq * dt) % 1.0
                    leadPhase2 = (leadPhase2 + (leadFreq * 1.007) * dt) % 1.0
                    val leadRawL: Double
                    val leadRawR: Double
                    when (activeTrack) {
                        SongTrack.CYBER_PHONK -> {
                            val sq1 = if (leadPhase1 < 0.5) 1.0 else -1.0
                            val sq2 = if (((leadPhase2 * 1.498) % 1.0) < 0.5) 1.0 else -1.0
                            val cowbell = tanh((sq1 * 0.65 + sq2 * 0.45) * 1.6)
                            leadRawL = cowbell
                            leadRawR = cowbell * 0.92
                        }
                        SongTrack.ORIENTAL_ELECTRO -> {
                            val vib = sin(TWO_PI * 5.8 * beatPos) * 0.008
                            val saw1 = (2.0 * ((leadPhase1 + vib) % 1.0) - 1.0)
                            val tri = 1.0 - 4.0 * abs(leadPhase2 - 0.5)
                            leadRawL = (saw1 * 0.6 + tri * 0.4)
                            leadRawR = (tri * 0.6 + saw1 * 0.4)
                        }
                        SongTrack.NEON_SUNSET -> {
                            val sawL = 2.0 * leadPhase1 - 1.0
                            val sawR = 2.0 * leadPhase2 - 1.0
                            leadRawL = sawL * 0.7 + sawR * 0.3
                            leadRawR = sawR * 0.7 + sawL * 0.3
                        }
                        SongTrack.HYPER_BASS -> {
                            val sq = if (leadPhase1 < 0.35) 1.0 else -1.0
                            val saw = 2.0 * leadPhase2 - 1.0
                            leadRawL = tanh((sq * 0.6 + saw * 0.5) * 1.5)
                            leadRawR = tanh((saw * 0.6 + sq * 0.5) * 1.5)
                        }
                        else -> {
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
                    val arpWave = 1.0 - 4.0 * abs(arpPhase - 0.5)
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

                    // 8. Scale-Locked Landing Pluck / Chime
                    var chimeSample = 0.0
                    if (chimeEnv > 0.002) {
                        chimePhase = (chimePhase + chimeFreq * dt) % 1.0
                        chimeSample = (sin(TWO_PI * chimePhase) * 0.68 + sin(TWO_PI * chimePhase * 2.0) * 0.32) * chimeEnv
                        chimeEnv *= 0.9990
                    }

                    val bassSum = kickSample + subSample + impactSample * 0.6
                    val midSum = snareSample + leadSampleL + arpSample + riserSample
                    val absBass = abs(bassSum).toFloat()
                    val absMid = abs(midSum).toFloat()
                    if (absBass > blockBassPeak) blockBassPeak = absBass
                    if (absMid > blockMidPeak) blockMidPeak = absMid

                    val masterGain = if (isMuted) 0.0 else 0.85 * crossfadeGain
                    val outL = tanh((kickSample + snareSample + hatSample + subSample + leadSampleL + arpSample * 0.85 + riserSample + impactSample + chimeSample) * 1.15) * masterGain
                    val outR = tanh((kickSample + snareSample + hatSample + subSample + leadSampleR + arpSample * 1.15 + riserSample + impactSample + chimeSample) * 1.15) * masterGain

                    pcmBuffer[i * 2] = (outL * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    pcmBuffer[i * 2 + 1] = (outR * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }

                audioTrack.write(pcmBuffer, 0, pcmBuffer.size)
                totalFramesWritten += BUFFER_FRAMES
                val nowNanos = System.nanoTime()

                // Measure real DAC playback latency via AudioTimestamp (or playbackHeadPosition fallback)
                var measuredBufferedFrames = smoothedLatencyFrames
                val hasTs = try {
                    audioTrack.getTimestamp(audioTimestamp)
                } catch (_: Exception) {
                    false
                }
                if (hasTs && audioTimestamp.framePosition > 0L) {
                    val ageSamples = ((nowNanos - audioTimestamp.nanoTime).coerceIn(0L, 100_000_000L) * SAMPLE_RATE) / 1_000_000_000L
                    val estPlayed = audioTimestamp.framePosition + ageSamples
                    val diff = (totalFramesWritten - estPlayed).coerceIn(0L, maxBufFrames)
                    measuredBufferedFrames = diff.toDouble()
                } else {
                    val head = (audioTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL)
                    if (head in 1L..totalFramesWritten) {
                        measuredBufferedFrames = (totalFramesWritten - head).coerceIn(0L, maxBufFrames).toDouble()
                    }
                }
                smoothedLatencyFrames = smoothedLatencyFrames * 0.88 + measuredBufferedFrames * 0.12
                val audibleBeatPos = (beatPos - (smoothedLatencyFrames / SAMPLE_RATE) * beatsPerSec).coerceAtLeast(0.0)

                currentBeatPosition = audibleBeatPos
                synchronized(clockLock) {
                    anchorBeatPos = audibleBeatPos
                    anchorNanoTime = nowNanos
                    anchorBeatsPerSec = beatsPerSec
                }

                val targetBass = (blockBassPeak * 1.25f).coerceIn(0f, 1f)
                val targetMid = (blockMidPeak * 1.4f).coerceIn(0f, 1f)
                smoothedBass = if (targetBass > smoothedBass) smoothedBass * 0.3f + targetBass * 0.7f else smoothedBass * 0.82f + targetBass * 0.18f
                smoothedMid = if (targetMid > smoothedMid) smoothedMid * 0.35f + targetMid * 0.65f else smoothedMid * 0.84f + targetMid * 0.16f
                bassEnergy = smoothedBass
                midEnergy = smoothedMid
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

data class MelodyJumpHint(
    val beatStep: Double,
    val pitchContour: Float,
    val isMelodyBurst: Boolean
)

private data class SongPattern(
    val kick: BooleanArray,
    val snare: BooleanArray,
    val hiHat: IntArray, // 0 = off, 1 = closed, 2 = open
    val bassNotes: IntArray, // MIDI note or 0
    val leadNotes: IntArray, // MIDI note or 0
    val arpNotes: IntArray, // MIDI note or 0
    val harmonyMidiNotes: IntArray // Track-key consonant scale notes for landing accents
)

private object TrackPatterns {
    private val cyberPhonk = SongPattern(
        kick = booleanArrayOf(true, false, false, false, true, false, false, true, true, false, false, false, true, false, true, false),
        snare = booleanArrayOf(false, false, false, false, true, false, false, false, false, false, false, false, true, false, false, false),
        hiHat = intArrayOf(1, 1, 2, 1, 1, 1, 2, 1, 1, 1, 2, 1, 1, 2, 1, 1),
        bassNotes = intArrayOf(
            33, 0, 0, 33, 33, 0, 36, 0, 33, 0, 0, 33, 38, 0, 36, 0,
            31, 0, 0, 31, 31, 0, 34, 0, 31, 0, 33, 0, 36, 0, 34, 0
        ),
        leadNotes = intArrayOf(
            69, 0, 72, 0, 76, 0, 72, 74, 69, 0, 67, 0, 69, 0, 0, 0,
            69, 0, 72, 0, 77, 0, 76, 72, 74, 0, 72, 0, 69, 0, 64, 0
        ),
        arpNotes = intArrayOf(
            57, 0, 60, 0, 64, 0, 60, 0, 57, 0, 64, 0, 67, 0, 64, 0
        ),
        harmonyMidiNotes = intArrayOf(69, 72, 74, 76, 79, 81, 84, 88) // A minor pentatonic
    )

    private val orientalElectro = SongPattern(
        kick = booleanArrayOf(true, false, false, true, false, false, true, false, true, false, false, false, true, false, false, false),
        snare = booleanArrayOf(false, false, false, false, true, false, false, true, false, false, true, false, true, false, false, false),
        hiHat = intArrayOf(1, 0, 1, 1, 2, 0, 1, 1, 1, 0, 1, 1, 2, 1, 1, 0),
        bassNotes = intArrayOf(
            38, 0, 0, 38, 0, 0, 39, 0, 38, 0, 0, 38, 45, 0, 42, 0,
            38, 0, 0, 39, 0, 0, 42, 0, 43, 0, 42, 0, 39, 0, 38, 0
        ),
        leadNotes = intArrayOf(
            69, 0, 67, 66, 63, 0, 62, 0, 62, 63, 66, 0, 67, 0, 69, 0,
            74, 0, 72, 70, 69, 0, 67, 66, 63, 0, 66, 63, 62, 0, 0, 0
        ),
        arpNotes = intArrayOf(
            62, 66, 69, 74, 69, 66, 63, 62, 62, 66, 69, 70, 69, 67, 66, 63
        ),
        harmonyMidiNotes = intArrayOf(62, 63, 66, 67, 69, 70, 72, 74) // D Hijaz scale
    )

    private val neonSunset = SongPattern(
        kick = booleanArrayOf(true, false, false, false, true, false, false, false, true, false, false, false, true, false, false, false),
        snare = booleanArrayOf(false, false, false, false, true, false, false, false, false, false, false, false, true, false, false, false),
        hiHat = intArrayOf(0, 0, 2, 0, 0, 0, 2, 0, 0, 0, 2, 0, 0, 1, 2, 0),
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
        ),
        harmonyMidiNotes = intArrayOf(69, 72, 74, 76, 79, 81, 84, 88) // A minor / C major
    )

    private val hyperBass = SongPattern(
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
        ),
        harmonyMidiNotes = intArrayOf(64, 67, 69, 71, 74, 76, 79, 83) // E minor pentatonic
    )

    private val midnightTechno = SongPattern(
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
        ),
        harmonyMidiNotes = intArrayOf(60, 63, 65, 67, 70, 72, 75, 79) // C minor pentatonic
    )

    fun forTrack(track: SongTrack): SongPattern = when (track) {
        SongTrack.CYBER_PHONK -> cyberPhonk
        SongTrack.ORIENTAL_ELECTRO -> orientalElectro
        SongTrack.NEON_SUNSET -> neonSunset
        SongTrack.HYPER_BASS -> hyperBass
        else -> midnightTechno
    }
}
