package com.antigravity.templedash.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.antigravity.templedash.game.Coin
import com.antigravity.templedash.game.GameConfig
import com.antigravity.templedash.game.Obstacle
import com.antigravity.templedash.game.ObstacleType
import com.antigravity.templedash.game.PowerUp
import com.antigravity.templedash.game.PowerUpType
import com.antigravity.templedash.game.TempleDashEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private data class Projection(
    val horizonY: Float,
    val groundBaseY: Float,
    val centerX: Float,
    val roadHalfW: Float,
    val laneWorldHalfW: Float,
    val unitHeight: Float
) {
    fun scaleAt(z: Float): Float {
        val safeZ = (z + GameConfig.FOCAL_LENGTH).coerceAtLeast(1.5f)
        return GameConfig.FOCAL_LENGTH / safeZ
    }

    fun groundYAt(z: Float): Float {
        val p = scaleAt(z)
        return horizonY + (groundBaseY - horizonY) * p
    }

    fun roadHalfAt(z: Float): Float = roadHalfW * scaleAt(z)

    fun screenX(laneX: Float, z: Float): Float = centerX + laneX * laneWorldHalfW * scaleAt(z)

    fun screenY(height: Float, z: Float): Float = groundYAt(z) - height * unitHeight * scaleAt(z)
}

