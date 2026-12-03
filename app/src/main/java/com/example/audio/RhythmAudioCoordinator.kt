package com.example.audio

import android.content.Context
import android.net.Uri
import com.example.data.CustomSongMetadata
import com.example.data.SongTrack

/**
 * Coordinates audio playback seamlessly across the built-in procedural EDM synthesizer
 * and user-uploaded custom audio tracks (MP3/WAV).
 */
class RhythmAudioCoordinator(context: Context) {

    private val proceduralEngine = ProceduralAudioEngine()
    private val customPlayer = CustomAudioPlayer(context)

    private var usingCustom = false

    val currentBeatPosition: Double
        get() = if (usingCustom) customPlayer.currentBeatPosition else proceduralEngine.currentBeatPosition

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
            124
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
        if (track.isCustom && customSong != null) {
            usingCustom = true
            customPlayer.start(customSong, speedMultiplier, muted)
        } else {
            usingCustom = false
            val targetTrack = if (track.isCustom) SongTrack.ENDLESS_MEGA_MIX else track
            proceduralEngine.start(targetTrack, speedMultiplier, muted)
        }
    }

    fun pollFrame(deltaSec: Float) {
        if (usingCustom) {
            customPlayer.pollFrame(deltaSec)
        }
    }

    fun triggerPerfectChime(combo: Int) {
        if (!usingCustom) {
            proceduralEngine.triggerPerfectChime(combo)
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
    }
}
