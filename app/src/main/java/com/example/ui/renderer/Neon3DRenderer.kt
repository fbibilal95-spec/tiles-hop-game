package com.example.ui.renderer

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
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
import com.example.data.NeonThemePalette
import com.example.game.NeonPalmTree
import com.example.game.NeonTile
import com.example.game.RhythmWorldEngine
import com.example.game.TileSpecialType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure 60 FPS 3D Perspective Neon Canvas Renderer.
 * Renders cosmic sky, twinkling stars, digital wireframe pyramids/mountains, pulsing Neon Hexagon
 * Audio Visualizer, infinite glowing horizon grid, symmetrical Neon Palm Trees with reflections,
 * depth-sorted glassmorphic tiles with glowing center diamonds & shockwave ripples,
 * glowing curved comet trail, 3D neon energy sphere, 3D particle bursts, and floating callouts.
 */
class Neon3DRenderer {

    private data class Projected(val sx: Float, val sy: Float, val scale: Float, val relZ: Float)

    private val tilePath = Path()
    private val diamondPath = Path()
    private val ripplePath = Path()
    private val mountainPath = Path()
    private val hexPath = Path()
    private val palmPath = Path()

    private val popupMainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val popupSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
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
        val camX = engine.cameraX
        val camY = 3.9f + bass * 0.12f
        val camZ = engine.cameraZ

        fun project(wx: Float, wy: Float, wz: Float): Projected? {
            val relZ = wz - camZ
            if (relZ <= 0.45f) return null
            val scale = fov / relZ
            val sx = w * 0.5f + (wx - camX) * scale + shakeX
            val sy = horizonY + (camY - wy) * scale + shakeY
            return Projected(sx, sy, scale, relZ)
        }