fun DrawScope.renderTempleScene(engine: TempleDashEngine) {
    val w = size.width
    val h = size.height

    // Subtle screen shake + bank tilt
    val shakeX = if (engine.shakeTimer > 0f) {
        sin(engine.elapsedTime * 75f) * engine.shakeIntensity * (engine.shakeTimer / 0.42f)
    } else 0f
    val shakeY = if (engine.shakeTimer > 0f) {
        cos(engine.elapsedTime * 68f) * engine.shakeIntensity * 0.7f * (engine.shakeTimer / 0.42f)
    } else 0f

    val horizonY = h * 0.285f + shakeY * 0.4f
    val groundBaseY = h * 0.855f + shakeY
    val centerX = w * 0.5f - engine.laneX * w * 0.045f - engine.cameraTilt * w * 0.015f + shakeX
    val roadHalfW = w * 0.46f
    val proj = Projection(
        horizonY = horizonY,
        groundBaseY = groundBaseY,
        centerX = centerX,
        roadHalfW = roadHalfW,
        laneWorldHalfW = roadHalfW * 0.65f,
        unitHeight = h * 0.145f
    )

    // 1. Dynamic time-of-day sky
    val skyPhase = ((engine.worldDistance / 450f) % 3f)
    val (skyTop, skyHorizon, sunColor) = interpolateSky(skyPhase)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(skyTop, skyHorizon, Color(0xFF1A2B1C)),
            startY = 0f,
            endY = h
        )
    )

    // Sun / moon glow + radial rays
    val sunCenter = Offset(centerX + (w * 0.02f), horizonY - h * 0.025f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                sunColor.copy(alpha = 0.85f),
                sunColor.copy(alpha = 0.30f),
                Color.Transparent
            ),
            center = sunCenter,
            radius = w * 0.55f
        ),
        radius = w * 0.55f,
        center = sunCenter
    )

    // Subtle sunlit shafts
    for (i in -3..3) {
        val angle = (-PI / 2.0) + i * 0.22 + sin(engine.elapsedTime * 0.25f) * 0.03
        val end = Offset(
            sunCenter.x + cos(angle).toFloat() * w * 0.9f,
            sunCenter.y + sin(angle).toFloat() * h * 0.6f
        )
        drawLine(
            color = sunColor.copy(alpha = 0.08f),
            start = sunCenter,
            end = end,
            strokeWidth = w * 0.06f
        )
    }

    // 2. Distant jungle valley + stepped temple silhouette
    drawBackgroundTempleAndJungle(proj, w, h, engine.worldDistance)

    // 3. Stone causeway & lush side terrain
    drawCauseway(proj, w, h, engine.roadScroll, engine.elapsedTime)

    // 4. Side totems & palm pillars rushing past (back-to-front)
    drawSideScenery(proj, engine.roadScroll, engine.elapsedTime)

    // 5. Collect and depth-sort all active world objects (far -> near)
    data class DrawItem(val z: Float, val draw: () -> Unit)
    val items = ArrayList<DrawItem>(engine.obstacles.size + engine.coins.size + engine.powerUps.size)

    for (obs in engine.obstacles) {
        if (!obs.smashed && obs.z > -2.5f && obs.z < GameConfig.MAX_Z) {
            items.add(DrawItem(obs.z) { drawObstacle(proj, obs, engine.elapsedTime) })
        }
    }
    for (coin in engine.coins) {
        if (!coin.collected && coin.z > -2f && coin.z < GameConfig.MAX_Z) {
            items.add(DrawItem(coin.z) { drawCoin(proj, coin, engine.elapsedTime) })
        }
    }
    for (p in engine.powerUps) {
        if (!p.collected && p.z > -2f && p.z < GameConfig.MAX_Z) {
            items.add(DrawItem(p.z) { drawPowerUp(proj, p, engine.elapsedTime) })
        }
    }
    items.sortByDescending { it.z }
    for (item in items) item.draw()

    // 6. Animated Runner character (drawn at z = 0)
    drawRunner(proj, engine)

    // 7. World particles (bursts, dust, smash debris)
    for (pt in engine.particles) {
        if (pt.z < -2f || pt.z > GameConfig.MAX_Z) continue
        val px = proj.screenX(pt.x, pt.z)
        val py = proj.screenY(pt.y, pt.z)
        val sc = proj.scaleAt(pt.z)
        drawCircle(
            color = Color(pt.colorHex).copy(alpha = pt.life.coerceIn(0f, 1f)),
            radius = pt.size * sc.coerceAtLeast(0.45f) * 1.4f,
            center = Offset(px, py)
        )
    }

    // 8. Ambient golden dust motes
    for (m in engine.dustMotes) {
        drawCircle(
            color = Color(0xFFFFE59A).copy(alpha = m.alpha),
            radius = m.size,
            center = Offset(m.x * w, m.y * h)
        )
    }

    // 9. Chasing demon eyes peeking behind when stumbled / crashed
    if (engine.guardianProximity > 0.45f) {
        val threat = ((engine.guardianProximity - 0.45f) / 0.55f).coerceIn(0f, 1f)
        val eyeY = h * (0.97f - threat * 0.08f)
        val glowR = w * 0.055f * (0.8f + threat * 0.4f)
        val eyeSpacing = w * 0.075f
        val leftEye = Offset(proj.screenX(engine.laneX, 0f) - eyeSpacing, eyeY)
        val rightEye = Offset(proj.screenX(engine.laneX, 0f) + eyeSpacing, eyeY)

        drawCircle(Color(0xFFFF3D00).copy(alpha = threat * 0.55f), glowR * 1.9f, leftEye)
        drawCircle(Color(0xFFFF3D00).copy(alpha = threat * 0.55f), glowR * 1.9f, rightEye)
        drawCircle(Color(0xFFFFD54F).copy(alpha = threat * 0.9f), glowR * 0.45f, leftEye)
        drawCircle(Color(0xFFFFD54F).copy(alpha = threat * 0.9f), glowR * 0.45f, rightEye)
    }

    // 10. High-speed / Turbo radial speed lines
    val speedFactor = ((engine.currentSpeed - 30f) / 28f).coerceIn(0f, 1f)
    val turboFactor = if (engine.turboTimer > 0f) 0.9f else 0f
    val lineStrength = maxOf(speedFactor * 0.55f, turboFactor)
    if (lineStrength > 0.05f) {
        val lineColor = if (engine.turboTimer > 0f) Color(0xFFFFD54F) else Color.White
        for (i in 0 until 10) {
            val side = if (i % 2 == 0) -1f else 1f
            val yFrac = ((i * 0.13f + engine.elapsedTime * (1.8f + lineStrength)) % 1f)
            val startX = if (side < 0) w * (0.01f + (i % 3) * 0.025f) else w * (0.99f - (i % 3) * 0.025f)
            val y0 = h * (0.18f + yFrac * 0.65f)
            drawLine(
                color = lineColor.copy(alpha = lineStrength * 0.35f),
                start = Offset(startX, y0),
                end = Offset(startX - side * w * 0.04f, y0 + h * 0.09f),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }
    }

    // 11. Subtle hit/shield flash vignette
    if (engine.stumbleFlash > 0.02f) {
        val flashColor = if (engine.deathReason.isNotEmpty()) Color(0xFFE53935) else Color(0xFF2CE59B)
        drawRect(color = flashColor.copy(alpha = engine.stumbleFlash * 0.28f))
    }
}

