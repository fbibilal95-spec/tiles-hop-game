package com.example.ui.renderer

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.data.BallVisualEffect
import com.example.data.NeonThemePalette
import com.example.game.NeonPalmTree
import com.example.game.NeonTile
import com.example.game.RhythmWorldEngine
import com.example.game.TileSpecialType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Memory-optimized 60/120 FPS 3D Perspective Neon Canvas Renderer.
 * Uses pre-allocated scratch projection structs, quantized Stroke LUTs, cached radial/linear
 * Brush instances, in-place palm sorting, and ball squash/stretch + banking VFX to achieve
 * zero per-frame heap allocations inside draw loops.
 */
class Neon3DRenderer {

    private class ScratchPoint(
        var sx: Float = 0f,
        var sy: Float = 0f,
        var scale: Float = 0f,
        var relZ: Float = 0f
    )

    // Pre-allocated reusable scratch points (zero heap allocations inside draw loops)
    private val pFL = ScratchPoint()
    private val pFR = ScratchPoint()
    private val pBR = ScratchPoint()
    private val pBL = ScratchPoint()
    private val pFLBot = ScratchPoint()
    private val pFRBot = ScratchPoint()
    private val pR1 = ScratchPoint()
    private val pR2 = ScratchPoint()
    private val pR3 = ScratchPoint()
    private val pR4 = ScratchPoint()
    private val pD1 = ScratchPoint()
    private val pD2 = ScratchPoint()
    private val pD3 = ScratchPoint()
    private val pD4 = ScratchPoint()
    private val pOrb = ScratchPoint()
    private val pPalmBase = ScratchPoint()
    private val pPalmMid = ScratchPoint()
    private val pPalmTop = ScratchPoint()
    private val pPalmRef = ScratchPoint()
    private val pRailNear = ScratchPoint()
    private val pRailFar = ScratchPoint()
    private val pTrailPrev = ScratchPoint()
    private val pTrailCurr = ScratchPoint()
    private val pBall = ScratchPoint()
    private val pShadow = ScratchPoint()
    private val pPart = ScratchPoint()

    // Reusable paths
    private val tilePath = Path()
    private val diamondPath = Path()
    private val ripplePath = Path()
    private val mountainPath = Path()
    private val hexPath = Path()
    private val palmPath = Path()

    // Reusable palm sorting buffer & static comparator
    private val palmsSortBuffer = ArrayList<NeonPalmTree>(32)
    private val palmDepthComparator = Comparator<NeonPalmTree> { a, b -> b.z.compareTo(a.z) }

    // Hoisted constant geometry arrays
    private val mountainPeaks = floatArrayOf(
        -0.12f, 0f,
        0.04f, 118f,
        0.16f, 44f,
        0.27f, 92f,
        0.39f, 18f,
        0.50f, 8f,
        0.61f, 20f,
        0.73f, 96f,
        0.84f, 48f,
        0.96f, 124f,
        1.12f, 0f
    )
    private val pyramidIndices = intArrayOf(2, 6, 14, 18)
    private val railXs = floatArrayOf(-4.2f, -3.1f, 3.1f, 4.2f)
    private val frondAngles = floatArrayOf(-2.45f, -1.75f, -0.75f, 0.18f, 0.95f)

    // Pre-allocated Stroke lookup tables (eliminates ~220 Stroke allocations/frame)
    private val roundJoinStrokes = Array(48) { idx ->
        Stroke(width = 1f + idx * 0.6f, join = StrokeJoin.Round)
    }
    private val roundCapStrokes = Array(48) { idx ->
        Stroke(width = 1f + idx * 0.6f, cap = StrokeCap.Round)
    }
    private val plainStrokes = Array(32) { idx ->
        Stroke(width = 1f + idx * 0.5f)
    }

    private fun getRoundJoinStroke(width: Float): Stroke {
        val idx = ((width - 1f) / 0.6f).toInt().coerceIn(0, roundJoinStrokes.lastIndex)
        return roundJoinStrokes[idx]
    }

    private fun getRoundCapStroke(width: Float): Stroke {
        val idx = ((width - 1f) / 0.6f).toInt().coerceIn(0, roundCapStrokes.lastIndex)
        return roundCapStrokes[idx]
    }

    private fun getPlainStroke(width: Float): Stroke {
        val idx = ((width - 1f) * 2f).toInt().coerceIn(0, plainStrokes.lastIndex)
        return plainStrokes[idx]
    }

    private val strokeHexCore = Stroke(width = 4.2f, join = StrokeJoin.Round)
    private val strokeHexWhite = Stroke(width = 1.6f, join = StrokeJoin.Round)
    private val strokeHexInnerGlow = Stroke(width = 9f, join = StrokeJoin.Round)
    private val strokeHexInnerCore = Stroke(width = 2.6f, join = StrokeJoin.Round)
    private val strokeMountainGlow = Stroke(width = 7f, join = StrokeJoin.Round)
    private val strokeMountainCore = Stroke(width = 2.2f, join = StrokeJoin.Round)

    // Cached sky gradient brush
    private var cachedSkyBrush: Brush? = null
    private var cachedSkyTopArgb: Int = 0
    private var cachedSkyMidArgb: Int = 0
    private var cachedSkyHorizonArgb: Int = 0
    private var cachedBassBucket: Int = -1
    private var cachedCanvasHeight: Float = -1f

    // Cached horizon bloom brush (drawn centered at Offset.Zero inside translate transform)
    private var cachedBloomBrush: Brush? = null
    private var cachedBloomPrimArgb: Int = 0
    private var cachedBloomAccArgb: Int = 0
    private var cachedBloomBassBucket: Int = -1
    private var cachedBloomMidBucket: Int = -1
    private var cachedBloomRadBucket: Int = -1

