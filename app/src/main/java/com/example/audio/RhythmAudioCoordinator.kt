package com.example.audio

import android.content.Context
import android.net.Uri
import com.example.data.CustomSongMetadata
import com.example.data.SongTrack
import kotlin.math.abs

/**
 * Coordinates audio playback seamlessly across the built-in procedural EDM synthesizer
 * and user-uploaded custom audio tracks (MP3/WAV), providing a monotonic phase-locked
 * beat clock so ball jumps remain silky-smooth and locked to the audible melody.
 */
class RhythmAudioCoordinator(context: Context) {

    private val proceduralEngine = ProceduralAudioEngine()
    private val customPlayer = CustomAudioPlayer(context)

    private var usingCustom = false
    private var activeTrackSelection: SongTrack = SongTrack.ENDLESS_MEGA_MIX

    // Monotonic PLL filter preventing micro-jitter or backward snaps on VSync
    private var smoothedBeatPosition: Double = 0.0
    private var hasInitializedClock: Boolean = false

    val currentBeatPosition: Double
        get() = smoothedBeatPosition

    val bassEnergy: Float
        get() = if (usingCustom) customPlayer.bassEnergy else proceduralEngine.bassEnergy

    val midEnergy: Float
        get() = if (usingCustom) customPlayer.midEnergy else proceduralEngine.midEnergy

    val isDropPhase: Boolean
        get() = if (usingCustom) false else proceduralEngine.isDropPhase

    val isBuildUpPhase: Boolean
        get() = if (usingCustom) false else proceduralEngine.isBuildUpPhase

    val beatDropCounter: Int
        get() = if (usingCustom) customPlayer.beatDropCounter else proceduralEngine.beatDropCounter

    val activeBuiltInTrack: SongTrack
        get() = proceduralEngine.activeTrack

    val currentEffectiveBpm: Int
        get() = if (usingCustom) {
            customPlayer.detectedBpm
        } else {
            proceduralEngine.effectiveBpm.toInt()
        }

    suspend fun analyzeCustomSong(uri: Uri, loopEnabled: Boolean): CustomSongMetadata {
        return customPlayer.analyzeAudioUri(uri, loopEnabled)
    }

    fun start(
        track: SongTrack,
        customSong: CustomSongMetadata?,
        speedMultiplier: Float,
        muted: Boolean
    ) {
        stop()
        activeTrackSelection = track
        smoothedBeatPosition = 0.0
        hasInitializedClock = false
        if (track.isCustom && customSong != null) {
            usingCustom = true
            customPlayer.start(customSong, speedMultiplier, muted)
        } else {
            usingCustom = false
            val targetTrack = if (track.isCustom) SongTrack.ENDLESS_MEGA_MIX else track
            proceduralEngine.start(targetTrack, speedMultiplier, muted)
        }
    }

    /**
     * Advances and returns the ultra-smooth, strictly monotonic audio-locked beat position
     * for the exact display VSync timestamp [nowNanos].
     */
    fun pollFrameAndGetBeat(deltaSec: Float, nowNanos: Long): Double {
        if (usingCustom) {
            customPlayer.pollFrame(deltaSec, nowNanos)
            val target = customPlayer.currentBeatPosition
            smoothedBeatPosition = if (!hasInitializedClock) {
                hasInitializedClock = true
                target
            } else {
                maxOf(smoothedBeatPosition, target)
            }
            return smoothedBeatPosition
        }

        val target = proceduralEngine.getBeatAtNanos(nowNanos)
        if (!hasInitializedClock) {
            hasInitializedClock = true
            smoothedBeatPosition = target
            return target
        }

        val beatsPerSec = proceduralEngine.effectiveBpm / 60.0
        val predicted = smoothedBeatPosition + beatsPerSec * deltaSec.toDouble().coerceIn(0.0, 0.05)
        val drift = target - predicted

        val next = when {
            abs(drift) > 0.35 -> target
            else -> predicted + drift * 0.22
        }
        smoothedBeatPosition = maxOf(smoothedBeatPosition, next)
        return smoothedBeatPosition
    }

    fun getMelodyJumpHint(beatPos: Double): MelodyJumpHint {
        return if (usingCustom) {
            customPlayer.getMelodyJumpHint(beatPos)
        } else {
            proceduralEngine.getMelodyJumpHint(beatPos, activeTrackSelection)
        }
    }

    fun triggerLandingAccent(isPerfect: Boolean, combo: Int) {
        if (!usingCustom) {
            proceduralEngine.triggerLandingAccent(isPerfect, combo)
        }
    }

    fun setPaused(paused: Boolean) {
        if (usingCustom) customPlayer.setPaused(paused)
        else proceduralEngine.setPaused(paused)
    }

    fun setMuted(muted: Boolean) {
        proceduralEngine.setMuted(muted)
        customPlayer.setMuted(muted)
    }

    fun stop() {
        proceduralEngine.stop()
        customPlayer.stop()
        usingCustom = false
        smoothedBeatPosition = 0.0
        hasInitializedClock = false
    }
}