private fun interpolateSky(phase: Float): Triple<Color, Color, Color> {
    val dawnTop = Color(0xFF1E3A3E)
    val dawnH = Color(0xFFE8A456)
    val dawnSun = Color(0xFFFFE082)

    val sunsetTop = Color(0xFF3E223A)
    val sunsetH = Color(0xFFE66D49)
    val sunsetSun = Color(0xFFFFAB40)

    val nightTop = Color(0xFF0E1B33)
    val nightH = Color(0xFF2D5E6B)
    val nightSun = Color(0xFF80F2E8)

    return when {
        phase < 1f -> Triple(
            lerp(dawnTop, sunsetTop, phase),
            lerp(dawnH, sunsetH, phase),
            lerp(dawnSun, sunsetSun, phase)
        )
        phase < 2f -> {
            val t = phase - 1f
            Triple(
                lerp(sunsetTop, nightTop, t),
                lerp(sunsetH, nightH, t),
                lerp(sunsetSun, nightSun, t)
            )
        }
        else -> {
            val t = phase - 2f
            Triple(
                lerp(nightTop, dawnTop, t),
                lerp(nightH, dawnH, t),
                lerp(nightSun, dawnSun, t)
            )
        }
    }
}

private fun DrawScope.drawBackgroundTempleAndJungle(
    proj: Projection,
    w: Float,
    h: Float,
    distance: Float
) {
    val hy = proj.horizonY
    val cx = proj.centerX

    // Distant jungle ridge left & right
    val leftRidge = Path().apply {
        moveTo(0f, hy + 10f)
        lineTo(0f, hy - h * 0.14f)
        quadraticTo(w * 0.22f, hy - h * 0.20f, w * 0.42f, hy - h * 0.05f)
        lineTo(cx, hy + 12f)
        close()
    }
    val rightRidge = Path().apply {
        moveTo(w, hy + 10f)
        lineTo(w, hy - h * 0.15f)
        quadraticTo(w * 0.78f, hy - h * 0.21f, w * 0.58f, hy - h * 0.06f)
        lineTo(cx, hy + 12f)
        close()
    }
    drawPath(leftRidge, Color(0xFF1D3624).copy(alpha = 0.85f))
    drawPath(rightRidge, Color(0xFF183020).copy(alpha = 0.85f))

    // Distant stepped temple archway right on the horizon vanishing point
    val pulse = 0.96f + sin(distance * 0.03f) * 0.04f
    val archW = w * 0.22f * pulse
    val archH = h * 0.125f * pulse
    drawRect(
        color = Color(0xFF3E3524).copy(alpha = 0.88f),
        topLeft = Offset(cx - archW * 0.5f, hy - archH * 0.65f),
        size = Size(archW, archH * 0.75f)
    )
    drawRect(
        color = Color(0xFF4C402B).copy(alpha = 0.92f),
        topLeft = Offset(cx - archW * 0.34f, hy - archH * 0.92f),
        size = Size(archW * 0.68f, archH * 0.30f)
    )
    drawRect(
        color = Color(0xFF5D4D32),
        topLeft = Offset(cx - archW * 0.19f, hy - archH * 1.12f),
        size = Size(archW * 0.38f, archH * 0.22f)
    )
    // Glowing archway portal
    drawRoundRect(
        color = Color(0xFFFFD978).copy(alpha = 0.52f),
        topLeft = Offset(cx - archW * 0.16f, hy - archH * 0.48f),
        size = Size(archW * 0.32f, archH * 0.52f),
        cornerRadius = CornerRadius(archW * 0.08f, archW * 0.08f)
    )

    // Lush deep jungle floor below horizon
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF1B331D), Color(0xFF0E1D10)),
            startY = hy,
            endY = h
        ),
        topLeft = Offset(0f, hy),
        size = Size(w, h - hy)
    )
}

