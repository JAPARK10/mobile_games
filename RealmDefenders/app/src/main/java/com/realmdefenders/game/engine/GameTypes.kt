package com.realmdefenders.game.engine

import androidx.compose.ui.geometry.Offset
import kotlin.math.sqrt

// ── Enums ─────────────────────────────────────────────────────────────────────

enum class TowerType(
    val displayName: String,
    val cost: Int,
    val damage: Float,
    val range: Float,
    val fireRate: Float,   // attacks per second
    val projectileSpeed: Float,
    val color: Long,
    val emoji: String,
    val description: String
) {
    ARCHER(
        "Archer", 75, 20f, 180f, 1.2f, 350f,
        0xFFFFD700, "🏹", "Fast, reliable arrows"
    ),
    MAGE(
        "Mage", 150, 60f, 220f, 0.7f, 280f,
        0xFF8B5CF6, "🔮", "Powerful magic bolts"
    ),
    CANNON(
        "Cannon", 200, 120f, 150f, 0.5f, 220f,
        0xFFFF6B35, "💣", "Explosive splash damage"
    ),
    FROST(
        "Frost", 125, 30f, 200f, 0.9f, 300f,
        0xFF38BDF8, "❄️", "Slows enemies"
    ),
    LIGHTNING(
        "Lightning", 250, 80f, 250f, 1.0f, 0f,
        0xFFFFE135, "⚡", "Chains between enemies"
    ),

    // ── Branching Specializations (Level 3+) ──
    SNIPER(
        "Sniper", 300, 200f, 400f, 0.4f, 800f,
        0xFF1E3A8A, "🎯", "Massive single-target damage"
    ),
    RANGER(
        "Ranger", 250, 30f, 200f, 3.5f, 450f,
        0xFF166534, "🏹", "Extreme fire rate"
    ),
    INFERNO(
        "Inferno", 400, 150f, 180f, 0.6f, 250f,
        0xFF7C2D12, "🔥", "Burns enemies over time"
    ),
    TESLA(
        "Tesla", 350, 100f, 160f, 2.0f, 0f,
        0xFFEAB308, "⚡", "Supercharged chain lightning"
    ),
    MORTAR(
        "Mortar", 300, 180f, 200f, 0.4f, 180f,
        0xFF451A03, "💣", "Heavy long-range shells"
    )
}

enum class UltimateType(val displayName: String, val cost: Int, val cooldown: Float, val emoji: String, val color: Long) {
    METEOR("Meteor Strike", 50, 30f, "☄️", 0xFFF97316),
    FREEZE("Time Freeze", 40, 45f, "❄️", 0xFF38BDF8),
    GOLD_RUSH("Gold Rush", 60, 60f, "✨", 0xFFFBBF24)
}

enum class EnemyType(
    val displayName: String,
    val maxHp: Float,
    val speed: Float,
    val reward: Int,
    val color: Long,
    val emoji: String,
    val size: Float
) {
    GOBLIN("Goblin",  80f,  90f, 10, 0xFF4ADE80, "👺", 28f),
    ORC(   "Orc",    200f,  55f, 20, 0xFF86EFAC, "👹", 36f),
    TROLL( "Troll",  500f,  35f, 50, 0xFF166534, "🧌", 46f),
    DRAGON("Dragon", 900f,  70f, 100,0xFFEF4444, "🐉", 54f),
    WRAITH("Wraith", 150f, 100f, 30, 0xFFE879F9, "👻", 30f),
    HEALER("Shaman", 300f,  45f, 60, 0xFFC084FC, "🔮", 35f),
    BLINKER("Void Walker", 250f, 75f, 80, 0xFF3B82F6, "🧿", 32f)
}

enum class GameState { MENU, WAVE_PREP, PLAYING, PAUSED, VICTORY, DEFEAT }

enum class DifficultyLevel(
    val displayName: String,
    val startingGold: Int,
    val startingLives: Int,
    val hpMultiplier: Float,
    val speedMultiplier: Float,
    val spawnRateMultiplier: Float, // < 1 means faster spawn
    val color: Long
) {
    EASY("Easy", 250, 30, 0.7f, 0.8f, 1.2f, 0xFF4ADE80),
    NORMAL("Normal", 150, 20, 1.0f, 1.0f, 1.0f, 0xFF60A5FA),
    HARD("Hard", 80, 15, 1.6f, 1.3f, 0.7f, 0xFFF97316),
    INSANE("Insane", 40, 10, 2.5f, 1.6f, 0.5f, 0xFFEF4444)
}

// ── Data Classes ──────────────────────────────────────────────────────────────

