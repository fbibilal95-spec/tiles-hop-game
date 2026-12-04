package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.CustomSongMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Analyzes user-uploaded MP3/WAV audio files (BPM, beat-phase onset offset & energy envelope
 * via MediaExtractor + MediaCodec) and plays them via MediaPlayer with a smooth phase-locked
 * beat clock to prevent MediaPlayer.currentPosition stair-stepping jitter.
 */
class CustomAudioPlayer(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private var currentMeta: CustomSongMetadata? = null
    private var speedMult: Float = 1.0f
    private var isMuted: Boolean = false
    private var isPaused: Boolean = false
    private var loopCount: Int = 0
    private var lastPositionMs: Int = 0
    private var lastDropIndex: Int = -1

    private var pllBeatPosition: Double = 0.0
    private var lastPllNanos: Long = 0L

    @Volatile var currentBeatPosition: Double = 0.0
        private set
    @Volatile var bassEnergy: Float = 0f
        private set
    @Volatile var midEnergy: Float = 0f
        private set
    @Volatile var beatDropCounter: Int = 0
        private set

    val detectedBpm: Int
        get() = ((currentMeta?.detectedBpm ?: 124) * speedMult).toInt().coerceAtLeast(60)

    suspend fun analyzeAudioUri(uri: Uri, loopEnabled: Boolean = true): CustomSongMetadata =
        withContext(Dispatchers.IO) {
            val displayName = resolveDisplayName(uri)
            val analysis = extractEnergyAndBpm(uri)
            CustomSongMetadata(
                uri = uri,
                displayName = displayName,
                detectedBpm = analysis.bpm,
                energyProfile = analysis.energyProfile,
                durationMs = analysis.durationMs,
                loopEnabled = loopEnabled,
                beatPhaseOffsetMs = analysis.phaseOffsetMs
            )
        }

    fun start(meta: CustomSongMetadata, speedMultiplier: Float, muted: Boolean) {
        stop()
        currentMeta = meta
        speedMult = speedMultiplier.coerceIn(0.85f, 1.35f)
        isMuted = muted
        isPaused = false
        loopCount = 0
        lastPositionMs = 0
        lastDropIndex = -1
        pllBeatPosition = 0.0
        currentBeatPosition = 0.0
        lastPllNanos = System.nanoTime()
        beatDropCounter = 0

        try {
            val player = MediaPlayer().apply {
                setDataSource(context, meta.uri)
                isLooping = meta.loopEnabled
                prepare()
                val vol = if (muted) 0f else 1f
                setVolume(vol, vol)
                start()
            }
            mediaPlayer = player
        } catch (_: Exception) {
            mediaPlayer = null
        }
    }

    /**
     * Smoothly advances the beat clock at VSync cadence and phase-locks gently to MediaPlayer
     * timestamps so jumps remain strictly continuous and aligned with audio beats.
     */
    fun pollFrame(deltaSec: Float, nowNanos: Long = System.nanoTime()) {
        val meta = currentMeta ?: return
        if (isPaused) {
            bassEnergy *= 0.88f
            midEnergy *= 0.88f
            lastPllNanos = nowNanos
            return
        }

        val frameDt = if (lastPllNanos == 0L) {
            deltaSec.toDouble().coerceIn(0.001, 0.05)
        } else {
            ((nowNanos - lastPllNanos) / 1_000_000_000.0).coerceIn(0.0005, 0.06)
        }
        lastPllNanos = nowNanos

        val effectiveBpm = meta.detectedBpm * speedMult.toDouble()
        val beatsPerSec = effectiveBpm / 60.0
        pllBeatPosition += frameDt * beatsPerSec

        val player = mediaPlayer
        if (player != null) {
            try {
                val posMs = player.currentPosition.coerceAtLeast(0)
                if (posMs + 800 < lastPositionMs) {
                    loopCount++
                }
                val posChanged = posMs != lastPositionMs
                lastPositionMs = posMs

                val totalMs = (loopCount * meta.durationMs.coerceAtLeast(1000L) + posMs - meta.beatPhaseOffsetMs).coerceAtLeast(0L)
                val hardwareBeat = (totalMs / 60000.0) * effectiveBpm

                if (posChanged) {
                    val drift = hardwareBeat - pllBeatPosition
                    when {
                        abs(drift) > 0.35 -> pllBeatPosition = hardwareBeat
                        drift > 0.0 -> pllBeatPosition += drift * 0.28
                        else -> pllBeatPosition += drift * 0.12
                    }
                }
                currentBeatPosition = pllBeatPosition

                // Sample pre-analyzed energy profile at current playback timestamp
                val profile = meta.energyProfile
                if (profile.isNotEmpty() && meta.durationMs > 0) {
                    val normT = (posMs.toFloat() / meta.durationMs.toFloat()).coerceIn(0f, 0.999f)
                    val idx = (normT * (profile.size - 1)).toInt().coerceIn(0, profile.lastIndex)
                    val rawEnergy = profile[idx]
                    val beatPulse = (1f - (currentBeatPosition % 1.0).toFloat()).coerceIn(0f, 1f)
                    bassEnergy = (rawEnergy * 0.7f + beatPulse * beatPulse * 0.35f).coerceIn(0f, 1f)
                    midEnergy = (rawEnergy * 0.85f + 0.15f).coerceIn(0f, 1f)

                    val dropBucket = (currentBeatPosition / 32.0).toInt()
                    if (dropBucket > lastDropIndex && dropBucket > 0) {
                        lastDropIndex = dropBucket
                        beatDropCounter++
                    }
                }
            } catch (_: Exception) {
                advanceFallback(meta, frameDt)
            }
        } else {
            advanceFallback(meta, frameDt)
        }
    }

    fun getMelodyJumpHint(beatPos: Double): MelodyJumpHint {
        val meta = currentMeta ?: return MelodyJumpHint(1.0, 0f, false)
        val profile = meta.energyProfile
        if (profile.isEmpty() || meta.durationMs <= 0L) {
            return MelodyJumpHint(1.0, 0f, false)
        }
        val effectiveBpm = (meta.detectedBpm * speedMult.toDouble()).coerceAtLeast(60.0)
        val frac = (beatPos - floor(beatPos)).toFloat()
        if (abs(frac - 0.5f) < 0.12f) {
            return MelodyJumpHint(0.5, 0f, true)
        }
        val msAtBeat = ((beatPos / effectiveBpm) * 60000.0).toLong() + meta.beatPhaseOffsetMs
        val msNextBeat = (((beatPos + 1.0) / effectiveBpm) * 60000.0).toLong() + meta.beatPhaseOffsetMs
        val idxNow = ((msAtBeat % meta.durationMs).toFloat() / meta.durationMs * (profile.size - 1)).toInt().coerceIn(0, profile.lastIndex)
        val idxNext = ((msNextBeat % meta.durationMs).toFloat() / meta.durationMs * (profile.size - 1)).toInt().coerceIn(0, profile.lastIndex)
        val eNow = profile[idxNow]
        val eNext = profile[idxNext]
        val contour = ((eNext - eNow) * 2.2f).coerceIn(-1f, 1f)
        val isBurst = beatPos >= 4.0 && eNow > 0.78f && eNext > 0.72f && floor(beatPos).toInt() % 4 == 0
        return MelodyJumpHint(
            beatStep = if (isBurst) 0.5 else 1.0,
            pitchContour = contour,
            isMelodyBurst = isBurst
        )
    }

    private fun advanceFallback(meta: CustomSongMetadata, frameDt: Double) {
        val effectiveBpm = meta.detectedBpm * speedMult.toDouble()
        pllBeatPosition += (effectiveBpm / 60.0) * frameDt
        currentBeatPosition = pllBeatPosition
        val frac = (currentBeatPosition % 1.0).toFloat()
        bassEnergy = ((1f - frac) * (1f - frac)).coerceIn(0f, 1f)
        midEnergy = (0.4f + 0.4f * bassEnergy).coerceIn(0f, 1f)
    }

    fun setPaused(paused: Boolean) {
        isPaused = paused
        lastPllNanos = System.nanoTime()
        try {
            mediaPlayer?.let { mp ->
                if (paused && mp.isPlaying) mp.pause()
                else if (!paused && !mp.isPlaying) mp.start()
            }
        } catch (_: Exception) {
            // Ignore
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        try {
            val vol = if (muted) 0f else 1f
            mediaPlayer?.setVolume(vol, vol)
        } catch (_: Exception) {
            // Ignore
        }
    }

    fun stop() {
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        } catch (_: Exception) {
            // Ignore
        }
        mediaPlayer = null
        bassEnergy = 0f
        midEnergy = 0f
    }

    private fun resolveDisplayName(uri: Uri): String {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val raw = cursor.getString(idx)
                        if (!raw.isNullOrBlank()) {
                            return raw.substringBeforeLast('.')
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through
        }
        return "أغنيتك الخاصة"
    }

    private data class AudioAnalysisResult(
        val bpm: Int,
        val energyProfile: FloatArray,
        val durationMs: Long,
        val phaseOffsetMs: Long
    )

    private fun extractEnergyAndBpm(uri: Uri): AudioAnalysisResult {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = trackFormat
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                return fallbackAnalysis()
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return fallbackAnalysis()
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                180_000_000L
            }
            val durationMs = (durationUs / 1000L).coerceAtLeast(10_000L)
            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                44100
            }

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            // Decode up to 22 seconds of PCM to compute 50ms energy windows, BPM, and downbeat phase
            val maxAnalyzeUs = 22_000_000L
            val windowEnergies = ArrayList<Float>(450)
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            var accumSq = 0.0
            var accumCount = 0
            val samplesPerWindow = (sampleRate / 20).coerceAtLeast(512) // 50ms windows
            var loops = 0

            while (!sawOutputEos && loops < 1800) {
                loops++
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(4000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            val sampleTime = extractor.sampleTime
                            if (sampleSize < 0 || sampleTime > maxAnalyzeUs) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 4000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (shortBuf.hasRemaining()) {
                            val s = shortBuf.get().toDouble() / 32768.0
                            accumSq += s * s
                            accumCount++
                            if (accumCount >= samplesPerWindow) {
                                val rms = sqrt(accumSq / accumCount).toFloat()
                                windowEnergies.add(rms)
                                accumSq = 0.0
                                accumCount = 0
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        sawOutputEos = true
                    }
                }
            }

            if (windowEnergies.size < 40) {
                return fallbackAnalysis(durationMs)
            }

            val maxE = windowEnergies.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
            val normalized = FloatArray(windowEnergies.size) { idx ->
                (windowEnergies[idx] / maxE).coerceIn(0f, 1f)
            }

            val flux = FloatArray(normalized.size) { i ->
                if (i == 0) 0f else (normalized[i] - normalized[i - 1]).coerceAtLeast(0f)
            }
            var bestBpm = 124
            var bestScore = -1f
            for (bpm in 96..156 step 2) {
                val lagFloat = (60f / bpm) * 20f
                val lag1 = lagFloat.toInt().coerceAtLeast(4)
                val lag2 = (lagFloat * 2f).toInt().coerceAtLeast(8)
                var score = 0f
                for (i in 0 until (flux.size - lag2)) {
                    score += flux[i] * (flux[i + lag1] + flux[i + lag2] * 0.6f)
                }
                if (score > bestScore) {
                    bestScore = score
                    bestBpm = bpm
                }
            }

            // Find exact first-beat phase offset (0 .. beatPeriod) aligning with strongest onset grid
            val beatWindows = (60f / bestBpm) * 20f
            val phaseSteps = beatWindows.toInt().coerceIn(4, 24)
            var bestPhaseWin = 0
            var bestPhaseScore = -1f
            for (phase in 0 until phaseSteps) {
                var pScore = 0f
                var beatIdx = 0
                while (true) {
                    val wIdx = (phase + beatIdx * beatWindows).toInt()
                    if (wIdx >= flux.size) break
                    pScore += flux[wIdx] + normalized[wIdx] * 0.35f
                    beatIdx++
                }
                if (pScore > bestPhaseScore) {
                    bestPhaseScore = pScore
                    bestPhaseWin = phase
                }
            }
            val phaseOffsetMs = (bestPhaseWin * 50L).coerceIn(0L, 650L)

            val totalBuckets = (durationMs / 100L).toInt().coerceIn(100, 1200)
            val fullProfile = FloatArray(totalBuckets) { idx ->
                normalized[idx % normalized.size]
            }

            return AudioAnalysisResult(
                bpm = bestBpm,
                energyProfile = fullProfile,
                durationMs = durationMs,
                phaseOffsetMs = phaseOffsetMs
            )
        } catch (_: Exception) {
            return fallbackAnalysis()
        } finally {
            try {
                codec?.stop()
                codec?.release()
            } catch (_: Exception) {
                // Ignore
            }
            try {
                extractor.release()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    private fun fallbackAnalysis(durationMs: Long = 180_000L): AudioAnalysisResult {
        val profile = FloatArray(240) { i ->
            val beatWave = abs(sin(i * 0.65)).toFloat()
            (0.35f + 0.65f * beatWave).coerceIn(0f, 1f)
        }
        return AudioAnalysisResult(
            bpm = 124,
            energyProfile = profile,
            durationMs = durationMs,
            phaseOffsetMs = 0L
        )
    }
}