private fun DrawScope.drawCauseway(
    proj: Projection,
    w: Float,
    h: Float,
    roadScroll: Float,
    elapsed: Float
) {
    val zFar = GameConfig.MAX_Z
    val zNear = -4f
    val topHalf = proj.roadHalfAt(zFar)
    val botHalf = proj.roadHalfAt(zNear)
    val topY = proj.groundYAt(zFar)
    val botY = h + 12f

    // Stone causeway trapezoid
    val roadPath = Path().apply {
        moveTo(proj.centerX - topHalf, topY)
        lineTo(proj.centerX + topHalf, topY)
        lineTo(proj.centerX + botHalf, botY)
        lineTo(proj.centerX - botHalf, botY)
        close()
    }
    drawPath(
        path = roadPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF6B5D45), Color(0xFFA28A60), Color(0xFF7D6744)),
            startY = topY,
            endY = botY
        )
    )

    // Alternating carved stone slab rows scrolling toward camera
    val slabStep = 6.5f
    val scrollOffset = roadScroll % (slabStep * 2f)
    var z = -2f + (slabStep * 2f - scrollOffset) % slabStep
    while (z < zFar) {
        val zNext = (z + slabStep).coerceAtMost(zFar)
        val rowIndex = ((roadScroll + z) / slabStep).toInt()
        val y0 = proj.groundYAt(z)
        val y1 = proj.groundYAt(zNext)
        val hw0 = proj.roadHalfAt(z)
        val hw1 = proj.roadHalfAt(zNext)

        if (rowIndex % 2 == 0) {
            val slab = Path().apply {
                moveTo(proj.centerX - hw1, y1)
                lineTo(proj.centerX + hw1, y1)
                lineTo(proj.centerX + hw0, y0)
                lineTo(proj.centerX - hw0, y0)
                close()
            }
            drawPath(slab, Color(0xFF423622).copy(alpha = 0.22f))
        }

        // Horizontal stone seam
        drawLine(
            color = Color(0xFF3E321F).copy(alpha = 0.45f),
            start = Offset(proj.centerX - hw0, y0),
            end = Offset(proj.centerX + hw0, y0),
            strokeWidth = (2.8f * proj.scaleAt(z)).coerceAtLeast(1f)
        )

        // Glowing turquoise rune marks embedded along outer stone edges (like app icon!)
        if (rowIndex % 2 == 0 && z > 0f) {
            val glowAlpha = (0.45f + 0.35f * sin(elapsed * 3.5f + rowIndex)).coerceIn(0.2f, 0.85f)
            val runeR = (4.5f * proj.scaleAt(z)).coerceAtLeast(1.2f)
            val leftRuneX = proj.centerX - hw0 * 0.90f
            val rightRuneX = proj.centerX + hw0 * 0.90f
            drawRect(
                color = Color(0xFF2CE5D8).copy(alpha = glowAlpha),
                topLeft = Offset(leftRuneX - runeR, y0 - runeR * 0.5f),
                size = Size(runeR * 2f, runeR)
            )
            drawRect(
                color = Color(0xFF2CE5D8).copy(alpha = glowAlpha),
                topLeft = Offset(rightRuneX - runeR, y0 - runeR * 0.5f),
                size = Size(runeR * 2f, runeR)
            )
        }
        z += slabStep
    }

    // Subtle stone lane divider lines separating the 3 lanes
    for (div in listOf(-0.33f, 0.33f)) {
        drawLine(
            color = Color(0xFF3B2E1B).copy(alpha = 0.40f),
            start = Offset(proj.centerX + topHalf * div, topY),
            end = Offset(proj.centerX + botHalf * div, botY),
            strokeWidth = 3f
        )
    }

    // Raised curb borders left & right
    drawLine(
        color = Color(0xFFCBB07A),
        start = Offset(proj.centerX - topHalf, topY),
        end = Offset(proj.centerX - botHalf, botY),
        strokeWidth = 6f
    )
    drawLine(
        color = Color(0xFFCBB07A),
        start = Offset(proj.centerX + topHalf, topY),
        end = Offset(proj.centerX + botHalf, botY),
        strokeWidth = 6f
    )
}

