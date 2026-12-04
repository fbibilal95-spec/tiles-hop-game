package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.data.NeonThemePalette

enum class GamePhase {
    MENU,
    PLAYING,
    PAUSED,
    GAME_OVER
}

enum class TileSpecialType {
    STANDARD,
    MOVING,
    BONUS_DIAMOND,
    SHIELD_HEART
}

class NeonTile(
    val beatIndex: Int,
    val baseX: Float,
    var currentX: Float,
    val z: Float,
    val halfWidth: Float,
    val length: Float,
    val specialType: TileSpecialType,
    val beatPos: Double = beatIndex.toDouble(),
    val beatSpanFromPrev: Float = 1f,
    val moveAmplitude: Float = 0f,
    val moveSpeed: Float = 0f,
    val movePhase: Float = 0f,
    var isHit: Boolean = false,
    var isPerfectHit: Boolean = false,
    var evaluated: Boolean = false,
    var pressDepth: Float = 0f,
    var pressVelocity: Float = 0f,
    var rippleProgress: Float = -1f, // -1 = inactive, 0..1 expanding
    var pickupCollected: Boolean = false
)

class TrailPoint(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var alpha: Float = 0f
)

class Particle3D(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var life: Float = 0f,
    var maxLife: Float = 0.5f,
    var size: Float = 0.14f,
    var color: Color = Color.Cyan,
    var isDiamond: Boolean = false
)

class FloatingPopup(
    val text: String,
    val subText: String?,
    val color: Color,
    var age: Float = 0f,
    val duration: Float = 0.85f,
    val isMajor: Boolean = false
)

class NeonPalmTree(
    var z: Float,
    val side: Float, // -1f left, +1f right
    val xOffset: Float,
    val height: Float,
    val lean: Float,
    val seed: Float
)

class StarPoint(
    val normX: Float,
    val normY: Float,
    val size: Float,
    val twinkleSpeed: Float,
    val phase: Float
)

/**
 * Lightweight immutable HUD snapshot published to Jetpack Compose UI overlays.
 */
data class GameHudSnapshot(
    val phase: GamePhase = GamePhase.MENU,
    val score: Int = 0,
    val combo: Int = 0,
    val maxComboThisRun: Int = 0,
    val perfectHits: Int = 0,
    val tilesLanded: Int = 0,
    val hearts: Int = 3,
    val maxHearts: Int = 3,
    val survivalSeconds: Int = 0,
    val currentSongTitle: String = "Endless Mega Mix",
    val currentBpm: Int = 128,
    val currentThemeName: String = NeonThemePalette.ELECTRIC_BLUE.nameArabic,
    val isNewHighScore: Boolean = false,
    val hasDraggedOnce: Boolean = false,
    val isDropFlashActive: Boolean = false,
    val earnedGemsThisRun: Int = 0
)
