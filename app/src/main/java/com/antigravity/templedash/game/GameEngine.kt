package com.antigravity.templedash.game

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class TempleDashEngine(
    private val initialScores: HighScores = HighScores()
) {
    var phase: GamePhase = GamePhase.TITLE
        private set

    // Runner state
    var targetLane: Int = 1 // 0 = left, 1 = center, 2 = right
        private set
    var laneX: Float = 0f   // -1f..1f smooth interpolated lane position
        private set
    var runnerY: Float = 0f // 0f = ground
        private set
    var runnerVy: Float = 0f
        private set
    var slideTimer: Float = 0f
        private set
    var runPhase: Float = 0f
        private set
    var cameraTilt: Float = 0f
        private set
    var shakeTimer: Float = 0f
        private set
    var shakeIntensity: Float = 0f
        private set
    var guardianProximity: Float = 0.25f // 0 = far, 1 = right behind runner
        private set
    var stumbleFlash: Float = 0f
        private set

    // World scroll & progression
    var worldDistance: Float = 0f
        private set
    var currentSpeed: Float = GameConfig.BASE_SPEED
        private set
    var roadScroll: Float = 0f
        private set
    var coinsCollected: Int = 0
        private set
    var bonusScore: Int = 0
        private set
    var elapsedTime: Float = 0f
        private set
    var isNewBest: Boolean = false
        private set
    var deathReason: String = ""
        private set

    // Power-ups
    var magnetTimer: Float = 0f
        private set
    var shieldActive: Boolean = false
        private set
    var turboTimer: Float = 0f
        private set

    var bestScores: HighScores = initialScores
        private set

    // Dynamic world entities
    val obstacles = mutableListOf<Obstacle>()
    val coins = mutableListOf<Coin>()
    val powerUps = mutableListOf<PowerUp>()
    val particles = mutableListOf<Particle>()
    val floatingTexts = mutableListOf<FloatingText>()
    val dustMotes = MutableList(28) {
        DustMote(
            x = Random.nextFloat(),
            y = Random.nextFloat() * 0.85f,
            speed = 0.015f + Random.nextFloat() * 0.03f,
            size = 1.5f + Random.nextFloat() * 3.2f,
            alpha = 0.16f + Random.nextFloat() * 0.36f
        )
    }

    private var nextEntityId = 1
    private var spawnDistanceLeft = 18f
    private var lastOpenLane = 1
    private var pendingHudEvents = mutableListOf<GameEvent>()

    sealed interface GameEvent {
        data object CoinPicked : GameEvent
        data object Jumped : GameEvent
        data object Slid : GameEvent
        data object LaneMoved : GameEvent
        data object PowerUpPicked : GameEvent
        data object ObstacleSmashed : GameEvent
        data object Crashed : GameEvent
        data class RunEnded(val score: Int, val distance: Int, val coins: Int) : GameEvent
    }

    val isSliding: Boolean get() = slideTimer > 0f && runnerY <= 0.05f
    val isJumping: Boolean get() = runnerY > 0.04f
    val currentScore: Int
        get() = (worldDistance * 2f).toInt() + coinsCollected * 10 + bonusScore

    fun consumeEvents(): List<GameEvent> {
        if (pendingHudEvents.isEmpty()) return emptyList()
        val copy = pendingHudEvents.toList()
        pendingHudEvents.clear()
        return copy
    }

    fun startRun() {
        phase = GamePhase.PLAYING
        targetLane = 1
        laneX = 0f
        runnerY = 0f
        runnerVy = 0f
        slideTimer = 0f
        cameraTilt = 0f
        shakeTimer = 0f
        shakeIntensity = 0f
        guardianProximity = 0.28f
        stumbleFlash = 0f

        worldDistance = 0f
        currentSpeed = GameConfig.BASE_SPEED
        coinsCollected = 0
        bonusScore = 0
        magnetTimer = 0f
        shieldActive = false
        turboTimer = 0f
        isNewBest = false
        deathReason = ""

        obstacles.clear()
        coins.clear()
        powerUps.clear()
        particles.clear()
        floatingTexts.clear()
        spawnDistanceLeft = 16f
        lastOpenLane = 1
        pendingHudEvents.clear()

        // Spawn an inviting opening trail of golden coins right ahead
        spawnCoinLine(lane = 1, startZ = 18f, count = 5, spacing = 3.2f, height = 0f)
        // Spawn a gentle first pattern so action starts immediately
        spawnPattern(atZ = 42f)
        spawnPattern(atZ = 68f)
        spawnDistanceLeft = 24f
    }

    fun pause() {
        if (phase == GamePhase.PLAYING) phase = GamePhase.PAUSED
    }

    fun resume() {
        if (phase == GamePhase.PAUSED) phase = GamePhase.PLAYING
    }

    fun returnToTitle() {
        phase = GamePhase.TITLE
        obstacles.clear()
        coins.clear()
        powerUps.clear()
        particles.clear()
        floatingTexts.clear()
        runnerY = 0f
        runnerVy = 0f
        slideTimer = 0f
        targetLane = 1
        laneX = 0f
        cameraTilt = 0f
        currentSpeed = GameConfig.BASE_SPEED * 0.65f
    }

    fun applyRecordedScores(updated: HighScores, wasNewBest: Boolean) {
        bestScores = updated
        isNewBest = wasNewBest
    }

    fun moveLeft() {
        if (phase != GamePhase.PLAYING) return
        if (targetLane > 0) {
            targetLane--
            cameraTilt = -1f
            spawnBurst(laneX, runnerY.coerceAtLeast(0.1f), 0f, count = 5, colorHex = 0xFFD9B779L)
            pendingHudEvents.add(GameEvent.LaneMoved)
        }
    }

    fun moveRight() {
        if (phase != GamePhase.PLAYING) return
        if (targetLane < 2) {
            targetLane++
            cameraTilt = 1f
            spawnBurst(laneX, runnerY.coerceAtLeast(0.1f), 0f, count = 5, colorHex = 0xFFD9B779L)
            pendingHudEvents.add(GameEvent.LaneMoved)
        }
    }

    fun jump() {
        if (phase != GamePhase.PLAYING) return
        if (runnerY <= 0.12f) {
            runnerVy = GameConfig.JUMP_VELOCITY
            slideTimer = 0f
            spawnBurst(laneX, 0.05f, 0f, count = 7, colorHex = 0xFFE6C88AL)
            pendingHudEvents.add(GameEvent.Jumped)
        }
    }

    fun slide() {
        if (phase != GamePhase.PLAYING) return
        if (runnerY > 0.15f) {
            // Fast-fall slam into slide just like Temple Run!
            runnerVy = -26f
        }
        slideTimer = GameConfig.SLIDE_DURATION
        spawnBurst(laneX, 0.05f, 0f, count = 6, colorHex = 0xFFD6B47CL)
        pendingHudEvents.add(GameEvent.Slid)
    }

    fun update(rawDt: Float) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        elapsedTime += dt

        // Update drifting ambient dust motes even on title screen
        for (i in dustMotes.indices) {
            val m = dustMotes[i]
            val nx = (m.x + sin(elapsedTime * 0.7f + i) * 0.008f * dt + 1f) % 1f
            val ny = (m.y - m.speed * dt + 1f) % 0.85f
            dustMotes[i] = m.copy(x = nx, y = ny)
        }

        if (phase == GamePhase.PAUSED) return

        if (phase == GamePhase.TITLE) {
            val idleSpeed = GameConfig.BASE_SPEED * 0.62f
            roadScroll = (roadScroll + idleSpeed * dt) % 10000f
            runPhase += idleSpeed * dt * 0.55f
            return
        }

        if (phase == GamePhase.GAME_OVER) {
            if (shakeTimer > 0f) shakeTimer = (shakeTimer - dt).coerceAtLeast(0f)
            if (stumbleFlash > 0f) stumbleFlash = (stumbleFlash - dt * 2.5f).coerceAtLeast(0f)
            updateParticles(dt)
            updateFloatingTexts(dt)
            return
        }

        // PLAYING
        val baseRamp = (GameConfig.BASE_SPEED + worldDistance * 0.032f)
            .coerceAtMost(GameConfig.MAX_SPEED)
        currentSpeed = if (turboTimer > 0f) baseRamp + GameConfig.TURBO_BONUS else baseRamp

        val dz = currentSpeed * dt
        worldDistance += dz * 0.55f
        roadScroll = (roadScroll + dz) % 10000f
        runPhase += dz * 0.58f

        // Smooth lane dash
        val desiredLaneX = (targetLane - 1).toFloat()
        val laneDelta = desiredLaneX - laneX
        laneX += laneDelta * (GameConfig.LANE_SWITCH_SPEED * dt).coerceAtMost(1f)
        cameraTilt += (0f - cameraTilt) * (7.5f * dt).coerceAtMost(1f)

        // Vertical physics
        if (runnerY > 0f || runnerVy > 0f) {
            runnerY += runnerVy * dt
            runnerVy -= GameConfig.GRAVITY * dt
            if (runnerY <= 0f) {
                runnerY = 0f
                runnerVy = 0f
                spawnBurst(laneX, 0.05f, 0f, count = 6, colorHex = 0xFFE5C68BL)
            }
        }

        if (slideTimer > 0f) slideTimer = (slideTimer - dt).coerceAtLeast(0f)
        if (magnetTimer > 0f) magnetTimer = (magnetTimer - dt).coerceAtLeast(0f)
        if (turboTimer > 0f) turboTimer = (turboTimer - dt).coerceAtLeast(0f)
        if (shakeTimer > 0f) shakeTimer = (shakeTimer - dt).coerceAtLeast(0f)
        if (stumbleFlash > 0f) stumbleFlash = (stumbleFlash - dt * 3f).coerceAtLeast(0f)

        // Guardian slowly recedes as player runs cleanly
        guardianProximity = (guardianProximity - dt * 0.03f).coerceIn(0.18f, 0.95f)

        // Advance world entities toward runner
        advanceEntities(dt, dz)

        // Spawn next pattern seamlessly at horizon
        spawnDistanceLeft -= dz
        if (spawnDistanceLeft <= 0f) {
            val spacing = (28f - (worldDistance * 0.012f)).coerceIn(19.5f, 28f)
            spawnPattern(atZ = GameConfig.MAX_Z)
            spawnDistanceLeft = spacing + Random.nextFloat() * 7f
        }

        updateParticles(dt)
        updateFloatingTexts(dt)
    }

    private fun advanceEntities(dt: Float, dz: Float) {
        // Obstacles
        val obsIter = obstacles.listIterator()
        var obsIdx = 0
        while (obsIter.hasNext()) {
            val obs = obsIter.next()
            val nz = obs.z - dz
            if (nz < -6f) {
                obsIter.remove()
                continue
            }
            val updated = obs.copy(z = nz)
            obsIter.set(updated)

            if (!updated.smashed && nz in -1.0f..1.55f) {
                val obsLaneX = (updated.lane - 1).toFloat()
                if (abs(obsLaneX - laneX) < 0.50f) {
                    val hit = when (updated.type) {
                        ObstacleType.LOW_BARRIER -> runnerY < 0.50f
                        ObstacleType.HIGH_ARCH -> !isSliding && runnerY < 1.6f
                        ObstacleType.PILLAR -> true
                    }
                    if (hit) {
                        handleCollision(obsIdx, updated)
                        if (phase == GamePhase.GAME_OVER) return
                    }
                }
            }
            obsIdx++
        }

        // Coins
        val coinIter = coins.listIterator()
        while (coinIter.hasNext()) {
            val c = coinIter.next()
            var nx = c.laneX
            var nh = c.height
            var nz = c.z - dz

            if (nz < -4f || c.collected) {
                coinIter.remove()
                continue
            }

            // Magnet pulls nearby coins smoothly toward the runner!
            if (magnetTimer > 0f && nz in -1f..24f) {
                val pull = (10f * dt).coerceAtMost(1f)
                nx += (laneX - nx) * pull
                nh += (runnerY + 0.5f - nh) * pull
                nz -= dz * 0.45f
            }

            val hitDist = if (magnetTimer > 0f) 0.78f else 0.56f
            val hDiff = abs(nh - (runnerY + (if (isSliding) 0.25f else 0.55f)))
            if (nz in -1.3f..2.1f && abs(nx - laneX) < hitDist && hDiff < 1.15f) {
                coinsCollected++
                pendingHudEvents.add(GameEvent.CoinPicked)
                spawnBurst(nx, nh, 0.2f, count = 6, colorHex = 0xFFFFD54FL)
                if (coinsCollected % 10 == 0) {
                    addFloatingText("+10 COINS!", nx * 0.25f, 0.58f, 0xFFFFD54FL)
                }
                coinIter.remove()
            } else {
                coinIter.set(c.copy(laneX = nx, height = nh, z = nz))
            }
        }

        // Power-ups
        val pIter = powerUps.listIterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            val nz = p.z - dz
            if (nz < -4f || p.collected) {
                pIter.remove()
                continue
            }
            val px = (p.lane - 1).toFloat()
            if (nz in -1.3f..2.0f && abs(px - laneX) < 0.62f && abs(p.height - runnerY) < 1.45f) {
                activatePowerUp(p.type)
                spawnBurst(px, p.height + 0.4f, 0.2f, count = 14, colorHex = powerUpColor(p.type))
                pIter.remove()
            } else {
                pIter.set(p.copy(z = nz))
            }
        }
    }

    private fun handleCollision(obsIndex: Int, obs: Obstacle) {
        if (turboTimer > 0f) {
            obstacles[obsIndex] = obs.copy(smashed = true)
            bonusScore += 25
            shakeTimer = 0.16f
            shakeIntensity = 8f
            spawnBurst((obs.lane - 1).toFloat(), 0.7f, 0.5f, count = 18, colorHex = 0xFFFFB74DL)
            addFloatingText("SMASH +25", (obs.lane - 1) * 0.22f, 0.52f, 0xFFFFD54FL)
            pendingHudEvents.add(GameEvent.ObstacleSmashed)
            return
        }

        if (shieldActive) {
            shieldActive = false
            obstacles[obsIndex] = obs.copy(smashed = true)
            shakeTimer = 0.24f
            shakeIntensity = 12f
            stumbleFlash = 0.8f
            guardianProximity = 0.62f
            spawnBurst((obs.lane - 1).toFloat(), 0.7f, 0.5f, count = 20, colorHex = 0xFF2CE59BL)
            addFloatingText("SHIELD SAVED!", 0f, 0.50f, 0xFF2CE59BL)
            pendingHudEvents.add(GameEvent.ObstacleSmashed)
            return
        }

        // Fatal crash
        phase = GamePhase.GAME_OVER
        deathReason = when (obs.type) {
            ObstacleType.LOW_BARRIER -> "Tripped over a fire barrier! Swipe ↑ to jump."
            ObstacleType.HIGH_ARCH -> "Hit a temple arch! Swipe ↓ to slide."
            ObstacleType.PILLAR -> "Crashed into a stone idol! Swipe ← → to dodge."
        }
        shakeTimer = 0.42f
        shakeIntensity = 20f
        stumbleFlash = 1.0f
        guardianProximity = 0.98f
        spawnBurst(laneX, 0.6f, 0.2f, count = 26, colorHex = 0xFFFF5E63L)
        pendingHudEvents.add(GameEvent.Crashed)
        pendingHudEvents.add(GameEvent.RunEnded(currentScore, worldDistance.toInt(), coinsCollected))
    }

    private fun activatePowerUp(type: PowerUpType) {
        pendingHudEvents.add(GameEvent.PowerUpPicked)
        bonusScore += 30
        when (type) {
            PowerUpType.MAGNET -> {
                magnetTimer = GameConfig.MAGNET_DURATION
                addFloatingText("COIN MAGNET!", 0f, 0.48f, 0xFF42E8FFL)
            }
            PowerUpType.SHIELD -> {
                shieldActive = true
                addFloatingText("SHIELD READY!", 0f, 0.48f, 0xFF2CE59BL)
            }
            PowerUpType.TURBO -> {
                turboTimer = GameConfig.TURBO_DURATION
                addFloatingText("TURBO DASH!", 0f, 0.48f, 0xFFFFC107L)
            }
        }
    }

    private fun spawnPattern(atZ: Float) {
        val roll = Random.nextInt(100)
        val openLane = when {
            Random.nextFloat() < 0.7f -> (0..2).filter { it != lastOpenLane }.random()
            else -> Random.nextInt(3)
        }
        lastOpenLane = openLane

        when {
            // Pattern 1: Single pillar + coin line in open lane
            roll < 22 -> {
                val blocked = (0..2).filter { it != openLane }.random()
                addObstacle(blocked, atZ, ObstacleType.PILLAR)
                spawnCoinLine(openLane, atZ - 4f, count = 4, spacing = 3.1f, height = 0f)
            }
            // Pattern 2: Two pillars leaving one guaranteed open lane
            roll < 40 -> {
                for (l in 0..2) {
                    if (l != openLane) addObstacle(l, atZ, ObstacleType.PILLAR)
                }
                spawnCoinLine(openLane, atZ - 3f, count = 4, spacing = 2.9f, height = 0f)
            }
            // Pattern 3: Low fire barrier with jumping coin arc over it!
            roll < 62 -> {
                val barrierLane = if (Random.nextBoolean()) Random.nextInt(3) else -1
                if (barrierLane == -1) {
                    // Full-width low barrier -> jump!
                    for (l in 0..2) addObstacle(l, atZ, ObstacleType.LOW_BARRIER)
                    spawnCoinArc(openLane, atZ)
                } else {
                    addObstacle(barrierLane, atZ, ObstacleType.LOW_BARRIER)
                    spawnCoinArc(barrierLane, atZ)
                    val altLane = (0..2).first { it != barrierLane }
                    addObstacle(altLane, atZ + 2f, ObstacleType.PILLAR)
                }
            }
            // Pattern 4: High carved arch -> slide under!
            roll < 82 -> {
                val fullWidth = Random.nextFloat() < 0.65f
                if (fullWidth) {
                    for (l in 0..2) addObstacle(l, atZ, ObstacleType.HIGH_ARCH)
                    spawnCoinLine(openLane, atZ - 4f, count = 4, spacing = 2.8f, height = 0f)
                } else {
                    val archLane = Random.nextInt(3)
                    addObstacle(archLane, atZ, ObstacleType.HIGH_ARCH)
                    spawnCoinLine(archLane, atZ - 3f, count = 3, spacing = 2.8f, height = 0f)
                    val pillarLane = (0..2).filter { it != archLane }.random()
                    addObstacle(pillarLane, atZ, ObstacleType.PILLAR)
                }
            }
            // Pattern 5: Slalom combo (pillar then low barrier)
            else -> {
                val firstBlocked = (0..2).filter { it != openLane }.random()
                addObstacle(firstBlocked, atZ, ObstacleType.PILLAR)
                addObstacle(openLane, atZ + 11f, ObstacleType.LOW_BARRIER)
                spawnCoinArc(openLane, atZ + 11f)
            }
        }

        // Occasional power-up floating in the open lane
        if (Random.nextFloat() < 0.16f && powerUps.size < 2) {
            val type = PowerUpType.entries.random()
            powerUps.add(
                PowerUp(
                    id = nextEntityId++,
                    lane = openLane,
                    height = 0.65f,
                    z = atZ - 6f,
                    type = type
                )
            )
        }
    }

    private fun addObstacle(lane: Int, z: Float, type: ObstacleType) {
        obstacles.add(Obstacle(id = nextEntityId++, lane = lane, z = z, type = type))
    }

    private fun spawnCoinLine(lane: Int, startZ: Float, count: Int, spacing: Float, height: Float) {
        val lx = (lane - 1).toFloat()
        for (i in 0 until count) {
            coins.add(
                Coin(
                    id = nextEntityId++,
                    laneX = lx,
                    height = height,
                    z = startZ + i * spacing,
                    phaseOffset = i * 0.55f
                )
            )
        }
    }

    private fun spawnCoinArc(lane: Int, centerZ: Float) {
        val lx = (lane - 1).toFloat()
        val offsets = listOf(-4.5f, -2.2f, 0f, 2.2f, 4.5f)
        val heights = listOf(0.2f, 1.05f, 1.45f, 1.05f, 0.2f)
        for (i in offsets.indices) {
            coins.add(
                Coin(
                    id = nextEntityId++,
                    laneX = lx,
                    height = heights[i],
                    z = centerZ + offsets[i],
                    phaseOffset = i * 0.45f
                )
            )
        }
    }

    private fun spawnBurst(x: Float, y: Float, z: Float, count: Int, colorHex: Long) {
        repeat(count) {
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    z = z,
                    vx = (Random.nextFloat() - 0.5f) * 3.6f,
                    vy = 1.2f + Random.nextFloat() * 3.5f,
                    vz = (Random.nextFloat() - 0.5f) * 4.5f,
                    life = 1f,
                    decay = 1.9f + Random.nextFloat() * 1.4f,
                    size = 3.5f + Random.nextFloat() * 4.5f,
                    colorHex = colorHex
                )
            )
        }
    }

    private fun addFloatingText(text: String, xNorm: Float, yNorm: Float, colorHex: Long) {
        floatingTexts.add(FloatingText(text = text, xNorm = xNorm, yNorm = yNorm, life = 1f, colorHex = colorHex))
    }

    private fun updateParticles(dt: Float) {
        val iter = particles.listIterator()
        while (iter.hasNext()) {
            val p = iter.next()
            val nl = p.life - p.decay * dt
            if (nl <= 0f) {
                iter.remove()
            } else {
                iter.set(
                    p.copy(
                        x = p.x + p.vx * dt,
                        y = (p.y + p.vy * dt).coerceAtLeast(0f),
                        z = p.z + p.vz * dt,
                        vy = p.vy - 9.5f * dt,
                        life = nl
                    )
                )
            }
        }
    }

    private fun updateFloatingTexts(dt: Float) {
        val iter = floatingTexts.listIterator()
        while (iter.hasNext()) {
            val ft = iter.next()
            val nl = ft.life - dt * 1.15f
            if (nl <= 0f) iter.remove()
            else iter.set(ft.copy(yNorm = ft.yNorm - dt * 0.14f, life = nl))
        }
    }

    private fun powerUpColor(type: PowerUpType): Long = when (type) {
        PowerUpType.MAGNET -> 0xFF42E8FFL
        PowerUpType.SHIELD -> 0xFF2CE59BL
        PowerUpType.TURBO -> 0xFFFFC107L
    }

    fun snapshotHud(): HudSnapshot = HudSnapshot(
        phase = phase,
        score = currentScore,
        distanceMeters = worldDistance.toInt(),
        coins = coinsCollected,
        speedKmh = (currentSpeed * 1.15f).toInt(),
        magnetRemaining = magnetTimer,
        shieldActive = shieldActive,
        turboRemaining = turboTimer,
        isNewBest = isNewBest,
        bestScore = bestScores.bestScore,
        bestDistance = bestScores.bestDistance,
        totalCoins = bestScores.totalCoins,
        deathReason = deathReason
    )
}