    // Cached ball radial brushes (drawn centered at Offset.Zero inside translate transform)
    private var cachedBallBloomBrush: Brush? = null
    private var cachedBallGlowArgb: Int = 0
    private var cachedBallRimArgb: Int = 0
    private var cachedBallBassBucket: Int = -1
    private var cachedBallRadBucket: Int = -1

    private var cachedBallBodyBrush: Brush? = null
    private var cachedBodyCoreArgb: Int = 0
    private var cachedBodyGlowArgb: Int = 0
    private var cachedBodyRimArgb: Int = 0
    private var cachedBodyRadBucket: Int = -1

    // Cached screen flash brush
    private var cachedFlashBrush: Brush? = null
    private var cachedFlashArgb: Int = 0
    private var cachedFlashAlphaBucket: Int = -1
    private var cachedFlashW: Float = -1f
    private var cachedFlashH: Float = -1f

    // Frame projection parameters
    private var frameW = 0f
    private var frameHorizonY = 0f
    private var frameFov = 0f
    private var frameCamX = 0f
    private var frameCamY = 0f
    private var frameCamZ = 0f
    private var frameShakeX = 0f
    private var frameShakeY = 0f

    // Dual-pass crisp glow text paints (no GPU blur mask allocations)
    private val popupGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val popupMainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val popupSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private fun projectInto(wx: Float, wy: Float, wz: Float, out: ScratchPoint): Boolean {
        val relZ = wz - frameCamZ
        if (relZ <= 0.45f) return false
        val scale = frameFov / relZ
        out.sx = frameW * 0.5f + (wx - frameCamX) * scale + frameShakeX
        out.sy = frameHorizonY + (frameCamY - wy) * scale + frameShakeY
        out.scale = scale
        out.relZ = relZ
        return true
    }