data class TowerEntity(
    val id: Int,
    val type: TowerType,
    var position: Offset,
    var level: Int = 1,
    var cooldown: Float = 0f,
    var targetId: Int? = null,
    var specialization: TowerType? = null
) {
    val damage: Float get() = type.damage * level
    val range: Float  get() = type.range + (level - 1) * 20f
    val fireRate: Float get() = type.fireRate * (1f + (level - 1) * 0.15f)
    val upgradeCost: Int get() = if (level < 3) (type.cost * (1f + level * 0.5f)).toInt() else 0
    val sellValue: Int  get() = (type.cost * level * 0.6f).toInt()
    fun canUpgrade() = level < 3
}

data class EnemyEntity(
    val id: Int,
    val type: EnemyType,
    var position: Offset,
    val maxHp: Float,
    val baseSpeed: Float,
    var hp: Float = maxHp,
    var pathIndex: Int = 0,
    var pathProgress: Float = 0f,
    var slowTimer: Float = 0f,
    var alive: Boolean = true,
    val waveMultiplier: Float = 1f
) {
    val speed: Float get() = baseSpeed * if (slowTimer > 0) 0.45f else 1f
    val hpPercent: Float get() = (hp / maxHp).coerceIn(0f, 1f)
    val size: Float get() = type.size
}

data class ProjectileEntity(
    val id: Int,
    val towerId: Int,
    val towerType: TowerType,
    val targetId: Int,
    var position: Offset,
    val damage: Float,
    var alive: Boolean = true
)

data class FloatingText(
    val id: Int,
    val text: String,
    var position: Offset,
    val color: Long = 0xFFFFFFFF,
    var alpha: Float = 1f,
    var life: Float = 1f,
    val isGold: Boolean = false
)

data class Particle(
    val id: Int,
    var position: Offset,
    var velocity: Offset,
    var life: Float = 1f,
    val color: Long,
    var size: Float = 8f
)

data class WaveDefinition(
    val enemies: List<Pair<EnemyType, Int>>,  // (type, count)
    val spawnInterval: Float = 1.5f
) {
    val totalReward: Int get() = enemies.sumOf { it.first.reward * it.second }
}

// ── Path definition ───────────────────────────────────────────────────────────
// Normalized [0,1] coordinates; scaled to screen at runtime
val GAME_PATH_NORMALIZED: List<Offset> = listOf(
    Offset(0.00f, 0.20f),
    Offset(0.15f, 0.20f),
    Offset(0.15f, 0.55f),
    Offset(0.35f, 0.55f),
    Offset(0.35f, 0.25f),
    Offset(0.55f, 0.25f),
    Offset(0.55f, 0.70f),
    Offset(0.75f, 0.70f),
    Offset(0.75f, 0.35f),
    Offset(1.00f, 0.35f)
)

// ── Wave catalogue ────────────────────────────────────────────────────────────
val WAVE_DEFINITIONS: List<WaveDefinition> = listOf(
    WaveDefinition(listOf(EnemyType.GOBLIN to 8), 1.8f),
    WaveDefinition(listOf(EnemyType.GOBLIN to 10, EnemyType.ORC to 3), 1.5f),
    WaveDefinition(listOf(EnemyType.ORC to 6, EnemyType.WRAITH to 4), 1.4f),
    WaveDefinition(listOf(EnemyType.GOBLIN to 12, EnemyType.ORC to 5, EnemyType.TROLL to 1), 1.2f),
    WaveDefinition(listOf(EnemyType.WRAITH to 8, EnemyType.ORC to 6), 1.1f),
    WaveDefinition(listOf(EnemyType.TROLL to 3, EnemyType.GOBLIN to 15, EnemyType.WRAITH to 5), 1.0f),
    WaveDefinition(listOf(EnemyType.DRAGON to 1, EnemyType.ORC to 8), 1.3f),
    WaveDefinition(listOf(EnemyType.DRAGON to 2, EnemyType.TROLL to 3, EnemyType.WRAITH to 6), 0.9f),
    WaveDefinition(listOf(EnemyType.GOBLIN to 20, EnemyType.ORC to 10, EnemyType.TROLL to 4), 0.8f),
    WaveDefinition(listOf(EnemyType.DRAGON to 3, EnemyType.TROLL to 5, EnemyType.WRAITH to 8), 0.7f)
)

// ── Math helpers ──────────────────────────────────────────────────────────────
fun Offset.distanceTo(other: Offset): Float {
    val dx = x - other.x
    val dy = y - other.y
    return sqrt(dx * dx + dy * dy)
}

fun Offset.normalize(): Offset {
    val len = sqrt(x * x + y * y)
    return if (len == 0f) Offset.Zero else Offset(x / len, y / len)
}
