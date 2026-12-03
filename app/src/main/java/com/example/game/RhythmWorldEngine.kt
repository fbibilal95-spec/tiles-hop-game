package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.audio.RhythmAudioCoordinator
import com.example.data.BallSkin
import com.example.data.CustomSongMetadata
import com.example.data.DifficultyMode
import com.example.data.NeonThemePalette
import com.example.data.SongTrack
import com.example.data.WorldSkin
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * Memory-optimized 60 FPS 3D Neon Rhythm simulation engine.
 * Uses pre-allocated ring buffers for comet trail and fixed object pools for 3D particles
 * to minimize GC churn and sustain smooth 60 FPS performance.
 */
class RhythmWorldEngine(
    private val audioCoordinator: RhythmAudioCoordinator
) {
    companion object {
        const val TILE_SPACING = 5.4f
        const val LANE_LIMIT = 2.65f
        const val JUMP_HEIGHT = 2.15f
        const val BALL_RADIUS = 0.44f
        const val VISIBLE_TILES_AHEAD = 22
        const val PALM_SPACING = 11.5f
        const val PALM_COUNT_PER_SIDE = 14
        const val TRAIL_CAPACITY = 26
        const val PARTICLE_POOL_SIZE = 140
    }

    // Active game configuration & VIP skins
    var phase: GamePhase = GamePhase.MENU
        private set
    private var selectedTrack: SongTrack = SongTrack.ENDLESS_MEGA_MIX
    private var customSongMeta: CustomSongMetadata? = null
    private var difficulty: DifficultyMode = DifficultyMode.ENDLESS_HEARTS
    private var isChillMode: Boolean = false
    var equippedBallSkin: BallSkin = BallSkin.NEON_CLASSIC
        private set
    var equippedWorldSkin: WorldSkin = WorldSkin.DYNAMIC_SYNTHWAVE
        private set

    // Ball & camera state (read directly by 3D renderer each frame)
    var ballX: Float = 0f
        private set
    private var targetBallX: Float = 0f
    var ballY: Float = 0f
        private set
    var ballZ: Float = 0f
        private set
    var ballFallVelocity: Float = 0f
        private set
    var isFalling: Boolean = false
        private set
    private var fallTimer: Float = 0f

    var cameraX: Float = 0f
        private set
    var cameraZ: Float = -6.8f
        private set
    var cameraShake: Float = 0f
        private set
    var cameraShakeOffsetX: Float = 0f
        private set
    var cameraShakeOffsetY: Float = 0f
        private set
    var cameraShakeRollDeg: Float = 0f
        private set
    var cameraFovKick: Float = 0f
        private set
    private var shakeSeedPhase: Float = 0f
    var screenFlashAlpha: Float = 0f
        private set
    var screenFlashColor: Color = Color.Cyan
        private set

    // Audio & theme state
    var bassEnergy: Float = 0.25f
        private set
    var midEnergy: Float = 0.2f
        private set
    var worldTime: Float = 0f
        private set
    var hexagonRotation: Float = 0f
        private set
    var isBuildUp: Boolean = false
        private set

    private var currentThemeIdx: Int = 1
    private var targetThemeIdx: Int = 1
    private var themeLerp: Float = 1f
    var activePalette: NeonThemePalette = NeonThemePalette.ELECTRIC_BLUE
        private set

    // Zero-allocation fixed pools & ring buffers for ultra-low memory churn
    val tiles = ArrayList<NeonTile>(36)
    val trailRing = Array(TRAIL_CAPACITY) { TrailPoint() }
    var trailHead: Int = 0
        private set
    var trailCount: Int = 0
        private set

    val particlePool = Array(PARTICLE_POOL_SIZE) { Particle3D() }
    private var particleCursor: Int = 0

    val popups = ArrayList<FloatingPopup>(8)
    val palmTrees = ArrayList<NeonPalmTree>(PALM_COUNT_PER_SIDE * 2)
    val stars = ArrayList<StarPoint>(72)

    // Live frame performance telemetry
    var currentFps: Int = 60
        private set
    var droppedFramesCount: Int = 0
        private set
    private var fpsAccumSec: Float = 0f
    private var fpsFrames: Int = 0

    // Scoring & progression counters
    var score: Int = 0
        private set
    var combo: Int = 0
        private set
    var maxCombo: Int = 0
        private set
    var perfectHits: Int = 0
        private set
    var tilesLanded: Int = 0
        private set
    var hearts: Int = 3
        private set
    var maxHearts: Int = 3
        private set
    var survivalSecondsFloat: Float = 0f
        private set
    var hasDraggedOnce: Boolean = false
        private set
    var earnedGemsThisRun: Int = 0
        private set

    private var nextTileBeatIndex: Int = 0
    private var lastEvaluatedBeat: Int = 0
    private var lastGeneratedX: Float = 0f
    private var lastAudioDropCount: Int = 0
    private var lastMixTrack: SongTrack = SongTrack.CYBER_PHONK
    private var demoBeatPos: Double = 0.0
    private var patternType: Int = 0
    private var patternStepsRemaining: Int = 0
    private var zigzagDir: Float = 1f
    private val rng = Random(System.currentTimeMillis())

    // Callbacks for ViewModel persistence & analytics telemetry
    var onGameOver: ((score: Int, maxCombo: Int, survivalSeconds: Int, perfectHits: Int, earnedGems: Int) -> Unit)? = null
    var onBeatDropEvent: ((themeName: String) -> Unit)? = null
    var onComboMilestone: ((combo: Int) -> Unit)? = null

    init {
        initStars()
        resetWorldForDemo()
    }

    fun applyCosmetics(ballSkin: BallSkin, worldSkin: WorldSkin) {
        equippedBallSkin = ballSkin
        equippedWorldSkin = worldSkin
        val lockedPalette = worldSkin.palette
        if (lockedPalette != null) {
            activePalette = lockedPalette
            themeLerp = 1f
        } else {
            activePalette = NeonThemePalette.allThemes[currentThemeIdx % NeonThemePalette.allThemes.size]
        }
    }

    private fun initStars() {
        stars.clear()
        val starRng = Random(1337)
        repeat(72) {
            stars.add(
                StarPoint(
                    normX = starRng.nextFloat(),
                    normY = starRng.nextFloat() * 0.46f,
                    size = 1.2f + starRng.nextFloat() * 2.4f,
                    twinkleSpeed = 1.5f + starRng.nextFloat() * 3.5f,
                    phase = starRng.nextFloat() * (2f * PI.toFloat())
                )
            )
        }
    }

    private fun initPalms(startZ: Float) {
        palmTrees.clear()
        val palmRng = Random(777)
        for (i in 0 until PALM_COUNT_PER_SIDE) {
            val z = startZ + i * PALM_SPACING
            palmTrees.add(
                NeonPalmTree(
                    z = z,
                    side = -1f,
                    xOffset = 5.2f + palmRng.nextFloat() * 1.4f,
                    height = 5.4f + palmRng.nextFloat() * 1.8f,
                    lean = 0.7f + palmRng.nextFloat() * 0.5f,
                    seed = palmRng.nextFloat() * 10f
                )
            )
            palmTrees.add(
                NeonPalmTree(
                    z = z + PALM_SPACING * 0.45f,
                    side = 1f,
                    xOffset = 5.2f + palmRng.nextFloat() * 1.4f,
                    height = 5.4f + palmRng.nextFloat() * 1.8f,
                    lean = 0.7f + palmRng.nextFloat() * 0.5f,
                    seed = palmRng.nextFloat() * 10f
                )
            )
        }
    }

    private fun clearPools() {
        trailHead = 0
        trailCount = 0
        for (i in 0 until PARTICLE_POOL_SIZE) {
            particlePool[i].active = false
        }
        popups.clear()
    }

    fun resetWorldForDemo() {
        phase = GamePhase.MENU
        isFalling = false
        ballX = 0f
        targetBallX = 0f
        ballY = 0f
        ballZ = 0f
        cameraX = 0f
        cameraZ = -6.8f
        demoBeatPos = 0.0
        tiles.clear()
        clearPools()
        nextTileBeatIndex = 0
        lastEvaluatedBeat = 0
        lastGeneratedX = 0f
        patternStepsRemaining = 0
        initPalms(-4f)
        ensureTilesAhead(0)
        equippedWorldSkin.palette?.let { activePalette = it }
    }

    fun startNewRun(
        track: SongTrack,
        customSong: CustomSongMetadata?,
        difficultyMode: DifficultyMode,
        chillMode: Boolean,
        isMuted: Boolean
    ) {
        selectedTrack = track
        customSongMeta = customSong
        difficulty = difficultyMode
        isChillMode = chillMode

        score = 0
        combo = 0
        maxCombo = 0
        perfectHits = 0
        tilesLanded = 0
        earnedGemsThisRun = 0
        maxHearts = difficultyMode.startingHearts.coerceAtLeast(1)
        hearts = maxHearts
        survivalSecondsFloat = 0f
        hasDraggedOnce = false
        isFalling = false
        fallTimer = 0f
        ballFallVelocity = 0f
        ballX = 0f
        targetBallX = 0f
        ballY = 0f
        ballZ = 0f
        cameraX = 0f
        cameraZ = -6.8f
        cameraShake = 0f
        cameraShakeOffsetX = 0f
        cameraShakeOffsetY = 0f
        cameraShakeRollDeg = 0f
        cameraFovKick = 0f
        screenFlashAlpha = 0f

        tiles.clear()
        clearPools()
        nextTileBeatIndex = 0
        lastEvaluatedBeat = 0
        lastGeneratedX = 0f
        lastAudioDropCount = 0
        patternStepsRemaining = 0
        patternType = 0

        currentThemeIdx = track.initialThemeIndex % NeonThemePalette.allThemes.size
        targetThemeIdx = currentThemeIdx
        themeLerp = 1f
        activePalette = equippedWorldSkin.palette ?: NeonThemePalette.allThemes[currentThemeIdx]

        initPalms(-4f)
        ensureTilesAhead(0)
        tiles.firstOrNull()?.let {
            it.isHit = true
            it.pressDepth = 0.15f
        }

        audioCoordinator.start(
            track = track,
            customSong = customSong,
            speedMultiplier = difficultyMode.speedMultiplier,
            muted = isMuted
        )
        lastMixTrack = audioCoordinator.activeBuiltInTrack
        phase = GamePhase.PLAYING
    }

    fun setPaused(paused: Boolean) {
        if (phase == GamePhase.PLAYING && paused) {
            phase = GamePhase.PAUSED
            audioCoordinator.setPaused(true)
        } else if (phase == GamePhase.PAUSED && !paused) {
            phase = GamePhase.PLAYING
            audioCoordinator.setPaused(false)
        }
    }

    fun returnToMenu() {
        audioCoordinator.stop()
        resetWorldForDemo()
    }

    fun setChillModeLive(enabled: Boolean) {
        isChillMode = enabled
    }

    fun onHorizontalDrag(normalizedDeltaX: Float) {
        if (phase != GamePhase.PLAYING || isFalling) return
        hasDraggedOnce = true
        targetBallX = (targetBallX + normalizedDeltaX * 6.4f).coerceIn(-LANE_LIMIT - 0.55f, LANE_LIMIT + 0.55f)
    }

    fun onKeyboardSteer(direction: Float, deltaSec: Float) {
        if (phase != GamePhase.PLAYING || isFalling) return
        hasDraggedOnce = true
        targetBallX = (targetBallX + direction * 5.8f * deltaSec).coerceIn(-LANE_LIMIT - 0.55f, LANE_LIMIT + 0.55f)
    }

    fun stepFrame(deltaSecRaw: Float) {
        // Track real FPS & jank frames before clamping dt
        if (deltaSecRaw > 0.032f && phase == GamePhase.PLAYING) {
            droppedFramesCount++
        }
        fpsAccumSec += deltaSecRaw.coerceIn(0.001f, 0.25f)
        fpsFrames++
        if (fpsAccumSec >= 0.5f) {
            currentFps = (fpsFrames / fpsAccumSec).toInt().coerceIn(1, 120)
            fpsAccumSec = 0f
            fpsFrames = 0
        }

        val dt = deltaSecRaw.coerceIn(0.001f, 0.05f)
        worldTime += dt

        if (phase == GamePhase.PAUSED) {
            return
        }

        // Update smooth theme color morphing (when using Dynamic Synthwave world)
        if (equippedWorldSkin.palette == null && themeLerp < 1f) {
            themeLerp = (themeLerp + dt * 0.78f).coerceAtMost(1f)
            activePalette = NeonThemePalette.lerpPalette(
                NeonThemePalette.allThemes[currentThemeIdx],
                NeonThemePalette.allThemes[targetThemeIdx],
                smoothStep(themeLerp)
            )
            if (themeLerp >= 1f) {
                currentThemeIdx = targetThemeIdx
            }
        }

        if (screenFlashAlpha > 0f) {
            screenFlashAlpha = (screenFlashAlpha - dt * 2.2f).coerceAtLeast(0f)
        }
        updateCameraShake(dt)

        when (phase) {
            GamePhase.MENU -> stepMenuDemo(dt)
            GamePhase.PLAYING -> stepPlaying(dt)
            GamePhase.GAME_OVER -> stepGameOverIdle(dt)
            GamePhase.PAUSED -> Unit
        }

        updateTilesAnimation(dt)
        updateParticles(dt)
        updatePopups(dt)
        updatePalms()
    }

    private fun stepMenuDemo(dt: Float) {
        demoBeatPos += dt * 2.05
        val beatFloor = floor(demoBeatPos).toInt()
        val beatFrac = (demoBeatPos - beatFloor).toFloat()

        ensureTilesAhead(beatFloor)

        val currentTile = findTileByBeat(beatFloor)
        val nextTile = findTileByBeat(beatFloor + 1)
        val fromX = currentTile?.currentX ?: 0f
        val toX = nextTile?.currentX ?: fromX
        ballX = fromX + (toX - fromX) * smoothStep(beatFrac)
        ballY = sin(beatFrac * PI).toFloat() * JUMP_HEIGHT
        ballZ = demoBeatPos.toFloat() * TILE_SPACING

        if (beatFloor > lastEvaluatedBeat) {
            lastEvaluatedBeat = beatFloor
            currentTile?.let {
                it.isHit = true
                it.isPerfectHit = true
                it.pressDepth = 0.3f
                it.rippleProgress = 0.01f
            }
            if (beatFloor > 0 && beatFloor % 28 == 0) {
                cycleNextTheme(showDropBanner = false)
            }
        }

        bassEnergy = (0.25f + (1f - beatFrac) * (1f - beatFrac) * 0.55f).coerceIn(0f, 1f)
        midEnergy = (0.3f + 0.35f * sin(worldTime * 2.2f)).coerceIn(0f, 1f)
        hexagonRotation += dt * 0.35f

        cameraX += (ballX * 0.38f - cameraX) * (dt * 6f).coerceAtMost(1f)
        cameraZ = ballZ - 6.8f
        appendTrailPoint()
        pruneOldTiles(beatFloor)
    }

    private fun stepPlaying(dt: Float) {
        audioCoordinator.pollFrame(dt)
        bassEnergy = audioCoordinator.bassEnergy
        midEnergy = audioCoordinator.midEnergy
        isBuildUp = audioCoordinator.isBuildUpPhase
        hexagonRotation += dt * (0.45f + bassEnergy * 1.1f)

        val audioDrops = audioCoordinator.beatDropCounter
        if (audioDrops > lastAudioDropCount) {
            lastAudioDropCount = audioDrops
            cycleNextTheme(showDropBanner = true)
            triggerCameraShake(trauma = 0.94f, fovKick = 0.9f)
            onBeatDropEvent?.invoke(activePalette.nameArabic)
        } else if (audioCoordinator.isDropPhase && bassEnergy > 0.72f) {
            val bassKick = ((bassEnergy - 0.72f) / 0.28f).coerceIn(0f, 1f)
            cameraShake = maxOf(cameraShake, 0.22f + bassKick * 0.2f)
            cameraFovKick = maxOf(cameraFovKick, bassKick * 0.28f)
        }

        if (selectedTrack.isEndlessMix) {
            val currentBuiltIn = audioCoordinator.activeBuiltInTrack
            if (currentBuiltIn != lastMixTrack) {
                lastMixTrack = currentBuiltIn
                popups.add(
                    FloatingPopup(
                        text = "DJ MIX",
                        subText = currentBuiltIn.title,
                        color = activePalette.accentGlow,
                        duration = 1.4f,
                        isMajor = true
                    )
                )
            }
        }

        if (isFalling) {
            fallTimer += dt
            ballFallVelocity -= 24f * dt
            ballY += ballFallVelocity * dt
            ballZ += dt * 4.5f
            cameraZ = ballZ - 6.8f
            appendTrailPoint()

            if (fallTimer >= 0.58f) {
                phase = GamePhase.GAME_OVER
                audioCoordinator.setPaused(true)
                earnedGemsThisRun = (score / 120 + perfectHits / 3).coerceIn(5, 250)
                onGameOver?.invoke(score, maxCombo, survivalSecondsFloat.toInt(), perfectHits, earnedGemsThisRun)
            }
            return
        }

        survivalSecondsFloat += dt
        ballX += (targetBallX - ballX) * (dt * 24f).coerceAtMost(1f)

        val currentBeat = audioCoordinator.currentBeatPosition
        val beatFloor = floor(currentBeat).toInt()
        val beatFrac = (currentBeat - beatFloor).toFloat().coerceIn(0f, 1f)

        ensureTilesAhead(beatFloor)

        ballZ = currentBeat.toFloat() * TILE_SPACING
        ballY = sin(beatFrac * PI).toFloat() * JUMP_HEIGHT

        if (beatFloor > lastEvaluatedBeat) {
            for (b in (lastEvaluatedBeat + 1)..beatFloor) {
                evaluateTileLanding(b)
                if (isFalling) break
            }
            lastEvaluatedBeat = beatFloor
        }

        cameraX += (ballX * 0.42f - cameraX) * (dt * 7.5f).coerceAtMost(1f)
        cameraZ = ballZ - 6.8f + bassEnergy * 0.28f

        appendTrailPoint()
        pruneOldTiles(beatFloor)
    }

    private fun stepGameOverIdle(dt: Float) {
        bassEnergy *= (1f - dt * 3f).coerceAtLeast(0f)
        midEnergy *= (1f - dt * 3f).coerceAtLeast(0f)
        hexagonRotation += dt * 0.15f
    }

    private fun findTileByBeat(beatIndex: Int): NeonTile? {
        for (i in 0 until tiles.size) {
            val t = tiles[i]
            if (t.beatIndex == beatIndex) return t
        }
        return null
    }

    private fun evaluateTileLanding(beatIndex: Int) {
        val tile = findTileByBeat(beatIndex) ?: return
        val dx = abs(ballX - tile.currentX)
        val perfectRadius = tile.halfWidth * 0.42f
        val hitRadius = tile.halfWidth * 1.12f

        if (dx <= hitRadius) {
            val isPerfect = dx <= perfectRadius
            tile.isHit = true
            tile.isPerfectHit = isPerfect
            tile.pressDepth = if (isPerfect) 0.44f else 0.28f
            tile.pressVelocity = 0f
            tile.rippleProgress = 0.01f

            tilesLanded++
            combo++
            if (combo > maxCombo) maxCombo = combo

            val comboMult = (1 + combo / 10).coerceAtMost(10)
            val basePts = if (isPerfect) 25 else 10
            var earned = (basePts * comboMult * difficulty.scoreMultiplier).toInt()

            if (tile.specialType == TileSpecialType.BONUS_DIAMOND && !tile.pickupCollected) {
                tile.pickupCollected = true
                earned += 50 * comboMult
                popups.add(
                    FloatingPopup(
                        text = "+${50 * comboMult}",
                        subText = "ماسة إضافية!",
                        color = Color(0xFFFFD166),
                        duration = 0.95f
                    )
                )
            } else if (tile.specialType == TileSpecialType.SHIELD_HEART && !tile.pickupCollected) {
                tile.pickupCollected = true
                if (hearts < 3) {
                    hearts++
                    if (hearts > maxHearts) maxHearts = hearts
                } else {
                    earned += 75
                }
                popups.add(
                    FloatingPopup(
                        text = "+1 ❤",
                        subText = "درع إضافي",
                        color = Color(0xFF00FF9D),
                        duration = 1.0f
                    )
                )
            }

            score += earned

            if (isPerfect) {
                perfectHits++
                audioCoordinator.triggerPerfectChime(combo)
                spawnLandingParticles(tile.currentX, 0.1f, tile.z, isPerfect = true)
                val isMilestone = combo % 25 == 0 && combo > 0
                val comboLabel = if (combo >= 5) "x$combo" else null
                popups.add(
                    FloatingPopup(
                        text = "PERFECT",
                        subText = comboLabel,
                        color = activePalette.primaryNeon,
                        duration = 0.85f,
                        isMajor = isMilestone
                    )
                )
                if (isMilestone) {
                    triggerCameraShake(trauma = 0.62f, fovKick = 0.55f)
                    onComboMilestone?.invoke(combo)
                } else if (tile.specialType == TileSpecialType.BONUS_DIAMOND || tile.specialType == TileSpecialType.SHIELD_HEART) {
                    triggerCameraShake(trauma = 0.44f, fovKick = 0.35f)
                } else {
                    triggerCameraShake(trauma = 0.26f, fovKick = 0.18f)
                }
            } else {
                spawnLandingParticles(tile.currentX, 0.1f, tile.z, isPerfect = false)
                triggerCameraShake(trauma = 0.16f, fovKick = 0.08f)
                popups.add(
                    FloatingPopup(
                        text = "GOOD",
                        subText = if (combo >= 5) "x$combo" else null,
                        color = activePalette.secondaryNeon,
                        duration = 0.65f
                    )
                )
            }

            if (tilesLanded > 0 && tilesLanded % 35 == 0) {
                cycleNextTheme(showDropBanner = false)
                triggerCameraShake(trauma = 0.5f, fovKick = 0.4f)
            }
        } else {
            if (isChillMode) {
                combo = 0
                targetBallX = tile.currentX
                ballX = (ballX + tile.currentX) * 0.5f
                tile.isHit = true
                tile.rippleProgress = 0.01f
                triggerCameraShake(trauma = 0.45f, fovKick = 0.3f)
                screenFlashColor = Color(0xFF00FF9D)
                screenFlashAlpha = 0.25f
                popups.add(
                    FloatingPopup(
                        text = "ارتداد آمن",
                        subText = "وضع الاسترخاء",
                        color = Color(0xFF00FF9D),
                        duration = 0.85f
                    )
                )
            } else if (hearts > 1) {
                hearts--
                combo = 0
                targetBallX = tile.currentX
                ballX = tile.currentX
                tile.isHit = true
                tile.rippleProgress = 0.01f
                triggerCameraShake(trauma = 0.86f, fovKick = 0.65f)
                screenFlashColor = Color(0xFFFF3366)
                screenFlashAlpha = 0.38f
                spawnLandingParticles(tile.currentX, 0.2f, tile.z, isPerfect = false)
                popups.add(
                    FloatingPopup(
                        text = "درع الحماية!",
                        subText = "متبقي $hearts ❤",
                        color = Color(0xFFFF5E7E),
                        duration = 1.0f,
                        isMajor = true
                    )
                )
            } else {
                hearts = 0
                isFalling = true
                fallTimer = 0f
                ballFallVelocity = -3.5f
                triggerCameraShake(trauma = 1.0f, fovKick = 0.75f)
                screenFlashColor = Color(0xFFFF1E56)
                screenFlashAlpha = 0.45f
            }
        }
    }

    private fun cycleNextTheme(showDropBanner: Boolean) {
        if (equippedWorldSkin.palette == null) {
            val count = NeonThemePalette.allThemes.size
            currentThemeIdx = targetThemeIdx
            targetThemeIdx = (targetThemeIdx + 1) % count
            themeLerp = 0f
            screenFlashColor = NeonThemePalette.allThemes[targetThemeIdx].primaryNeon
        } else {
            screenFlashColor = activePalette.primaryNeon
        }
        screenFlashAlpha = if (showDropBanner) 0.34f else 0.18f

        if (showDropBanner && phase == GamePhase.PLAYING) {
            val bannerTheme = if (equippedWorldSkin.palette != null) {
                activePalette
            } else {
                NeonThemePalette.allThemes[targetThemeIdx]
            }
            popups.add(
                FloatingPopup(
                    text = "BEAT DROP!",
                    subText = bannerTheme.nameArabic,
                    color = bannerTheme.primaryNeon,
                    duration = 1.35f,
                    isMajor = true
                )
            )
        }
    }

    private fun ensureTilesAhead(currentBeat: Int) {
        val targetBeat = currentBeat + VISIBLE_TILES_AHEAD
        while (nextTileBeatIndex <= targetBeat) {
            tiles.add(generateNextTile(nextTileBeatIndex))
            nextTileBeatIndex++
        }
    }

    private fun generateNextTile(beatIndex: Int): NeonTile {
        val baseHalfWidth = 1.08f * difficulty.tileWidthMultiplier
        val tileLength = 2.55f

        if (beatIndex <= 2) {
            lastGeneratedX = 0f
            return NeonTile(
                beatIndex = beatIndex,
                baseX = 0f,
                currentX = 0f,
                z = beatIndex * TILE_SPACING,
                halfWidth = baseHalfWidth * 1.18f,
                length = tileLength,
                specialType = TileSpecialType.STANDARD
            )
        }

        if (patternStepsRemaining <= 0) {
            patternType = rng.nextInt(4)
            patternStepsRemaining = 6 + rng.nextInt(7)
            zigzagDir = if (rng.nextBoolean()) 1f else -1f
        }
        patternStepsRemaining--

        val dropBoost = if (audioCoordinator.isDropPhase) 1.28f else 1.0f
        val nextX = when (patternType) {
            0 -> (sin(beatIndex * 0.55f) * 2.05f * dropBoost).coerceIn(-LANE_LIMIT, LANE_LIMIT)
            1 -> {
                val step = (1.15f + rng.nextFloat() * 0.75f) * dropBoost
                val candidate = lastGeneratedX + zigzagDir * step
                if (abs(candidate) > LANE_LIMIT) {
                    zigzagDir = -zigzagDir
                    (lastGeneratedX + zigzagDir * step).coerceIn(-LANE_LIMIT, LANE_LIMIT)
                } else {
                    candidate
                }
            }
            2 -> {
                val target = if (beatIndex % 2 == 0) 1.75f else -1.75f
                (target * (0.75f + rng.nextFloat() * 0.35f)).coerceIn(-LANE_LIMIT, LANE_LIMIT)
            }
            else -> {
                val delta = (rng.nextFloat() * 2f - 1f) * 1.85f * dropBoost
                (lastGeneratedX + delta).coerceIn(-LANE_LIMIT, LANE_LIMIT)
            }
        }
        lastGeneratedX = nextX

        var specialType = TileSpecialType.STANDARD
        var moveAmp = 0f
        var moveSpd = 0f

        val allowMoving = beatIndex > 12 && rng.nextFloat() < (if (audioCoordinator.isDropPhase) 0.22f else 0.13f)
        if (allowMoving) {
            specialType = TileSpecialType.MOVING
            moveAmp = 0.72f + rng.nextFloat() * 0.45f
            moveSpd = 1.9f + rng.nextFloat() * 1.1f
        } else if (beatIndex > 18 && beatIndex % 28 == 0 && !isChillMode) {
            specialType = TileSpecialType.SHIELD_HEART
        } else if (beatIndex > 8 && beatIndex % 11 == 0) {
            specialType = TileSpecialType.BONUS_DIAMOND
        }

        val clampedBaseX = if (specialType == TileSpecialType.MOVING) {
            nextX.coerceIn(-(LANE_LIMIT - moveAmp), LANE_LIMIT - moveAmp)
        } else {
            nextX
        }

        return NeonTile(
            beatIndex = beatIndex,
            baseX = clampedBaseX,
            currentX = clampedBaseX,
            z = beatIndex * TILE_SPACING,
            halfWidth = baseHalfWidth,
            length = tileLength,
            specialType = specialType,
            moveAmplitude = moveAmp,
            moveSpeed = moveSpd,
            movePhase = rng.nextFloat() * (2f * PI.toFloat())
        )
    }

    private fun updateTilesAnimation(dt: Float) {
        for (i in 0 until tiles.size) {
            val t = tiles[i]
            if (t.specialType == TileSpecialType.MOVING && !t.isHit) {
                t.currentX = t.baseX + sin(worldTime * t.moveSpeed + t.movePhase) * t.moveAmplitude
            }
            if (t.pressDepth > 0.001f) {
                t.pressDepth = (t.pressDepth - dt * 1.55f).coerceAtLeast(0f)
            }
            if (t.rippleProgress >= 0f) {
                t.rippleProgress += dt * 2.15f
                if (t.rippleProgress >= 1f) {
                    t.rippleProgress = -1f
                }
            }
        }
    }

    private fun pruneOldTiles(currentBeat: Int) {
        while (tiles.isNotEmpty() && tiles[0].beatIndex < currentBeat - 3) {
            tiles.removeAt(0)
        }
    }

    /** Zero-allocation ring buffer append for the comet trail. */
    private fun appendTrailPoint() {
        val slot = trailRing[trailHead]
        slot.x = ballX
        slot.y = ballY + BALL_RADIUS * 0.5f
        slot.z = ballZ
        trailHead = (trailHead + 1) % TRAIL_CAPACITY
        if (trailCount < TRAIL_CAPACITY) trailCount++

        val startIdx = if (trailCount < TRAIL_CAPACITY) 0 else trailHead
        val invCount = 1f / trailCount.toFloat()
        for (i in 0 until trailCount) {
            val idx = (startIdx + i) % TRAIL_CAPACITY
            trailRing[idx].alpha = (i + 1) * invCount
        }
    }

    /** Zero-allocation particle burst using the fixed-capacity particlePool. */
    private fun spawnLandingParticles(x: Float, y: Float, z: Float, isPerfect: Boolean) {
        val count = if (isPerfect) 26 else 12
        val skinGlow = equippedBallSkin.glowColor
        val mainColor = skinGlow ?: if (isPerfect) activePalette.primaryNeon else activePalette.secondaryNeon
        val altColor = equippedBallSkin.rimColor ?: activePalette.accentGlow

        repeat(count) { idx ->
            val p = particlePool[particleCursor]
            particleCursor = (particleCursor + 1) % PARTICLE_POOL_SIZE
            val angle = (idx.toFloat() / count) * 2f * PI.toFloat() + rng.nextFloat() * 0.3f
            val speed = (if (isPerfect) 3.4f else 2.2f) + rng.nextFloat() * 3.8f
            p.active = true
            p.x = x + (rng.nextFloat() - 0.5f) * 0.4f
            p.y = y + 0.1f
            p.z = z + (rng.nextFloat() - 0.5f) * 0.4f
            p.vx = cos(angle) * speed
            p.vy = 2.8f + rng.nextFloat() * (if (isPerfect) 5.5f else 3.2f)
            p.vz = sin(angle) * speed
            p.life = 0f
            p.maxLife = 0.42f + rng.nextFloat() * 0.35f
            p.size = if (isPerfect) 0.16f + rng.nextFloat() * 0.12f else 0.11f + rng.nextFloat() * 0.08f
            p.color = if (idx % 3 == 0) altColor else mainColor
            p.isDiamond = isPerfect && idx % 2 == 0
        }
    }

    private fun updateParticles(dt: Float) {
        for (i in 0 until PARTICLE_POOL_SIZE) {
            val p = particlePool[i]
            if (!p.active) continue
            p.life += dt
            if (p.life >= p.maxLife) {
                p.active = false
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.z += p.vz * dt
                p.vy -= 13.5f * dt
            }
        }
    }

    private fun updatePopups(dt: Float) {
        var i = popups.size - 1
        while (i >= 0) {
            val pop = popups[i]
            pop.age += dt
            if (pop.age >= pop.duration) {
                popups.removeAt(i)
            }
            i--
        }
    }

    private fun updatePalms() {
        val totalSpan = PALM_COUNT_PER_SIDE * PALM_SPACING
        for (i in 0 until palmTrees.size) {
            val palm = palmTrees[i]
            if (palm.z < cameraZ - 2f) {
                palm.z += totalSpan
            }
        }
    }

    fun buildHudSnapshot(isNewHighScore: Boolean): GameHudSnapshot {
        val songLabel = when {
            selectedTrack.isCustom && customSongMeta != null -> customSongMeta!!.displayName
            selectedTrack.isEndlessMix -> audioCoordinator.activeBuiltInTrack.title
            else -> selectedTrack.title
        }
        val bpmDisplay = when {
            selectedTrack.isCustom && customSongMeta != null -> customSongMeta!!.detectedBpm
            else -> audioCoordinator.currentEffectiveBpm
        }
        return GameHudSnapshot(
            phase = phase,
            score = score,
            combo = combo,
            maxComboThisRun = maxCombo,
            perfectHits = perfectHits,
            tilesLanded = tilesLanded,
            hearts = hearts,
            maxHearts = maxHearts,
            survivalSeconds = survivalSecondsFloat.toInt(),
            currentSongTitle = songLabel,
            currentBpm = bpmDisplay,
            currentThemeName = activePalette.nameArabic,
            isNewHighScore = isNewHighScore,
            hasDraggedOnce = hasDraggedOnce,
            isDropFlashActive = screenFlashAlpha > 0.1f,
            earnedGemsThisRun = earnedGemsThisRun
        )
    }

    private fun triggerCameraShake(trauma: Float, fovKick: Float = 0f) {
        cameraShake = (cameraShake + trauma).coerceIn(0f, 1f)
        cameraFovKick = maxOf(cameraFovKick, fovKick).coerceIn(0f, 1f)
        shakeSeedPhase += 1.37f
    }

    private fun updateCameraShake(dt: Float) {
        if (cameraShake > 0f) {
            cameraShake = (cameraShake - dt * 2.35f).coerceAtLeast(0f)
        }
        if (cameraFovKick > 0f) {
            cameraFovKick = (cameraFovKick - dt * 4.2f).coerceAtLeast(0f)
        }
        val intensity = cameraShake * cameraShake
        if (intensity > 0.001f) {
            val t = worldTime + shakeSeedPhase
            val noiseX = sin(t * 54f) * 0.65f + cos(t * 91f) * 0.35f
            val noiseY = cos(t * 47f) * 0.65f + sin(t * 83f) * 0.35f
            val noiseRoll = sin(t * 39f) * 0.7f + cos(t * 71f) * 0.3f
            cameraShakeOffsetX = noiseX * intensity * 26f
            cameraShakeOffsetY = noiseY * intensity * 20f
            cameraShakeRollDeg = noiseRoll * intensity * 2.4f
        } else {
            cameraShakeOffsetX = 0f
            cameraShakeOffsetY = 0f
            cameraShakeRollDeg = 0f
        }
    }

    private fun smoothStep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }
}