        // Base sky fill behind transform so camera roll/shake never reveals dark corners
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to palette.skyTop,
                    0.34f to palette.skyMid,
                    0.43f to palette.skyHorizon.copy(alpha = 0.65f + bass * 0.25f),
                    0.56f to palette.skyMid.copy(alpha = 0.92f),
                    1.0f to palette.skyTop
                )
            )
        )

        // Apply multi-axis Camera Shake roll & subtle FOV punch around screen center
        withTransform({
            if (rollDeg != 0f) {
                rotate(degrees = rollDeg, pivot = Offset(w * 0.5f, h * 0.5f))
            }
            if (shakeZoom > 1.0005f) {
                scale(scaleX = shakeZoom, scaleY = shakeZoom, pivot = Offset(w * 0.5f, h * 0.5f))
            }
        }) {
            // Horizon radial bloom behind the Neon Hexagon
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primaryNeon.copy(alpha = 0.34f + bass * 0.28f),
                        palette.accentGlow.copy(alpha = 0.14f + mid * 0.12f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f + shakeX * 0.5f, horizonY + shakeY * 0.5f),
                    radius = w * (0.58f + bass * 0.14f)
                ),
                radius = w * (0.58f + bass * 0.14f),
                center = Offset(w * 0.5f + shakeX * 0.5f, horizonY + shakeY * 0.5f)
            )

            // 2. Twinkling Starfield (subtle distant parallax shake)
            for (i in 0 until engine.stars.size) {
                val s = engine.stars[i]
                val twinkle = 0.35f + 0.65f * ((sin(engine.worldTime * s.twinkleSpeed + s.phase) + 1f) * 0.5f)
                drawCircle(
                    color = Color.White.copy(alpha = twinkle * 0.85f),
                    radius = s.size,
                    center = Offset(s.normX * w + shakeX * 0.28f, s.normY * h + shakeY * 0.28f)
                )
            }

            // 3. Background Audio Visualizer: Pulsing Neon Hexagon on Horizon!
            drawNeonHexagonVisualizer(
                centerX = w * 0.5f - camX * 14f + shakeX * 0.55f,
                centerY = horizonY - h * 0.085f + shakeY * 0.55f,
                baseRadius = minOf(w, h) * 0.155f,
                rotation = engine.hexagonRotation,
                bass = bass,
                mid = mid,
                palette = palette
            )

            // 4. Digital Wireframe Mountains & Cyber Pyramids on Horizon
            drawDigitalMountains(w, horizonY + shakeY * 0.65f, camX - shakeX * 0.025f, bass, palette)

            // 5. Perspective Horizon Cyber Grid & Track Light Rails
            drawHorizonGrid(w, h, horizonY, camX, camZ, bass, palette, ::project)

            // 6. Symmetrical Neon Palm Trees (Sorted far -> near) with Floor Reflections
            val sortedPalms = engine.palmTrees.sortedByDescending { it.z }
            for (i in 0 until sortedPalms.size) {
                val palm = sortedPalms[i]
                if (palm.z > camZ + 1.5f && palm.z < camZ + 125f) {
                    drawNeonPalmTree(palm, camZ, bass, palette, ::project)
                }
            }

            // 7. Glassmorphic Neon Tiles with Center Diamonds & Shockwave Ripples (Far -> Near)
            for (i in engine.tiles.size - 1 downTo 0) {
                val tile = engine.tiles[i]
                if (tile.z < camZ + 1.2f || tile.z > camZ + 120f) continue
                drawGlassNeonTile(tile, engine.worldTime, bass, palette, ::project)
            }

            // 8. Glowing Curved Comet Trail Behind the Ball
            drawCometTrail(engine, palette, ::project)

            // 9. 3D Neon Energy Ball (with subtle landing shadow ring on y = 0)
            drawNeonBall(engine, palette, ::project)

            // 10. 3D Particle Bursts
            drawParticles(engine, ::project)
        }

        // 11. Floating "PERFECT" / "GOOD" / "BEAT DROP!" Callouts
        drawFloatingPopups(engine, w, h)

        // 12. Beat Drop / Hit Edge Flash Overlay
        if (engine.screenFlashAlpha > 0.01f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        engine.screenFlashColor.copy(alpha = engine.screenFlashAlpha * 0.75f)
                    ),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = maxOf(w, h) * 0.72f
                )
            )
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

        // Outer radial equalizer spikes around the 6 sides (36 bars)
        val barCount = 36
        for (i in 0 until barCount) {
            val angle = rotation * 0.5f + (i.toFloat() / barCount) * (2f * PI.toFloat())
            val wave = abs(sin(angle * 3f + rotation * 2.5f))
            val barLen = (8f + (bass * 36f + mid * 22f) * (0.35f + 0.65f * wave))
            val r0 = pulseRadius * 1.04f
            val r1 = r0 + barLen
            val x0 = centerX + cos(angle) * r0
            val y0 = centerY + sin(angle) * r0
            val x1 = centerX + cos(angle) * r1
            val y1 = centerY + sin(angle) * r1
            drawLine(
                color = if (i % 2 == 0) palette.primaryNeon.copy(alpha = 0.65f + bass * 0.35f)
                else palette.accentGlow.copy(alpha = 0.55f + mid * 0.35f),
                start = Offset(x0, y0),
                end = Offset(x1, y1),
                strokeWidth = 3.2f,
                cap = StrokeCap.Round
            )
        }

        // Helper to build regular hexagon path
        fun buildHex(radius: Float, angleOffset: Float) {
            hexPath.reset()
            for (v in 0 until 6) {
                val a = angleOffset + v * (PI.toFloat() / 3f)
                val px = centerX + cos(a) * radius
                val py = centerY + sin(a) * radius
                if (v == 0) hexPath.moveTo(px, py) else hexPath.lineTo(px, py)
            }
            hexPath.close()
        }

        // Outer glowing hexagon (multi-pass neon bloom)
        buildHex(pulseRadius, rotation * 0.35f)
        drawPath(
            path = hexPath,
            color = palette.primaryNeon.copy(alpha = 0.14f + bass * 0.18f)
        )
        drawPath(
            path = hexPath,
            color = palette.primaryNeon.copy(alpha = 0.25f + bass * 0.25f),
            style = Stroke(width = 14f + bass * 10f, join = StrokeJoin.Round)
        )
        drawPath(
            path = hexPath,
            color = palette.primaryNeon.copy(alpha = 0.9f),
            style = Stroke(width = 4.2f, join = StrokeJoin.Round)
        )
        drawPath(
            path = hexPath,
            color = Color.White.copy(alpha = 0.85f),
            style = Stroke(width = 1.6f, join = StrokeJoin.Round)
        )

        // Counter-rotating inner neon hexagon
        buildHex(innerRadius, -rotation * 0.65f + 0.52f)
        drawPath(
            path = hexPath,
            color = palette.secondaryNeon.copy(alpha = 0.24f),
            style = Stroke(width = 9f, join = StrokeJoin.Round)
        )
        drawPath(
            path = hexPath,
            color = palette.secondaryNeon.copy(alpha = 0.9f),
            style = Stroke(width = 2.6f, join = StrokeJoin.Round)
        )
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

        // Left & right cyber pyramids + jagged digital peaks
        val peaks = floatArrayOf(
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

        mountainPath.reset()
        mountainPath.moveTo(peaks[0] * w + parallax, horizonY)
        var i = 0
        while (i < peaks.size) {
            val px = peaks[i] * w + parallax
            val py = horizonY - peaks[i + 1] * peakHeightScale
            mountainPath.lineTo(px, py)
            i += 2
        }
        mountainPath.lineTo(w * 1.2f, horizonY + 8f)
        mountainPath.lineTo(-w * 0.2f, horizonY + 8f)
        mountainPath.close()

        drawPath(
            path = mountainPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    palette.skyMid.copy(alpha = 0.95f),
                    palette.skyTop
                ),
                startY = horizonY - 135f,
                endY = horizonY + 10f
            )
        )

        // Glowing neon ridge outline + pyramid wireframe ribs
        drawPath(
            path = mountainPath,
            color = palette.mountainLine.copy(alpha = 0.25f),
            style = Stroke(width = 7f, join = StrokeJoin.Round)
        )
        drawPath(
            path = mountainPath,
            color = palette.mountainLine.copy(alpha = 0.85f),
            style = Stroke(width = 2.2f, join = StrokeJoin.Round)
        )

        // Wireframe center ribs on the 4 main pyramids
        val pyramidIndices = intArrayOf(2, 6, 14, 18)
        for (idx in pyramidIndices) {
            val tipX = peaks[idx] * w + parallax
            val tipY = horizonY - peaks[idx + 1] * peakHeightScale
            drawLine(
                color = palette.mountainLine.copy(alpha = 0.5f),
                start = Offset(tipX, tipY),
                end = Offset(tipX + (if (tipX < w * 0.5f) -18f else 18f), horizonY),
                strokeWidth = 1.6f
            )
        }

        // Bright Horizon Neon Laser Line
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
        w: Float,
        h: Float,
        horizonY: Float,
        camX: Float,
        camZ: Float,
        bass: Float,
        palette: NeonThemePalette,
        project: (Float, Float, Float) -> Projected?
    ) {
        val gridY = -1.35f
        val lineAlpha = 0.22f + bass * 0.16f

        // Longitudinal cyber guide rails flanking the suspended track
        val railXs = floatArrayOf(-4.2f, -3.1f, 3.1f, 4.2f)
        for (rx in railXs) {
            val pNear = project(rx, gridY, camZ + 1.8f) ?: continue
            val pFar = project(rx, gridY, camZ + 110f) ?: continue
            val isInner = abs(rx) < 3.5f
            drawLine(
                color = (if (isInner) palette.primaryNeon else palette.secondaryNeon).copy(
                    alpha = if (isInner) lineAlpha * 1.45f else lineAlpha * 0.7f
                ),
                start = Offset(pNear.sx, pNear.sy),
                end = Offset(pFar.sx, pFar.sy),
                strokeWidth = if (isInner) 2.8f else 1.5f
            )
        }

        // Scrolling horizontal cyber grid scanlines on the lower plane
        val spacing = 5.4f
        val firstZ = (kotlin.math.floor((camZ + 2f) / spacing) + 1) * spacing
        for (i in 0 until 18) {
            val gz = firstZ + i * spacing
            val pL = project(-16f, gridY, gz) ?: continue
            val pR = project(16f, gridY, gz) ?: continue
            val fade = (1f - (gz - camZ) / 100f).coerceIn(0f, 1f)
            if (pL.sy > horizonY && pL.sy < h + 20f) {
                drawLine(
                    color = palette.secondaryNeon.copy(alpha = fade * lineAlpha * 0.85f),
                    start = Offset(pL.sx, pL.sy),
                    end = Offset(pR.sx, pR.sy),
                    strokeWidth = (1.2f + fade * 1.4f)
                )
            }
        }
    }

    private fun DrawScope.drawNeonPalmTree(
        palm: NeonPalmTree,
        camZ: Float,
        bass: Float,
        palette: NeonThemePalette,
        project: (Float, Float, Float) -> Projected?
    ) {
        val dist = palm.z - camZ
        val fade = (1f - dist / 120f).coerceIn(0.05f, 1f)
        val baseX = palm.side * palm.xOffset
        val baseY = -1.35f

        val pBase = project(baseX, baseY, palm.z) ?: return
        val midX = baseX - palm.side * palm.lean * 0.45f
        val midY = baseY + palm.height * 0.52f
        val pMid = project(midX, midY, palm.z) ?: return

        val topX = baseX - palm.side * palm.lean
        val topY = baseY + palm.height
        val pTop = project(topX, topY, palm.z) ?: return

        val trunkWidth = (pBase.scale * 0.22f).coerceIn(1.5f, 14f)

        // Subtle Neon Mirror Reflection below ground plane
        val pRefTop = project(topX, baseY - palm.height * 0.42f, palm.z)
        if (pRefTop != null) {
            drawLine(
                color = palette.palmTrunk.copy(alpha = fade * 0.16f),
                start = Offset(pBase.sx, pBase.sy),
                end = Offset(pRefTop.sx, pRefTop.sy),
                strokeWidth = trunkWidth * 0.9f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = palette.palmLeaf.copy(alpha = fade * 0.14f),
                radius = (pTop.scale * 1.45f).coerceIn(4f, 65f),
                center = Offset(pRefTop.sx, pRefTop.sy)
            )
        }

        // Curved glowing palm trunk (glow pass + crisp neon core)
        palmPath.reset()
        palmPath.moveTo(pBase.sx, pBase.sy)
        palmPath.quadraticTo(pMid.sx, pMid.sy, pTop.sx, pTop.sy)
        drawPath(
            path = palmPath,
            color = palette.palmTrunk.copy(alpha = fade * (0.28f + bass * 0.15f)),
            style = Stroke(width = trunkWidth * 2.4f, cap = StrokeCap.Round)
        )
        drawPath(
            path = palmPath,
            color = palette.palmTrunk.copy(alpha = fade * 0.95f),
            style = Stroke(width = trunkWidth, cap = StrokeCap.Round)
        )

        // 5 Arched Neon Palm Fronds radiating from crown
        val frondAngles = floatArrayOf(-2.45f, -1.75f, -0.75f, 0.18f, 0.95f)
        val frondRadius = pTop.scale * (2.15f + bass * 0.16f)
        val leafStroke = (pTop.scale * 0.11f).coerceIn(1.2f, 6.5f)
        for (a in frondAngles) {
            val angle = if (palm.side < 0f) a else (PI.toFloat() - a)
            val endX = pTop.sx + cos(angle) * frondRadius
            val endY = pTop.sy + sin(angle) * frondRadius * 0.62f + frondRadius * 0.28f
            val ctrlX = (pTop.sx + endX) * 0.5f
            val ctrlY = minOf(pTop.sy, endY) - frondRadius * 0.34f

            palmPath.reset()
            palmPath.moveTo(pTop.sx, pTop.sy)
            palmPath.quadraticTo(ctrlX, ctrlY, endX, endY)

            drawPath(
                path = palmPath,
                color = palette.palmLeaf.copy(alpha = fade * 0.26f),
                style = Stroke(width = leafStroke * 2.6f, cap = StrokeCap.Round)
            )
            drawPath(
                path = palmPath,
                color = palette.palmLeaf.copy(alpha = fade * 0.92f),
                style = Stroke(width = leafStroke, cap = StrokeCap.Round)
            )
        }
    }

    private fun DrawScope.drawGlassNeonTile(
        tile: NeonTile,
        worldTime: Float,
        bass: Float,
        palette: NeonThemePalette,
        project: (Float, Float, Float) -> Projected?
    ) {
        val yTop = -tile.pressDepth
        val yBot = yTop - 0.26f
        val halfW = tile.halfWidth
        val halfL = tile.length * 0.5f
        val cx = tile.currentX
        val cz = tile.z

        // 4 top corners (FL, FR, BR, BL)
        val fl = project(cx - halfW, yTop, cz - halfL) ?: return
        val fr = project(cx + halfW, yTop, cz - halfL) ?: return
        val br = project(cx + halfW, yTop, cz + halfL) ?: return
        val bl = project(cx - halfW, yTop, cz + halfL) ?: return

        val flBot = project(cx - halfW, yBot, cz - halfL)
        val frBot = project(cx + halfW, yBot, cz - halfL)

        val distFade = (1f - (fl.relZ / 120f)).coerceIn(0.12f, 1f)

        val edgeColor = when {
            tile.isPerfectHit -> Color(0xFFFFFFFF)
            tile.specialType == TileSpecialType.BONUS_DIAMOND -> Color(0xFFFFD166)
            tile.specialType == TileSpecialType.SHIELD_HEART -> Color(0xFF00FF9D)
            tile.specialType == TileSpecialType.MOVING -> palette.accentGlow
            tile.isHit -> palette.primaryNeon
            else -> palette.primaryNeon
        }

        // Expanding 3D Shockwave Ripple Ring on Landing!
        if (tile.rippleProgress >= 0f) {
            val r = tile.rippleProgress
            val expand = 1f + r * 1.45f
            val rAlpha = (1f - r) * (1f - r) * 0.92f
            val rFL = project(cx - halfW * expand, yTop + 0.03f, cz - halfL * expand)
            val rFR = project(cx + halfW * expand, yTop + 0.03f, cz - halfL * expand)
            val rBR = project(cx + halfW * expand, yTop + 0.03f, cz + halfL * expand)
            val rBL = project(cx - halfW * expand, yTop + 0.03f, cz + halfL * expand)
            if (rFL != null && rFR != null && rBR != null && rBL != null) {
                ripplePath.reset()
                ripplePath.moveTo(rFL.sx, rFL.sy)
                ripplePath.lineTo(rFR.sx, rFR.sy)
                ripplePath.lineTo(rBR.sx, rBR.sy)
                ripplePath.lineTo(rBL.sx, rBL.sy)
                ripplePath.close()

                drawPath(
                    path = ripplePath,
                    color = edgeColor.copy(alpha = rAlpha * 0.4f),
                    style = Stroke(width = (10f * (1f - r) + 2f), join = StrokeJoin.Round)
                )
                drawPath(
                    path = ripplePath,
                    color = Color.White.copy(alpha = rAlpha),
                    style = Stroke(width = (3.5f * (1f - r) + 1f), join = StrokeJoin.Round)
                )
            }
        }

        // Front 3D bevel thickness face for glass slab depth
        if (flBot != null && frBot != null) {
            tilePath.reset()
            tilePath.moveTo(fl.sx, fl.sy)
            tilePath.lineTo(fr.sx, fr.sy)
            tilePath.lineTo(frBot.sx, frBot.sy)
            tilePath.lineTo(flBot.sx, flBot.sy)
            tilePath.close()
            drawPath(
                path = tilePath,
                color = edgeColor.copy(alpha = distFade * 0.42f)
            )
        }

        // Main Translucent Glass Top Face
        tilePath.reset()
        tilePath.moveTo(fl.sx, fl.sy)
        tilePath.lineTo(fr.sx, fr.sy)
        tilePath.lineTo(br.sx, br.sy)
        tilePath.lineTo(bl.sx, bl.sy)
        tilePath.close()

        val fillTint = if (tile.isHit) {
            edgeColor.copy(alpha = distFade * 0.44f)
        } else {
            palette.tileFill.copy(alpha = distFade * 0.78f)
        }
        drawPath(path = tilePath, color = fillTint)

        // Inner glass reflection sheen
        drawPath(
            path = tilePath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = distFade * (if (tile.isHit) 0.34f else 0.14f)),
                    Color.Transparent
                ),
                startY = br.sy,
                endY = fl.sy
            )
        )

        // Multi-pass Neon Glowing Tile Edges (Bloom)
        val glowWidth = (fl.scale * 0.14f).coerceIn(2f, 11f)
        val coreWidth = (fl.scale * 0.045f).coerceIn(1.2f, 3.8f)
        drawPath(
            path = tilePath,
            color = edgeColor.copy(alpha = distFade * (0.28f + bass * 0.22f)),
            style = Stroke(width = glowWidth, join = StrokeJoin.Round)
        )
        drawPath(
            path = tilePath,
            color = edgeColor.copy(alpha = distFade * 0.96f),
            style = Stroke(width = coreWidth, join = StrokeJoin.Round)
        )

        // Center Glowing Diamond (Target for PERFECT hits!)
        val dPulse = 1f + bass * 0.24f + if (tile.isPerfectHit) 0.35f else 0f
        val dw = halfW * 0.34f * dPulse
        val dl = halfL * 0.42f * dPulse
        val dFront = project(cx, yTop + 0.02f, cz - dl)
        val dRight = project(cx + dw, yTop + 0.02f, cz)
        val dBack = project(cx, yTop + 0.02f, cz + dl)
        val dLeft = project(cx - dw, yTop + 0.02f, cz)

        if (dFront != null && dRight != null && dBack != null && dLeft != null) {
            diamondPath.reset()
            diamondPath.moveTo(dFront.sx, dFront.sy)
            diamondPath.lineTo(dRight.sx, dRight.sy)
            diamondPath.lineTo(dBack.sx, dBack.sy)
            diamondPath.lineTo(dLeft.sx, dLeft.sy)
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
                style = Stroke(width = (coreWidth * 0.7f).coerceAtLeast(1f), join = StrokeJoin.Round)
            )
        }

        // Floating Shield / Heart Orb or Bonus Star hovering above special tiles
        if (!tile.pickupCollected && (tile.specialType == TileSpecialType.SHIELD_HEART || tile.specialType == TileSpecialType.BONUS_DIAMOND)) {
            val hoverY = yTop + 0.95f + sin(worldTime * 4.5f + tile.beatIndex) * 0.22f
            val pOrb = project(cx, hoverY, cz)
            if (pOrb != null) {
                val orbR = (pOrb.scale * 0.36f).coerceIn(4f, 26f)
                val orbColor = if (tile.specialType == TileSpecialType.SHIELD_HEART) Color(0xFF00FF9D) else Color(0xFFFFD166)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White, orbColor, orbColor.copy(alpha = 0f)),
                        center = Offset(pOrb.sx, pOrb.sy),
                        radius = orbR * 2.1f
                    ),
                    radius = orbR * 2.1f,
                    center = Offset(pOrb.sx, pOrb.sy)
                )
                drawCircle(
                    color = Color.White,
                    radius = orbR * 0.45f,
                    center = Offset(pOrb.sx, pOrb.sy)
                )
            }
        }
    }

    private fun DrawScope.drawCometTrail(
        engine: RhythmWorldEngine,
        palette: NeonThemePalette,
        project: (Float, Float, Float) -> Projected?
    ) {
        val trail = engine.trail
        if (trail.size < 2) return

        var prev: Projected? = null
        for (i in 0 until trail.size) {
            val tp = trail[i]
            val curr = project(tp.x, tp.y, tp.z)
            if (prev != null && curr != null) {
                val t = tp.alpha
                val width = (curr.scale * 0.56f * t).coerceIn(2f, 44f)
                // Outer luminous aura
                drawLine(
                    color = palette.ballGlow.copy(alpha = t * t * 0.34f),
                    start = Offset(prev.sx, prev.sy),
                    end = Offset(curr.sx, curr.sy),
                    strokeWidth = width * 1.9f,
                    cap = StrokeCap.Round
                )
                // Bright comet core
                drawLine(
                    color = palette.ballCore.copy(alpha = t * t * 0.85f),
                    start = Offset(prev.sx, prev.sy),
                    end = Offset(curr.sx, curr.sy),
                    strokeWidth = width * 0.62f,
                    cap = StrokeCap.Round
                )
            }
            prev = curr
        }
    }

    private fun DrawScope.drawNeonBall(
        engine: RhythmWorldEngine,
        palette: NeonThemePalette,
        project: (Float, Float, Float) -> Projected?
    ) {
        // Subtle projected shadow/glow ring directly beneath ball on tile plane y=0
        if (!engine.isFalling) {
            val pShadow = project(engine.ballX, 0.02f, engine.ballZ)
            if (pShadow != null) {
                val heightRatio = (1f - engine.ballY / (RhythmWorldEngine.JUMP_HEIGHT * 1.2f)).coerceIn(0.25f, 1f)
                val sr = (pShadow.scale * RhythmWorldEngine.BALL_RADIUS * heightRatio * 1.15f).coerceIn(4f, 46f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.ballGlow.copy(alpha = 0.55f * heightRatio),
                            Color.Transparent
                        ),
                        center = Offset(pShadow.sx, pShadow.sy),
                        radius = sr
                    ),
                    radius = sr,
                    center = Offset(pShadow.sx, pShadow.sy)
                )
            }
        }

        val pBall = project(engine.ballX, engine.ballY + RhythmWorldEngine.BALL_RADIUS, engine.ballZ) ?: return
        val r = (pBall.scale * RhythmWorldEngine.BALL_RADIUS).coerceIn(8f, 64f)
        val center = Offset(pBall.sx, pBall.sy)

        // Wide outer neon bloom
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.ballGlow.copy(alpha = 0.65f + engine.bassEnergy * 0.25f),
                    palette.primaryNeon.copy(alpha = 0.28f),
                    Color.Transparent
                ),
                center = center,
                radius = r * 2.55f
            ),
            radius = r * 2.55f,
            center = center
        )

        // 3D Lit Sphere Body (off-center specular gradient for true 3D orb depth)
        val highlight = Offset(center.x - r * 0.28f, center.y - r * 0.3f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White,
                    palette.ballCore,
                    palette.ballGlow,
                    palette.secondaryNeon
                ),
                center = highlight,
                radius = r * 1.35f
            ),
            radius = r,
            center = center
        )

        // Crisp neon equatorial rim light
        drawCircle(
            color = Color.White.copy(alpha = 0.72f),
            radius = r * 0.96f,
            center = center,
            style = Stroke(width = (r * 0.08f).coerceAtLeast(1.5f))
        )
    }

    private fun DrawScope.drawParticles(
        engine: RhythmWorldEngine,
        project: (Float, Float, Float) -> Projected?
    ) {
        for (i in 0 until engine.particles.size) {
            val p = engine.particles[i]
            val proj = project(p.x, p.y, p.z) ?: continue
            val lifeFrac = 1f - (p.life / p.maxLife).coerceIn(0f, 1f)
            val rad = (proj.scale * p.size * lifeFrac).coerceIn(1.5f, 18f)

            drawCircle(
                color = p.color.copy(alpha = lifeFrac * 0.42f),
                radius = rad * 2.0f,
                center = Offset(proj.sx, proj.sy)
            )
            if (p.isDiamond) {
                diamondPath.reset()
                diamondPath.moveTo(proj.sx, proj.sy - rad * 1.3f)
                diamondPath.lineTo(proj.sx + rad, proj.sy)
                diamondPath.lineTo(proj.sx, proj.sy + rad * 1.3f)
                diamondPath.lineTo(proj.sx - rad, proj.sy)
                diamondPath.close()
                drawPath(path = diamondPath, color = Color.White.copy(alpha = lifeFrac))
            } else {
                drawCircle(
                    color = Color.White.copy(alpha = lifeFrac),
                    radius = rad * 0.75f,
                    center = Offset(proj.sx, proj.sy)
                )
            }
        }
    }

    private fun DrawScope.drawFloatingPopups(
        engine: RhythmWorldEngine,
        w: Float,
        h: Float
    ) {
        if (engine.popups.isEmpty()) return
        drawIntoCanvas { canvas ->
            val nativeCanvas = canvas.nativeCanvas
            for (i in 0 until engine.popups.size) {
                val pop = engine.popups[i]
                val progress = (pop.age / pop.duration).coerceIn(0f, 1f)
                val alpha = if (progress < 0.15f) progress / 0.15f else (1f - (progress - 0.15f) / 0.85f)
                val rise = progress * (if (pop.isMajor) 130f else 95f)
                val baseY = (if (pop.isMajor) h * 0.36f else h * 0.56f) - rise
                val popScale = if (progress < 0.18f) 0.75f + (progress / 0.18f) * 0.45f else 1.2f - progress * 0.2f

                popupMainPaint.textSize = (if (pop.isMajor) 62f else 48f) * popScale
                popupMainPaint.color = pop.color.copy(alpha = alpha.coerceIn(0f, 1f)).toArgb()
                popupMainPaint.setShadowLayer(22f, 0f, 0f, pop.color.copy(alpha = alpha * 0.9f).toArgb())
                nativeCanvas.drawText(pop.text, w * 0.5f, baseY, popupMainPaint)

                if (!pop.subText.isNullOrBlank()) {
                    popupSubPaint.textSize = (if (pop.isMajor) 36f else 32f) * popScale
                    popupSubPaint.color = Color.White.copy(alpha = alpha.coerceIn(0f, 1f)).toArgb()
                    popupSubPaint.setShadowLayer(14f, 0f, 0f, pop.color.copy(alpha = alpha * 0.8f).toArgb())
                    nativeCanvas.drawText(pop.subText, w * 0.5f, baseY + 46f * popScale, popupSubPaint)
                }
            }
        }
    }
}