private fun DrawScope.drawSideScenery(
    proj: Projection,
    roadScroll: Float,
    elapsed: Float
) {
    val spacing = 16f
    val offset = roadScroll % spacing
    val zValues = mutableListOf<Float>()
    var z = spacing - offset
    while (z < GameConfig.MAX_Z) {
        if (z > 0.5f) zValues.add(z)
        z += spacing
    }
    // Draw farthest -> nearest
    for (zv in zValues.asReversed()) {
        val sc = proj.scaleAt(zv)
        val gy = proj.groundYAt(zv)
        val edge = proj.roadHalfAt(zv)

        for (side in listOf(-1f, 1f)) {
            val baseX = proj.centerX + side * (edge + 48f * sc)
            val pillarW = 46f * sc
            val pillarH = 148f * sc

            // Carved stone tiki totem
            drawRoundRect(
                color = Color(0xFF5D5340),
                topLeft = Offset(baseX - pillarW / 2f, gy - pillarH),
                size = Size(pillarW, pillarH),
                cornerRadius = CornerRadius(8f * sc, 8f * sc)
            )
            // Sunlit top cap
            drawRect(
                color = Color(0xFF9C8960),
                topLeft = Offset(baseX - pillarW * 0.58f, gy - pillarH - 12f * sc),
                size = Size(pillarW * 1.16f, 14f * sc)
            )
            // Glowing turquoise rune slit on pillar
            val pulse = 0.5f + 0.4f * sin(elapsed * 3f + zv * 0.2f)
            drawRect(
                color = Color(0xFF2CE5D8).copy(alpha = pulse * 0.7f),
                topLeft = Offset(baseX - pillarW * 0.16f, gy - pillarH * 0.68f),
                size = Size(pillarW * 0.32f, pillarH * 0.14f)
            )

            // Jungle foliage frond sprouting behind totem
            val leafX = baseX + side * 46f * sc
            val leafY = gy - pillarH * 1.15f
            drawCircle(
                color = Color(0xFF254D26),
                radius = 58f * sc,
                center = Offset(leafX, leafY)
            )
            drawCircle(
                color = Color(0xFF336932),
                radius = 38f * sc,
                center = Offset(leafX - side * 12f * sc, leafY - 16f * sc)
            )
        }
    }
}