    private fun getOrBuildSkyBrush(palette: NeonThemePalette, bass: Float, height: Float): Brush {
        val topArgb = palette.skyTop.toArgb()
        val midArgb = palette.skyMid.toArgb()
        val horArgb = palette.skyHorizon.toArgb()
        val bassBucket = (bass * 12f).toInt()
        val existing = cachedSkyBrush
        if (existing != null &&
            topArgb == cachedSkyTopArgb &&
            midArgb == cachedSkyMidArgb &&
            horArgb == cachedSkyHorizonArgb &&
            bassBucket == cachedBassBucket &&
            height == cachedCanvasHeight
        ) {
            return existing
        }
        val built = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to palette.skyTop,
                0.34f to palette.skyMid,
                0.43f to palette.skyHorizon.copy(alpha = 0.65f + (bassBucket / 12f) * 0.25f),
                0.56f to palette.skyMid.copy(alpha = 0.92f),
                1.0f to palette.skyTop
            ),
            startY = 0f,
            endY = height
        )
        cachedSkyBrush = built
        cachedSkyTopArgb = topArgb
        cachedSkyMidArgb = midArgb
        cachedSkyHorizonArgb = horArgb
        cachedBassBucket = bassBucket
        cachedCanvasHeight = height
        return built
    }

    private fun getOrBuildHorizonBloomBrush(
        palette: NeonThemePalette,
        bass: Float,
        mid: Float,
        radius: Float
    ): Brush {
        val pArgb = palette.primaryNeon.toArgb()
        val aArgb = palette.accentGlow.toArgb()
        val bBucket = (bass * 12f).toInt()
        val mBucket = (mid * 10f).toInt()
        val rBucket = (radius / 8f).toInt().coerceAtLeast(1)
        val existing = cachedBloomBrush
        if (existing != null &&
            pArgb == cachedBloomPrimArgb &&
            aArgb == cachedBloomAccArgb &&
            bBucket == cachedBloomBassBucket &&
            mBucket == cachedBloomMidBucket &&
            rBucket == cachedBloomRadBucket
        ) {
            return existing
        }
        val built = Brush.radialGradient(
            colors = listOf(
                palette.primaryNeon.copy(alpha = 0.34f + (bBucket / 12f) * 0.28f),
                palette.accentGlow.copy(alpha = 0.14f + (mBucket / 10f) * 0.12f),
                Color.Transparent
            ),
            center = Offset.Zero,
            radius = rBucket * 8f
        )
        cachedBloomBrush = built
        cachedBloomPrimArgb = pArgb
        cachedBloomAccArgb = aArgb
        cachedBloomBassBucket = bBucket
        cachedBloomMidBucket = mBucket
        cachedBloomRadBucket = rBucket
        return built
    }

    private fun getOrBuildBallBloomBrush(
        ballGlow: Color,
        ballRim: Color,
        bass: Float,
        radius: Float
    ): Brush {
        val gArgb = ballGlow.toArgb()
        val rArgb = ballRim.toArgb()
        val bBucket = (bass * 12f).toInt()
        val rBucket = (radius / 2f).toInt().coerceAtLeast(2)
        val existing = cachedBallBloomBrush
        if (existing != null &&
            gArgb == cachedBallGlowArgb &&
            rArgb == cachedBallRimArgb &&
            bBucket == cachedBallBassBucket &&
            rBucket == cachedBallRadBucket
        ) {
            return existing
        }
        val rad = rBucket * 2f * 2.55f
        val built = Brush.radialGradient(
            colors = listOf(
                ballGlow.copy(alpha = 0.68f + (bBucket / 12f) * 0.25f),
                ballRim.copy(alpha = 0.28f),
                Color.Transparent
            ),
            center = Offset.Zero,
            radius = rad
        )
        cachedBallBloomBrush = built
        cachedBallGlowArgb = gArgb
        cachedBallRimArgb = rArgb
        cachedBallBassBucket = bBucket
        cachedBallRadBucket = rBucket
        return built
    }

    private fun getOrBuildBallBodyBrush(
        ballCore: Color,
        ballGlow: Color,
        ballRim: Color,
        radius: Float
    ): Brush {
        val cArgb = ballCore.toArgb()
        val gArgb = ballGlow.toArgb()
        val rArgb = ballRim.toArgb()
        val rBucket = (radius / 2f).toInt().coerceAtLeast(2)
        val existing = cachedBallBodyBrush
        if (existing != null &&
            cArgb == cachedBodyCoreArgb &&
            gArgb == cachedBodyGlowArgb &&
            rArgb == cachedBodyRimArgb &&
            rBucket == cachedBodyRadBucket
        ) {
            return existing
        }
        val r = rBucket * 2f
        val built = Brush.radialGradient(
            colors = listOf(Color.White, ballCore, ballGlow, ballRim),
            center = Offset(-r * 0.28f, -r * 0.30f),
            radius = r * 1.35f
        )
        cachedBallBodyBrush = built
        cachedBodyCoreArgb = cArgb
        cachedBodyGlowArgb = gArgb
        cachedBodyRimArgb = rArgb
        cachedBodyRadBucket = rBucket
        return built
    }

    private fun getOrBuildFlashBrush(flashColor: Color, alpha: Float, w: Float, h: Float): Brush {
        val cArgb = flashColor.toArgb()
        val aBucket = (alpha * 24f).toInt()
        val existing = cachedFlashBrush
        if (existing != null &&
            cArgb == cachedFlashArgb &&
            aBucket == cachedFlashAlphaBucket &&
            w == cachedFlashW &&
            h == cachedFlashH
        ) {
            return existing
        }
        val built = Brush.radialGradient(
            colors = listOf(
                Color.Transparent,
                flashColor.copy(alpha = (aBucket / 24f) * 0.75f)
            ),
            center = Offset(w * 0.5f, h * 0.5f),
            radius = maxOf(w, h) * 0.72f
        )
        cachedFlashBrush = built
        cachedFlashArgb = cArgb
        cachedFlashAlphaBucket = aBucket
        cachedFlashW = w
        cachedFlashH = h
        return built
    }

    fun DrawScope.renderWorld(engine: RhythmWorldEngine) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return

        val palette = engine.activePalette
        val bass = engine.bassEnergy
        val mid = engine.midEnergy
        val horizonY = h * 0.39f
        val fov = minOf(w, h) * (0.98f + engine.cameraFovKick * 0.06f)

        val shakeX = engine.cameraShakeOffsetX
        val shakeY = engine.cameraShakeOffsetY
        val rollDeg = engine.cameraShakeRollDeg
        val shakeZoom = 1f + engine.cameraShake * engine.cameraShake * 0.045f + engine.cameraFovKick * 0.025f

        frameW = w
        frameHorizonY = horizonY
        frameFov = fov
        frameCamX = engine.cameraX
        frameCamY = 3.9f + engine.cameraYOffset + bass * 0.12f
        frameCamZ = engine.cameraZ
        frameShakeX = shakeX
        frameShakeY = shakeY

        // 1. Cached Sky Fill
        drawRect(brush = getOrBuildSkyBrush(palette, bass, h))

        // Multi-axis Camera Shake roll & FOV punch around screen center
        withTransform({
            if (rollDeg != 0f) {
                rotate(degrees = rollDeg, pivot = Offset(w * 0.5f, h * 0.5f))
            }
            if (shakeZoom > 1.0005f) {
                scale(scaleX = shakeZoom, scaleY = shakeZoom, pivot = Offset(w * 0.5f, h * 0.5f))
            }
        }) {
            val bloomX = w * 0.5f + shakeX * 0.5f
            val bloomY = horizonY + shakeY * 0.5f
            val bloomRadius = w * (0.58f + bass * 0.14f)
            withTransform({ translate(bloomX, bloomY) }) {
                drawCircle(
                    brush = getOrBuildHorizonBloomBrush(palette, bass, mid, bloomRadius),
                    radius = bloomRadius,
                    center = Offset.Zero
                )
            }

            // 2. Twinkling Starfield
            val stars = engine.stars
            val starShakeX = shakeX * 0.28f
            val starShakeY = shakeY * 0.28f
            for (i in 0 until stars.size) {
                val s = stars[i]
                val twinkle = 0.35f + 0.65f * ((sin(engine.worldTime * s.twinkleSpeed + s.phase) + 1f) * 0.5f)
                drawCircle(
                    color = Color.White.copy(alpha = twinkle * 0.85f),
                    radius = s.size,
                    center = Offset(s.normX * w + starShakeX, s.normY * h + starShakeY)
                )
            }

            // 3. Pulsing Neon Hexagon Audio Visualizer
            drawNeonHexagonVisualizer(
                centerX = w * 0.5f - frameCamX * 14f + shakeX * 0.55f,
                centerY = horizonY - h * 0.085f + shakeY * 0.55f,
                baseRadius = minOf(w, h) * 0.155f,
                rotation = engine.hexagonRotation,
                bass = bass,
                mid = mid,
                palette = palette
            )

            // 4. Digital Wireframe Mountains & Cyber Pyramids
            drawDigitalMountains(w, horizonY + shakeY * 0.65f, frameCamX - shakeX * 0.025f, bass, palette)

            // 5. Perspective Horizon Grid & Track Light Rails
            drawHorizonGrid(h, horizonY, bass, palette)

            // 6. Symmetrical Neon Palm Trees (in-place sorted far -> near)
            palmsSortBuffer.clear()
            palmsSortBuffer.addAll(engine.palmTrees)
            palmsSortBuffer.sortWith(palmDepthComparator)
            for (i in 0 until palmsSortBuffer.size) {
                val palm = palmsSortBuffer[i]
                if (palm.z > frameCamZ + 1.5f && palm.z < frameCamZ + 125f) {
                    drawNeonPalmTree(palm, bass, palette)
                }
            }

            // 7. Glassmorphic Neon Tiles with Center Diamonds & Shockwave Ripples
            val tiles = engine.tiles
            for (i in tiles.size - 1 downTo 0) {
                val tile = tiles[i]
                if (tile.z < frameCamZ + 1.2f || tile.z > frameCamZ + 120f) continue
                drawGlassNeonTile(tile, engine.worldTime, bass, palette)
            }

            // 8. Glowing Curved Comet Trail
            drawCometTrail(engine, palette)

            // 9. 3D Neon Energy Ball (with squash/stretch, lateral banking & VIP Skin VFX)
            drawNeonBall(engine, palette)

            // 10. 3D Particle Bursts
            drawParticles(engine)
        }

        // 11. Floating "PERFECT" / "GOOD" / "BEAT DROP!" Callouts
        drawFloatingPopups(engine, w, h)

        // 12. Beat Drop / Hit Edge Flash Overlay
        if (engine.screenFlashAlpha > 0.01f) {
            drawRect(brush = getOrBuildFlashBrush(engine.screenFlashColor, engine.screenFlashAlpha, w, h))
        }
    }

    private fun DrawScope.drawNeonHexagonVisualizer(
        centerX: Float,
        centerY: Float,
        baseRadius: Float,
        rotation: Float,
        bass: Float,
        mid: Float,
        palette: NeonThemePalette
    ) {
        val pulseRadius = baseRadius * (1f + bass * 0.34f)
        val innerRadius = pulseRadius * (0.68f + mid * 0.14f)

        val barCount = 32
        val primaryBarColor = palette.primaryNeon.copy(alpha = 0.65f + bass * 0.35f)
        val accentBarColor = palette.accentGlow.copy(alpha = 0.55f + mid * 0.35f)
        val twoPi = 2f * PI.toFloat()
        for (i in 0 until barCount) {
            val angle = rotation * 0.5f + (i.toFloat() / barCount) * twoPi
            val wave = abs(sin(angle * 3f + rotation * 2.5f))
            val barLen = 8f + (bass * 36f + mid * 22f) * (0.35f + 0.65f * wave)
            val r0 = pulseRadius * 1.04f
            val r1 = r0 + barLen
            val c = cos(angle)
            val s = sin(angle)
            drawLine(
                color = if (i and 1 == 0) primaryBarColor else accentBarColor,
                start = Offset(centerX + c * r0, centerY + s * r0),
                end = Offset(centerX + c * r1, centerY + s * r1),
                strokeWidth = 3.2f,
                cap = StrokeCap.Round
            )
        }

        fun buildHex(radius: Float, angleOffset: Float) {
            hexPath.reset()
            val step = PI.toFloat() / 3f
            for (v in 0 until 6) {
                val a = angleOffset + v * step
                val px = centerX + cos(a) * radius
                val py = centerY + sin(a) * radius
                if (v == 0) hexPath.moveTo(px, py) else hexPath.lineTo(px, py)
            }
            hexPath.close()
        }

        buildHex(pulseRadius, rotation * 0.35f)
        drawPath(path = hexPath, color = palette.primaryNeon.copy(alpha = 0.14f + bass * 0.18f))
        drawPath(
            path = hexPath,
            color = palette.primaryNeon.copy(alpha = 0.25f + bass * 0.25f),
            style = getRoundJoinStroke(14f + bass * 10f)
        )
        drawPath(path = hexPath, color = palette.primaryNeon.copy(alpha = 0.9f), style = strokeHexCore)
        drawPath(path = hexPath, color = Color.White.copy(alpha = 0.85f), style = strokeHexWhite)

        buildHex(innerRadius, -rotation * 0.65f + 0.52f)
        drawPath(path = hexPath, color = palette.secondaryNeon.copy(alpha = 0.24f), style = strokeHexInnerGlow)
        drawPath(path = hexPath, color = palette.secondaryNeon.copy(alpha = 0.9f), style = strokeHexInnerCore)
    }

    private fun DrawScope.drawDigitalMountains(
        w: Float,
        horizonY: Float,
        camX: Float,
        bass: Float,
        palette: NeonThemePalette
    ) {
        val parallax = -camX * 20f
        val peakHeightScale = 1f + bass * 0.18f

        mountainPath.reset()
        mountainPath.moveTo(mountainPeaks[0] * w + parallax, horizonY)
        var i = 0
        while (i < mountainPeaks.size) {
            val px = mountainPeaks[i] * w + parallax
            val py = horizonY - mountainPeaks[i + 1] * peakHeightScale
            mountainPath.lineTo(px, py)
            i += 2
        }
        mountainPath.lineTo(w * 1.2f, horizonY + 8f)
        mountainPath.lineTo(-w * 0.2f, horizonY + 8f)
        mountainPath.close()

        drawPath(path = mountainPath, color = palette.skyMid.copy(alpha = 0.94f))
        drawPath(path = mountainPath, color = palette.mountainLine.copy(alpha = 0.25f), style = strokeMountainGlow)
        drawPath(path = mountainPath, color = palette.mountainLine.copy(alpha = 0.85f), style = strokeMountainCore)

        val ribColor = palette.mountainLine.copy(alpha = 0.5f)
        for (idx in pyramidIndices) {
            val tipX = mountainPeaks[idx] * w + parallax
            val tipY = horizonY - mountainPeaks[idx + 1] * peakHeightScale
            drawLine(
                color = ribColor,
                start = Offset(tipX, tipY),
                end = Offset(tipX + (if (tipX < w * 0.5f) -18f else 18f), horizonY),
                strokeWidth = 1.6f
            )
        }

        drawLine(
            color = palette.primaryNeon.copy(alpha = 0.35f + bass * 0.35f),
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 10f
        )
        drawLine(
            color = Color.White.copy(alpha = 0.85f),
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 2f
        )
    }

    private fun DrawScope.drawHorizonGrid(
        h: Float,
        horizonY: Float,
        bass: Float,
        palette: NeonThemePalette
    ) {
        val gridY = -1.35f
        val lineAlpha = 0.22f + bass * 0.16f

        for (rx in railXs) {
            if (!projectInto(rx, gridY, frameCamZ + 1.8f, pRailNear)) continue
            if (!projectInto(rx, gridY, frameCamZ + 110f, pRailFar)) continue
            val isInner = abs(rx) < 3.5f
            drawLine(
                color = (if (isInner) palette.primaryNeon else palette.secondaryNeon).copy(
                    alpha = if (isInner) lineAlpha * 1.45f else lineAlpha * 0.7f
                ),
                start = Offset(pRailNear.sx, pRailNear.sy),
                end = Offset(pRailFar.sx, pRailFar.sy),
                strokeWidth = if (isInner) 2.8f else 1.5f
            )
        }

        val spacing = 5.4f
        val firstZ = (floor((frameCamZ + 2f) / spacing) + 1) * spacing
        for (i in 0 until 16) {
            val gz = firstZ + i * spacing
            if (!projectInto(-16f, gridY, gz, pRailNear)) continue
            if (!projectInto(16f, gridY, gz, pRailFar)) continue
            val fade = (1f - (gz - frameCamZ) / 100f).coerceIn(0f, 1f)
            if (pRailNear.sy > horizonY && pRailNear.sy < h + 20f) {
                drawLine(
                    color = palette.secondaryNeon.copy(alpha = fade * lineAlpha * 0.85f),
                    start = Offset(pRailNear.sx, pRailNear.sy),
                    end = Offset(pRailFar.sx, pRailFar.sy),
                    strokeWidth = 1.2f + fade * 1.4f
                )
            }
        }
    }

    private fun DrawScope.drawNeonPalmTree(
        palm: NeonPalmTree,
        bass: Float,
        palette: NeonThemePalette
    ) {
        val dist = palm.z - frameCamZ
        val fade = (1f - dist / 120f).coerceIn(0.05f, 1f)
        val baseX = palm.side * palm.xOffset
        val baseY = -1.35f

        if (!projectInto(baseX, baseY, palm.z, pPalmBase)) return
        val midX = baseX - palm.side * palm.lean * 0.45f
        val midY = baseY + palm.height * 0.52f
        if (!projectInto(midX, midY, palm.z, pPalmMid)) return

        val topX = baseX - palm.side * palm.lean
        val topY = baseY + palm.height
        if (!projectInto(topX, topY, palm.z, pPalmTop)) return

        val trunkWidth = (pPalmBase.scale * 0.22f).coerceIn(1.5f, 14f)

        if (projectInto(topX, baseY - palm.height * 0.42f, palm.z, pPalmRef)) {
            drawLine(
                color = palette.palmTrunk.copy(alpha = fade * 0.16f),
                start = Offset(pPalmBase.sx, pPalmBase.sy),
                end = Offset(pPalmRef.sx, pPalmRef.sy),
                strokeWidth = trunkWidth * 0.9f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = palette.palmLeaf.copy(alpha = fade * 0.14f),
                radius = (pPalmTop.scale * 1.45f).coerceIn(4f, 65f),
                center = Offset(pPalmRef.sx, pPalmRef.sy)
            )
        }

        palmPath.reset()
        palmPath.moveTo(pPalmBase.sx, pPalmBase.sy)
        palmPath.quadraticTo(pPalmMid.sx, pPalmMid.sy, pPalmTop.sx, pPalmTop.sy)
        drawPath(
            path = palmPath,
            color = palette.palmTrunk.copy(alpha = fade * (0.28f + bass * 0.15f)),
            style = getRoundCapStroke(trunkWidth * 2.4f)
        )
        drawPath(
            path = palmPath,
            color = palette.palmTrunk.copy(alpha = fade * 0.95f),
            style = getRoundCapStroke(trunkWidth)
        )

        val frondRadius = pPalmTop.scale * (2.15f + bass * 0.16f)
        val leafStroke = (pPalmTop.scale * 0.11f).coerceIn(1.2f, 6.5f)
        val leafGlowStroke = getRoundCapStroke(leafStroke * 2.6f)
        val leafCoreStroke = getRoundCapStroke(leafStroke)
        val leafGlowColor = palette.palmLeaf.copy(alpha = fade * 0.26f)
        val leafCoreColor = palette.palmLeaf.copy(alpha = fade * 0.92f)

        for (a in frondAngles) {
            val angle = if (palm.side < 0f) a else (PI.toFloat() - a)
            val endX = pPalmTop.sx + cos(angle) * frondRadius
            val endY = pPalmTop.sy + sin(angle) * frondRadius * 0.62f + frondRadius * 0.28f
            val ctrlX = (pPalmTop.sx + endX) * 0.5f
            val ctrlY = minOf(pPalmTop.sy, endY) - frondRadius * 0.34f

            palmPath.reset()
            palmPath.moveTo(pPalmTop.sx, pPalmTop.sy)
            palmPath.quadraticTo(ctrlX, ctrlY, endX, endY)

            drawPath(path = palmPath, color = leafGlowColor, style = leafGlowStroke)
            drawPath(path = palmPath, color = leafCoreColor, style = leafCoreStroke)
        }
    }

    private fun DrawScope.drawGlassNeonTile(
        tile: NeonTile,
        worldTime: Float,
        bass: Float,
        palette: NeonThemePalette
    ) {
        val yTop = -tile.pressDepth
        val yBot = yTop - 0.26f
        val halfW = tile.halfWidth
        val halfL = tile.length * 0.5f
        val cx = tile.currentX
        val cz = tile.z

        if (!projectInto(cx - halfW, yTop, cz - halfL, pFL)) return
        if (!projectInto(cx + halfW, yTop, cz - halfL, pFR)) return
        if (!projectInto(cx + halfW, yTop, cz + halfL, pBR)) return
        if (!projectInto(cx - halfW, yTop, cz + halfL, pBL)) return

        val hasBot = projectInto(cx - halfW, yBot, cz - halfL, pFLBot) &&
            projectInto(cx + halfW, yBot, cz - halfL, pFRBot)

        val distFade = (1f - (pFL.relZ / 120f)).coerceIn(0.12f, 1f)

        val edgeColor = when {
            tile.isPerfectHit -> Color.White
            tile.specialType == TileSpecialType.BONUS_DIAMOND -> Color(0xFFFFD166)
            tile.specialType == TileSpecialType.SHIELD_HEART -> Color(0xFF00FF9D)
            tile.specialType == TileSpecialType.MOVING -> palette.accentGlow
            tile.beatSpanFromPrev <= 0.65f -> palette.secondaryNeon
            else -> palette.primaryNeon
        }

        // Expanding 3D Shockwave Ripple Ring
        if (tile.rippleProgress >= 0f) {
            val r = tile.rippleProgress
            val expand = 1f + r * 1.45f
            val rAlpha = (1f - r) * (1f - r) * 0.92f
            if (projectInto(cx - halfW * expand, yTop + 0.03f, cz - halfL * expand, pR1) &&
                projectInto(cx + halfW * expand, yTop + 0.03f, cz - halfL * expand, pR2) &&
                projectInto(cx + halfW * expand, yTop + 0.03f, cz + halfL * expand, pR3) &&
                projectInto(cx - halfW * expand, yTop + 0.03f, cz + halfL * expand, pR4)
            ) {
                ripplePath.reset()
                ripplePath.moveTo(pR1.sx, pR1.sy)
                ripplePath.lineTo(pR2.sx, pR2.sy)
                ripplePath.lineTo(pR3.sx, pR3.sy)
                ripplePath.lineTo(pR4.sx, pR4.sy)
                ripplePath.close()

                drawPath(
                    path = ripplePath,
                    color = edgeColor.copy(alpha = rAlpha * 0.4f),
                    style = getRoundJoinStroke(10f * (1f - r) + 2f)
                )
                drawPath(
                    path = ripplePath,
                    color = Color.White.copy(alpha = rAlpha),
                    style = getRoundJoinStroke(3.5f * (1f - r) + 1f)
                )
            }
        }

        // Front 3D bevel slab face
        if (hasBot) {
            tilePath.reset()
            tilePath.moveTo(pFL.sx, pFL.sy)
            tilePath.lineTo(pFR.sx, pFR.sy)
            tilePath.lineTo(pFRBot.sx, pFRBot.sy)
            tilePath.lineTo(pFLBot.sx, pFLBot.sy)
            tilePath.close()
            drawPath(path = tilePath, color = edgeColor.copy(alpha = distFade * 0.42f))
        }

        // Main Translucent Glass Top Face
        tilePath.reset()
        tilePath.moveTo(pFL.sx, pFL.sy)
        tilePath.lineTo(pFR.sx, pFR.sy)
        tilePath.lineTo(pBR.sx, pBR.sy)
        tilePath.lineTo(pBL.sx, pBL.sy)
        tilePath.close()

        drawPath(
            path = tilePath,
            color = if (tile.isHit) edgeColor.copy(alpha = distFade * 0.44f)
            else palette.tileFill.copy(alpha = distFade * 0.78f)
        )

        drawPath(
            path = tilePath,
            color = Color.White.copy(alpha = distFade * (if (tile.isHit) 0.16f else 0.07f))
        )

        val glowWidth = (pFL.scale * 0.14f).coerceIn(2f, 11f)
        val coreWidth = (pFL.scale * 0.045f).coerceIn(1.2f, 3.8f)
        drawPath(
            path = tilePath,
            color = edgeColor.copy(alpha = distFade * (0.28f + bass * 0.22f)),
            style = getRoundJoinStroke(glowWidth)
        )
        drawPath(
            path = tilePath,
            color = edgeColor.copy(alpha = distFade * 0.96f),
            style = getRoundJoinStroke(coreWidth)
        )

        // Center Glowing Diamond
        val dPulse = 1f + bass * 0.24f + if (tile.isPerfectHit) 0.35f else 0f
        val dw = halfW * 0.34f * dPulse
        val dl = halfL * 0.42f * dPulse
        if (projectInto(cx, yTop + 0.02f, cz - dl, pD1) &&
            projectInto(cx + dw, yTop + 0.02f, cz, pD2) &&
            projectInto(cx, yTop + 0.02f, cz + dl, pD3) &&
            projectInto(cx - dw, yTop + 0.02f, cz, pD4)
        ) {
            diamondPath.reset()
            diamondPath.moveTo(pD1.sx, pD1.sy)
            diamondPath.lineTo(pD2.sx, pD2.sy)
            diamondPath.lineTo(pD3.sx, pD3.sy)
            diamondPath.lineTo(pD4.sx, pD4.sy)
            diamondPath.close()

            val diamondColor = when {
                tile.specialType == TileSpecialType.BONUS_DIAMOND -> Color(0xFFFFD166)
                tile.specialType == TileSpecialType.SHIELD_HEART -> Color(0xFF00FF9D)
                tile.isPerfectHit -> Color.White
                else -> palette.secondaryNeon
            }
            drawPath(
                path = diamondPath,
                color = diamondColor.copy(alpha = distFade * (if (tile.isHit) 0.95f else 0.72f))
            )
            drawPath(
                path = diamondPath,
                color = Color.White.copy(alpha = distFade * 0.9f),
                style = getRoundJoinStroke((coreWidth * 0.7f).coerceAtLeast(1f))
            )
        }

        // Hovering Shield / Heart or Bonus Star Orb
        if (!tile.pickupCollected && (tile.specialType == TileSpecialType.SHIELD_HEART || tile.specialType == TileSpecialType.BONUS_DIAMOND)) {
            val hoverY = yTop + 0.95f + sin(worldTime * 4.5f + tile.beatIndex) * 0.22f
            if (projectInto(cx, hoverY, cz, pOrb)) {
                val orbR = (pOrb.scale * 0.36f).coerceIn(4f, 26f)
                val orbColor = if (tile.specialType == TileSpecialType.SHIELD_HEART) Color(0xFF00FF9D) else Color(0xFFFFD166)
                val orbCenter = Offset(pOrb.sx, pOrb.sy)
                drawCircle(color = orbColor.copy(alpha = 0.28f), radius = orbR * 1.9f, center = orbCenter)
                drawCircle(color = orbColor.copy(alpha = 0.85f), radius = orbR * 0.9f, center = orbCenter)
                drawCircle(color = Color.White, radius = orbR * 0.45f, center = orbCenter)
            }
        }
    }

    private fun DrawScope.drawCometTrail(
        engine: RhythmWorldEngine,
        palette: NeonThemePalette
    ) {
        val count = engine.trailCount
        if (count < 2) return

        val skin = engine.equippedBallSkin
        val glowColor = skin.glowColor ?: palette.ballGlow
        val coreColor = skin.coreColor ?: palette.ballCore
        val cap = RhythmWorldEngine.TRAIL_CAPACITY
        val startIdx = if (count < cap) 0 else engine.trailHead

        var hasPrev = false
        for (i in 0 until count) {
            val tp = engine.trailRing[(startIdx + i) % cap]
            if (projectInto(tp.x, tp.y, tp.z, pTrailCurr)) {
                if (hasPrev) {
                    val t = tp.alpha
                    val width = (pTrailCurr.scale * 0.56f * t).coerceIn(2f, 44f)
                    val startOff = Offset(pTrailPrev.sx, pTrailPrev.sy)
                    val endOff = Offset(pTrailCurr.sx, pTrailCurr.sy)
                    drawLine(
                        color = glowColor.copy(alpha = t * t * 0.34f),
                        start = startOff,
                        end = endOff,
                        strokeWidth = width * 1.9f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = coreColor.copy(alpha = t * t * 0.85f),
                        start = startOff,
                        end = endOff,
                        strokeWidth = width * 0.62f,
                        cap = StrokeCap.Round
                    )
                }
                pTrailPrev.sx = pTrailCurr.sx
                pTrailPrev.sy = pTrailCurr.sy
                pTrailPrev.scale = pTrailCurr.scale
                hasPrev = true
            } else {
                hasPrev = false
            }
        }
    }

    private fun DrawScope.drawNeonBall(
        engine: RhythmWorldEngine,
        palette: NeonThemePalette
    ) {
        val skin = engine.equippedBallSkin
        val ballCore = skin.coreColor ?: palette.ballCore
        val ballGlow = skin.glowColor ?: palette.ballGlow
        val ballRim = skin.rimColor ?: palette.secondaryNeon

        if (!engine.isFalling && projectInto(engine.ballX, 0.02f, engine.ballZ, pShadow)) {
            val heightRatio = (1f - engine.ballY / (RhythmWorldEngine.JUMP_HEIGHT * 1.25f)).coerceIn(0.25f, 1f)
            val sr = (pShadow.scale * RhythmWorldEngine.BALL_RADIUS * heightRatio * 1.15f).coerceIn(4f, 46f)
            drawCircle(
                color = ballGlow.copy(alpha = 0.32f * heightRatio),
                radius = sr,
                center = Offset(pShadow.sx, pShadow.sy)
            )
        }

        if (!projectInto(engine.ballX, engine.ballY + RhythmWorldEngine.BALL_RADIUS, engine.ballZ, pBall)) return
        val r = (pBall.scale * RhythmWorldEngine.BALL_RADIUS).coerceIn(8f, 64f)
        val cx = pBall.sx
        val cy = pBall.sy
        val squashY = engine.ballSquashY.coerceIn(0.68f, 1.18f)
        val squashX = (2f - squashY).coerceIn(0.84f, 1.32f)

        withTransform({
            translate(left = cx, top = cy)
            if (abs(engine.ballBankAngleDeg) > 0.2f) {
                rotate(degrees = engine.ballBankAngleDeg, pivot = Offset.Zero)
            }
            if (abs(squashY - 1f) > 0.005f) {
                scale(scaleX = squashX, scaleY = squashY, pivot = Offset.Zero)
            }
        }) {
            // Wide outer neon bloom (cached Brush centered at Offset.Zero)
            drawCircle(
                brush = getOrBuildBallBloomBrush(ballGlow, ballRim, engine.bassEnergy, r),
                radius = r * 2.55f,
                center = Offset.Zero
            )

            // VIP Skin Aura Behind Ball
            when (skin.effect) {
                BallVisualEffect.SOLAR_CORONA -> {
                    val spin = engine.worldTime * 3.2f
                    val flareStroke = (r * 0.14f).coerceAtLeast(2.2f)
                    for (i in 0 until 8) {
                        val a = spin + i * (PI.toFloat() / 4f)
                        val flareLen = r * (1.35f + 0.35f * sin(engine.worldTime * 9f + i) + engine.bassEnergy * 0.35f)
                        val ca = cos(a)
                        val sa = sin(a)
                        drawLine(
                            color = Color(0xFFFFD166).copy(alpha = 0.85f),
                            start = Offset(ca * r * 0.8f, sa * r * 0.8f),
                            end = Offset(ca * flareLen, sa * flareLen),
                            strokeWidth = flareStroke,
                            cap = StrokeCap.Round
                        )
                    }
                }
                BallVisualEffect.EMERALD_DRAGON_AURA -> {
                    val auraR = r * (1.42f + engine.bassEnergy * 0.28f)
                    diamondPath.reset()
                    diamondPath.moveTo(0f, -auraR)
                    diamondPath.lineTo(auraR, 0f)
                    diamondPath.lineTo(0f, auraR)
                    diamondPath.lineTo(-auraR, 0f)
                    diamondPath.close()
                    drawPath(
                        path = diamondPath,
                        color = Color(0xFF00FF9D).copy(alpha = 0.72f),
                        style = getRoundJoinStroke((r * 0.12f).coerceAtLeast(2f))
                    )
                }
                else -> Unit
            }

            // 3D Lit Sphere Body (cached Brush centered at Offset.Zero)
            drawCircle(
                brush = getOrBuildBallBodyBrush(ballCore, ballGlow, ballRim, r),
                radius = r,
                center = Offset.Zero
            )

            // Crisp neon equatorial rim
            drawCircle(
                color = Color.White.copy(alpha = 0.75f),
                radius = r * 0.96f,
                center = Offset.Zero,
                style = getPlainStroke((r * 0.08f).coerceAtLeast(1.5f))
            )

            // VIP Skin Foreground Orbital Rings
            when (skin.effect) {
                BallVisualEffect.CYBER_PRISM_RINGS -> {
                    val deg = (engine.worldTime * 110f) % 360f
                    withTransform({ rotate(degrees = deg, pivot = Offset.Zero) }) {
                        drawOval(
                            color = Color(0xFF00F5FF).copy(alpha = 0.9f),
                            topLeft = Offset(-r * 1.48f, -r * 0.48f),
                            size = Size(r * 2.96f, r * 0.96f),
                            style = getPlainStroke((r * 0.1f).coerceAtLeast(2f))
                        )
                    }
                    withTransform({ rotate(degrees = -deg * 1.25f + 60f, pivot = Offset.Zero) }) {
                        drawOval(
                            color = Color(0xFFFF1E8E).copy(alpha = 0.9f),
                            topLeft = Offset(-r * 1.42f, -r * 0.44f),
                            size = Size(r * 2.84f, r * 0.88f),
                            style = getPlainStroke((r * 0.09f).coerceAtLeast(1.8f))
                        )
                    }
                }
                BallVisualEffect.STARLIGHT_HALO -> {
                    drawCircle(
                        color = Color(0xFF00F5FF).copy(alpha = 0.65f + engine.bassEnergy * 0.3f),
                        radius = r * (1.28f + engine.bassEnergy * 0.14f),
                        center = Offset.Zero,
                        style = getPlainStroke((r * 0.09f).coerceAtLeast(1.6f))
                    )
                }
                else -> Unit
            }
        }
    }

    private fun DrawScope.drawParticles(engine: RhythmWorldEngine) {
        val pool = engine.particlePool
        for (i in 0 until pool.size) {
            val p = pool[i]
            if (!p.active) continue
            if (!projectInto(p.x, p.y, p.z, pPart)) continue
            val lifeFrac = 1f - (p.life / p.maxLife).coerceIn(0f, 1f)
            val rad = (pPart.scale * p.size * lifeFrac).coerceIn(1.5f, 18f)
            val center = Offset(pPart.sx, pPart.sy)

            drawCircle(color = p.color.copy(alpha = lifeFrac * 0.42f), radius = rad * 2.0f, center = center)
            if (p.isDiamond) {
                diamondPath.reset()
                diamondPath.moveTo(pPart.sx, pPart.sy - rad * 1.3f)
                diamondPath.lineTo(pPart.sx + rad, pPart.sy)
                diamondPath.lineTo(pPart.sx, pPart.sy + rad * 1.3f)
                diamondPath.lineTo(pPart.sx - rad, pPart.sy)
                diamondPath.close()
                drawPath(path = diamondPath, color = Color.White.copy(alpha = lifeFrac))
            } else {
                drawCircle(color = Color.White.copy(alpha = lifeFrac), radius = rad * 0.75f, center = center)
            }
        }
    }

    private fun DrawScope.drawFloatingPopups(
        engine: RhythmWorldEngine,
        w: Float,
        h: Float
    ) {
        val popups = engine.popups
        if (popups.isEmpty()) return
        drawIntoCanvas { canvas ->
            val nativeCanvas = canvas.nativeCanvas
            for (i in 0 until popups.size) {
                val pop = popups[i]
                val progress = (pop.age / pop.duration).coerceIn(0f, 1f)
                val alpha = (if (progress < 0.15f) progress / 0.15f else (1f - (progress - 0.15f) / 0.85f)).coerceIn(0f, 1f)
                val rise = progress * (if (pop.isMajor) 130f else 95f)
                val baseY = (if (pop.isMajor) h * 0.36f else h * 0.56f) - rise
                val popScale = if (progress < 0.18f) 0.75f + (progress / 0.18f) * 0.45f else 1.2f - progress * 0.2f

                val mainSize = (if (pop.isMajor) 62f else 48f) * popScale
                popupGlowPaint.textSize = mainSize
                popupGlowPaint.strokeWidth = mainSize * 0.14f
                popupGlowPaint.color = pop.color.copy(alpha = alpha * 0.42f).toArgb()
                nativeCanvas.drawText(pop.text, w * 0.5f, baseY, popupGlowPaint)

                popupMainPaint.textSize = mainSize
                popupMainPaint.color = pop.color.copy(alpha = alpha).toArgb()
                nativeCanvas.drawText(pop.text, w * 0.5f, baseY, popupMainPaint)

                if (!pop.subText.isNullOrBlank()) {
                    val subSize = (if (pop.isMajor) 36f else 32f) * popScale
                    popupGlowPaint.textSize = subSize
                    popupGlowPaint.strokeWidth = subSize * 0.12f
                    popupGlowPaint.color = pop.color.copy(alpha = alpha * 0.35f).toArgb()
                    nativeCanvas.drawText(pop.subText, w * 0.5f, baseY + 46f * popScale, popupGlowPaint)

                    popupSubPaint.textSize = subSize
                    popupSubPaint.color = Color.White.copy(alpha = alpha).toArgb()
                    nativeCanvas.drawText(pop.subText, w * 0.5f, baseY + 46f * popScale, popupSubPaint)
                }
            }
        }
    }
}
