package com.antigravity.templedash.game

enum class GamePhase {
    TITLE,
    PLAYING,
    PAUSED,
    GAME_OVER
}

enum class ObstacleType {
    LOW_BARRIER, // Jump over
    HIGH_ARCH,   // Slide under
    PILLAR       // Dodge left/right
}

enum class PowerUpType {
    MAGNET,
    SHIELD,
    TURBO
}

data class Obstacle(
    val id: Int,
    val lane: Int,          // 0 = left, 1 = center, 2 = right
    val z: Float,           // depth ahead of runner (0 = player, 100 = horizon)
    val type: ObstacleType,
    val smashed: Boolean = false
)

data class Coin(
    val id: Int,
    val laneX: Float,       // -1f..1f smooth world lane (supports magnet pull!)
    val height: Float,      // 0f = ground, ~1.1f = jump arc
    val z: Float,
    val collected: Boolean = false,
    val phaseOffset: Float = 0f
)

data class PowerUp(
    val id: Int,
    val lane: Int,
    val height: Float,
    val z: Float,
    val type: PowerUpType,
    val collected: Boolean = false
)

data class Particle(
    val x: Float,           // normalized lane space or screen-relative offset
    val y: Float,           // world height above ground
    val z: Float,
    val vx: Float,
    val vy: Float,
    val vz: Float,
    val life: Float,        // 1f -> 0f
    val decay: Float,
    val size: Float,
    val colorHex: Long
)

data class FloatingText(
    val text: String,
    val xNorm: Float,       // -1f..1f across screen width
    val yNorm: Float,       // 0f..1f down screen
    val life: Float,        // 1f -> 0f
    val colorHex: Long
)

data class DustMote(
    val x: Float,           // 0f..1f screen normalized
    val y: Float,           // 0f..1f screen normalized
    val speed: Float,
    val size: Float,
    val alpha: Float
)

data class HighScores(
    val bestScore: Int = 0,
    val bestDistance: Int = 0,
    val totalCoins: Int = 0
)

data class HudSnapshot(
    val phase: GamePhase = GamePhase.TITLE,
    val score: Int = 0,
    val distanceMeters: Int = 0,
    val coins: Int = 0,
    val speedKmh: Int = 24,
    val magnetRemaining: Float = 0f,
    val shieldActive: Boolean = false,
    val turboRemaining: Float = 0f,
    val isNewBest: Boolean = false,
    val bestScore: Int = 0,
    val bestDistance: Int = 0,
    val totalCoins: Int = 0,
    val deathReason: String = ""
)

object GameConfig {
    const val FOCAL_LENGTH = 15f
    const val MAX_Z = 98f
    const val BASE_SPEED = 24f        // world units / sec
    const val MAX_SPEED = 56f
    const val TURBO_BONUS = 18f
    const val GRAVITY = 38f
    const val JUMP_VELOCITY = 14.5f
    const val SLIDE_DURATION = 0.72f
    const val MAGNET_DURATION = 8.0f
    const val TURBO_DURATION = 4.5f
    const val LANE_SWITCH_SPEED = 13.5f
}