private fun DrawScope.drawObstacle(
    proj: Projection,
    obs: Obstacle,
    elapsed: Float
) {
    val laneX = (obs.lane - 1).toFloat()
    val sc = proj.scaleAt(obs.z)
    val cx = proj.screenX(laneX, obs.z)
    val gy = proj.groundYAt(obs.z)
    val laneW = proj.laneWorldHalfW * 0.90f * sc

    // Ground shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.36f),
        topLeft = Offset(cx - laneW * 0.52f, gy - 8f * sc),
        size = Size(laneW * 1.04f, 18f * sc)
    )

    when (obs.type) {
        ObstacleType.PILLAR -> {
            // Towering mossy temple idol monolith (DODGE!)
            val pw = laneW * 0.84f
            val ph = 180f * sc
            drawRoundRect(
                color = Color(0xFF4F4639),
                topLeft = Offset(cx - pw / 2f, gy - ph),
                size = Size(pw, ph),
                cornerRadius = CornerRadius(12f * sc, 12f * sc)
            )
            // Front bevel
            drawRoundRect(
                color = Color(0xFF6B5D4A),
                topLeft = Offset(cx - pw * 0.42f, gy - ph + 10f * sc),
                size = Size(pw * 0.84f, ph - 16f * sc),
                cornerRadius = CornerRadius(8f * sc, 8f * sc)
            )
            // Red glowing idol eyes
            val eyeY = gy - ph * 0.68f
            val eyeR = (8.5f * sc).coerceAtLeast(2f)
            drawCircle(Color(0xFFFF5252), eyeR, Offset(cx - pw * 0.18f, eyeY))
            drawCircle(Color(0xFFFF5252), eyeR, Offset(cx + pw * 0.18f, eyeY))
            // Danger trim band at base
            drawRect(
                color = Color(0xFFE53935),
                topLeft = Offset(cx - pw * 0.5f, gy - 12f * sc),
                size = Size(pw, 10f * sc)
            )
        }

        ObstacleType.LOW_BARRIER -> {
            // Low ember log / spike barricade (JUMP OVER!)
            val bw = laneW * 1.02f
            val bh = 54f * sc
            drawRoundRect(
                color = Color(0xFF5D3A21),
                topLeft = Offset(cx - bw / 2f, gy - bh),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(10f * sc, 10f * sc)
            )
            // Glowing ember fire flames licking upward
            val flicker = 1f + 0.22f * sin(elapsed * 18f + obs.id)
            for (k in -2..2) {
                val fx = cx + k * bw * 0.17f
                val fh = (28f + (if (k % 2 == 0) 14f else 4f)) * sc * flicker
                val flamePath = Path().apply {
                    moveTo(fx - 12f * sc, gy - bh + 4f * sc)
                    quadraticTo(fx, gy - bh - fh, fx + 12f * sc, gy - bh + 4f * sc)
                    close()
                }
                drawPath(flamePath, Color(0xFFFF7043))
                drawCircle(Color(0xFFFFD54F), 6f * sc, Offset(fx, gy - bh - fh * 0.2f))
            }
            // Crisp upward chevron telegraph
            val tipY = gy - bh - 48f * sc
            val cSize = 14f * sc
            drawLine(
                Color(0xFFFFE082),
                Offset(cx - cSize, tipY + cSize * 0.7f),
                Offset(cx, tipY),
                strokeWidth = (4.5f * sc).coerceAtLeast(1.5f),
                cap = StrokeCap.Round
            )
            drawLine(
                Color(0xFFFFE082),
                Offset(cx + cSize, tipY + cSize * 0.7f),
                Offset(cx, tipY),
                strokeWidth = (4.5f * sc).coerceAtLeast(1.5f),
                cap = StrokeCap.Round
            )
        }

        ObstacleType.HIGH_ARCH -> {
            // Overhead carved stone beam with clear gap underneath (SLIDE!)
            val aw = laneW * 1.12f
            val legW = 14f * sc
            val archTopY = gy - 178f * sc
            val beamBottomY = gy - 68f * sc

            // Side support legs
            drawRect(
                color = Color(0xFF4D4234),
                topLeft = Offset(cx - aw / 2f, archTopY),
                size = Size(legW, gy - archTopY)
            )
            drawRect(
                color = Color(0xFF4D4234),
                topLeft = Offset(cx + aw / 2f - legW, archTopY),
                size = Size(legW, gy - archTopY)
            )
            // Heavy suspended beam
            drawRoundRect(
                color = Color(0xFF6A5842),
                topLeft = Offset(cx - aw / 2f - 4f * sc, archTopY),
                size = Size(aw + 8f * sc, beamBottomY - archTopY),
                cornerRadius = CornerRadius(10f * sc, 10f * sc)
            )
            // Turquoise danger bar on bottom edge of beam
            drawRect(
                color = Color(0xFF2CE5D8),
                topLeft = Offset(cx - aw * 0.44f, beamBottomY - 11f * sc),
                size = Size(aw * 0.88f, 9f * sc)
            )
            // Downward chevron telegraph in the gap!
            val arrowY = gy - 32f * sc
            val cSize = 14f * sc
            drawLine(
                Color(0xFF80F2E8),
                Offset(cx - cSize, arrowY - cSize * 0.6f),
                Offset(cx, arrowY),
                strokeWidth = (4.5f * sc).coerceAtLeast(1.5f),
                cap = StrokeCap.Round
            )
            drawLine(
                Color(0xFF80F2E8),
                Offset(cx + cSize, arrowY - cSize * 0.6f),
                Offset(cx, arrowY),
                strokeWidth = (4.5f * sc).coerceAtLeast(1.5f),
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawCoin(
    proj: Projection,
    coin: Coin,
    elapsed: Float
) {
    val sc = proj.scaleAt(coin.z)
    val cx = proj.screenX(coin.laneX, coin.z)
    val gy = proj.groundYAt(coin.z)
    val bob = sin(elapsed * 5f + coin.phaseOffset) * 0.10f
    val cy = proj.screenY(coin.height + 0.35f + bob, coin.z)
    val r = (24f * sc).coerceAtLeast(3f)

    // Shadow on causeway directly below coin
    drawOval(
        color = Color.Black.copy(alpha = (0.30f / (1f + coin.height * 0.5f))),
        topLeft = Offset(cx - r * 0.7f, gy - r * 0.25f),
        size = Size(r * 1.4f, r * 0.45f)
    )

    // Simulated Y-axis spin width
    val spin = abs(cos(elapsed * 4.2f + coin.phaseOffset)).coerceAtLeast(0.28f)
    val rw = r * spin

    // Outer gold glow
    drawCircle(
        color = Color(0xFFFFD54F).copy(alpha = 0.28f),
        radius = r * 1.55f,
        center = Offset(cx, cy)
    )
    // Coin rim
    drawOval(
        color = Color(0xFFD98B00),
        topLeft = Offset(cx - rw, cy - r),
        size = Size(rw * 2f, r * 2f)
    )
    // Inner face
    drawOval(
        color = Color(0xFFFFD54F),
        topLeft = Offset(cx - rw * 0.78f, cy - r * 0.78f),
        size = Size(rw * 1.56f, r * 1.56f)
    )
    // Bright sparkle glint
    drawOval(
        color = Color(0xFFFFF8E1),
        topLeft = Offset(cx - rw * 0.35f, cy - r * 0.52f),
        size = Size(rw * 0.45f, r * 0.36f)
    )
}

private fun DrawScope.drawPowerUp(
    proj: Projection,
    powerUp: PowerUp,
    elapsed: Float
) {
    val sc = proj.scaleAt(powerUp.z)
    val laneX = (powerUp.lane - 1).toFloat()
    val cx = proj.screenX(laneX, powerUp.z)
    val bob = sin(elapsed * 4f + powerUp.id) * 0.14f
    val cy = proj.screenY(powerUp.height + 0.4f + bob, powerUp.z)
    val r = (34f * sc).coerceAtLeast(5f)

    val color = when (powerUp.type) {
        PowerUpType.MAGNET -> Color(0xFF42E8FF)
        PowerUpType.SHIELD -> Color(0xFF2CE59B)
        PowerUpType.TURBO -> Color(0xFFFFC107)
    }

    // Pulsing energy aura
    val halo = 1.45f + 0.2f * sin(elapsed * 6f)
    drawCircle(color.copy(alpha = 0.28f), r * halo, Offset(cx, cy))
    drawCircle(color, r, Offset(cx, cy), style = Stroke(width = (4.5f * sc).coerceAtLeast(2f)))
    drawCircle(color.copy(alpha = 0.35f), r * 0.85f, Offset(cx, cy))

    // Distinct inner glyph
    when (powerUp.type) {
        PowerUpType.MAGNET -> {
            drawArc(
                color = Color.White,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx - r * 0.42f, cy - r * 0.42f),
                size = Size(r * 0.84f, r * 0.84f),
                style = Stroke(width = (5f * sc).coerceAtLeast(2f), cap = StrokeCap.Round)
            )
            drawLine(
                Color.White,
                Offset(cx - r * 0.42f, cy),
                Offset(cx - r * 0.42f, cy - r * 0.35f),
                strokeWidth = (5f * sc).coerceAtLeast(2f),
                cap = StrokeCap.Round
            )
            drawLine(
                Color.White,
                Offset(cx + r * 0.42f, cy),
                Offset(cx + r * 0.42f, cy - r * 0.35f),
                strokeWidth = (5f * sc).coerceAtLeast(2f),
                cap = StrokeCap.Round
            )
        }
        PowerUpType.SHIELD -> {
            val path = Path().apply {
                moveTo(cx, cy - r * 0.52f)
                lineTo(cx + r * 0.44f, cy - r * 0.28f)
                lineTo(cx + r * 0.34f, cy + r * 0.24f)
                lineTo(cx, cy + r * 0.54f)
                lineTo(cx - r * 0.34f, cy + r * 0.24f)
                lineTo(cx - r * 0.44f, cy - r * 0.28f)
                close()
            }
            drawPath(path, Color.White)
        }
        PowerUpType.TURBO -> {
            val bolt = Path().apply {
                moveTo(cx + r * 0.12f, cy - r * 0.54f)
                lineTo(cx - r * 0.32f, cy + r * 0.04f)
                lineTo(cx + r * 0.02f, cy + r * 0.04f)
                lineTo(cx - r * 0.14f, cy + r * 0.56f)
                lineTo(cx + r * 0.34f, cy - r * 0.06f)
                lineTo(cx + r * 0.02f, cy - r * 0.06f)
                close()
            }
            drawPath(bolt, Color.White)
        }
    }
}

private fun DrawScope.drawRunner(
    proj: Projection,
    engine: TempleDashEngine
) {
    val cx = proj.screenX(engine.laneX, 0f)
    val groundY = proj.groundYAt(0f)
    val footY = proj.screenY(engine.runnerY, 0f)
    val unit = proj.unitHeight * 0.92f
    val sliding = engine.isSliding
    val jumping = engine.isJumping
    val stride = sin(engine.runPhase)

    // Ground shadow shrinks as runner jumps higher
    val shadowScale = (1f - engine.runnerY * 0.25f).coerceIn(0.4f, 1f)
    drawOval(
        color = Color.Black.copy(alpha = 0.40f * shadowScale),
        topLeft = Offset(cx - 40f * shadowScale, groundY - 12f * shadowScale),
        size = Size(80f * shadowScale, 24f * shadowScale)
    )

    // Shield or Turbo aura around runner
    if (engine.shieldActive) {
        val pulse = 1.0f + 0.08f * sin(engine.elapsedTime * 7f)
        drawCircle(
            color = Color(0xFF2CE59B).copy(alpha = 0.22f),
            radius = unit * 0.68f * pulse,
            center = Offset(cx, footY - unit * 0.46f)
        )
        drawCircle(
            color = Color(0xFF2CE59B).copy(alpha = 0.78f),
            radius = unit * 0.68f * pulse,
            center = Offset(cx, footY - unit * 0.46f),
            style = Stroke(width = 5f)
        )
    } else if (engine.turboTimer > 0f) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFD54F).copy(alpha = 0.55f), Color.Transparent),
                center = Offset(cx, footY - unit * 0.45f),
                radius = unit * 0.85f
            ),
            radius = unit * 0.85f,
            center = Offset(cx, footY - unit * 0.45f)
        )
    }

    val lean = engine.cameraTilt * 14f
    val hipY = if (sliding) footY - unit * 0.20f else footY - unit * 0.42f
    val shoulderY = if (sliding) footY - unit * 0.40f else footY - unit * 0.78f
    val headY = if (sliding) footY - unit * 0.54f else footY - unit * 0.96f
    val bodyX = cx + lean

    // Animated legs
    val leftLegEnd = if (sliding) {
        Offset(cx - 26f, footY - 4f)
    } else if (jumping) {
        Offset(cx - 18f, footY - unit * 0.12f)
    } else {
        Offset(cx - 15f, footY + stride * 18f)
    }
    val rightLegEnd = if (sliding) {
        Offset(cx + 28f, footY - 2f)
    } else if (jumping) {
        Offset(cx + 18f, footY - unit * 0.20f)
    } else {
        Offset(cx + 15f, footY - stride * 18f)
    }

    val legColor = Color(0xFF2E2A26)
    drawLine(legColor, Offset(bodyX - 10f, hipY), leftLegEnd, strokeWidth = 17f, cap = StrokeCap.Round)
    drawLine(legColor, Offset(bodyX + 10f, hipY), rightLegEnd, strokeWidth = 17f, cap = StrokeCap.Round)

    // Adventurer tunic torso
    val torsoW = if (sliding) 50f else 42f
    drawRoundRect(
        color = Color(0xFF7B6346),
        topLeft = Offset(bodyX - torsoW / 2f, shoulderY),
        size = Size(torsoW, (hipY - shoulderY).coerceAtLeast(20f)),
        cornerRadius = CornerRadius(14f, 14f)
    )

    // Swinging arms
    val armSwing = if (jumping) -18f else stride * 16f
    val skin = Color(0xFFB57C52)
    drawLine(
        skin,
        Offset(bodyX - torsoW / 2f, shoulderY + 8f),
        Offset(bodyX - torsoW * 0.85f, shoulderY + 34f - armSwing),
        strokeWidth = 13f,
        cap = StrokeCap.Round
    )
    drawLine(
        skin,
        Offset(bodyX + torsoW / 2f, shoulderY + 8f),
        Offset(bodyX + torsoW * 0.85f, shoulderY + 34f + armSwing),
        strokeWidth = 13f,
        cap = StrokeCap.Round
    )

    // Flowing crimson scarf trailing behind runner!
    val wave = sin(engine.elapsedTime * 15f) * 16f
    val scarf = Path().apply {
        moveTo(bodyX - 12f, shoulderY + 4f)
        quadraticTo(
            bodyX - 42f - lean * 1.4f,
            shoulderY + 12f + wave * 0.4f,
            bodyX - 66f - lean * 1.8f,
            shoulderY + 26f + wave
        )
        lineTo(bodyX - 58f - lean * 1.6f, shoulderY + 40f + wave)
        quadraticTo(
            bodyX - 30f - lean,
            shoulderY + 24f + wave * 0.3f,
            bodyX + 10f,
            shoulderY + 12f
        )
        close()
    }
    drawPath(scarf, Color(0xFFE53935))

    // Head + dark explorer hair
    val headR = 21f
    drawCircle(skin, headR, Offset(bodyX, headY))
    drawArc(
        color = Color(0xFF281C14),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(bodyX - headR * 1.05f, headY - headR * 1.05f),
        size = Size(headR * 2.1f, headR * 2.0f)
    )
    // Crimson headband knot
    drawLine(
        Color(0xFFE53935),
        Offset(bodyX - headR * 0.9f, headY - 2f),
        Offset(bodyX + headR * 0.9f, headY - 2f),
        strokeWidth = 5f,
        cap = StrokeCap.Round
    )
}
