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
import kotlin.math.sqrt

/**
 * Analyzes user-uploaded MP3/WAV audio files (BPM & beat energy envelope via MediaExtractor + MediaCodec)
 * and plays them via MediaPlayer with optional Endless Looping & real-time beat-sync telemetry.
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

    @Volatile var currentBeatPosition: Double = 0.0
        private set
    @Volatile var bassEnergy: Float = 0f
        private set
    @Volatile var midEnergy: Float = 0f
        private set
    @Volatile var beatDropCounter: Int = 0
        private set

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
                loopEnabled = loopEnabled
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
        currentBeatPosition = 0.0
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
     * Called once per frame from the 60 FPS game loop to update beat position and real-time audio energy.
     */
    fun pollFrame(deltaSec: Float) {
        val meta = currentMeta ?: return
        if (isPaused) {
            bassEnergy *= 0.88f
            midEnergy *= 0.88f
            return
        }

        val player = mediaPlayer
        if (player != null) {
            try {
                val posMs = player.currentPosition.coerceAtLeast(0)
                // Detect loop wrap-around for endless continuous beat counter
                if (posMs + 800 < lastPositionMs) {
                    loopCount++
                }
                lastPositionMs = posMs

                val totalMs = loopCount * meta.durationMs.coerceAtLeast(1000L) + posMs
                val effectiveBpm = meta.detectedBpm * speedMult.toDouble()
                currentBeatPosition = (totalMs / 60000.0) * effectiveBpm

                // Sample pre-analyzed energy profile at current playback timestamp
                val profile = meta.energyProfile
                if (profile.isNotEmpty() && meta.durationMs > 0) {
                    val normT = (posMs.toFloat() / meta.durationMs.toFloat()).coerceIn(0f, 0.999f)
                    val idx = (normT * (profile.size - 1)).toInt().coerceIn(0, profile.lastIndex)
                    val rawEnergy = profile[idx]
                    val beatPulse = (1f - (currentBeatPosition % 1.0).toFloat()).coerceIn(0f, 1f)
                    bassEnergy = (rawEnergy * 0.7f + beatPulse * beatPulse * 0.35f).coerceIn(0f, 1f)
                    midEnergy = (rawEnergy * 0.85f + 0.15f).coerceIn(0f, 1f)

                    // Trigger dynamic theme drop every 32 beats on high-energy peaks
                    val dropBucket = (currentBeatPosition / 32.0).toInt()
                    if (dropBucket > lastDropIndex && dropBucket > 0) {
                        lastDropIndex = dropBucket
                        beatDropCounter++
                    }
                }
            } catch (_: Exception) {
                advanceFallback(meta, deltaSec)
            }
        } else {
            advanceFallback(meta, deltaSec)
        }
    }

    private fun advanceFallback(meta: CustomSongMetadata, deltaSec: Float) {
        val effectiveBpm = meta.detectedBpm * speedMult.toDouble()
        currentBeatPosition += (effectiveBpm / 60.0) * deltaSec
        val frac = (currentBeatPosition % 1.0).toFloat()
        bassEnergy = ((1f - frac) * (1f - frac)).coerceIn(0f, 1f)
        midEnergy = (0.4f + 0.4f * bassEnergy).coerceIn(0f, 1f)
    }

    fun setPaused(paused: Boolean) {
        isPaused = paused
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
        val durationMs: Long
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

            // Decode up to 22 seconds of PCM to compute energy windows (every ~50ms) and estimate BPM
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

            // Normalize energy envelope to 0..1
            val maxE = windowEnergies.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
            val normalized = FloatArray(windowEnergies.size) { idx ->
                (windowEnergies[idx] / maxE).coerceIn(0f, 1f)
            }

            // Autocorrelate onset flux to estimate BPM between 96 and 156 BPM (20Hz window rate)
            val flux = FloatArray(normalized.size) { i ->
                if (i == 0) 0f else (normalized[i] - normalized[i - 1]).coerceAtLeast(0f)
            }
            var bestBpm = 124
            var bestScore = -1f
            for (bpm in 96..156 step 2) {
                val lagFloat = (60f / bpm) * 20f // windows per beat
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

            // Tile the analyzed energy envelope smoothly across full track length if track > 22s
            val totalBuckets = (durationMs / 100L).toInt().coerceIn(100, 1200)
            val fullProfile = FloatArray(totalBuckets) { idx ->
                normalized[idx % normalized.size]
            }

            return AudioAnalysisResult(
                bpm = bestBpm,
                energyProfile = fullProfile,
                durationMs = durationMs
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
            val beatWave = abs(kotlin.math.sin(i * 0.65)).toFloat()
            (0.35f + 0.65f * beatWave).coerceIn(0f, 1f)
        }
        return AudioAnalysisResult(bpm = 124, energyProfile = profile, durationMs = durationMs)
    }
}
