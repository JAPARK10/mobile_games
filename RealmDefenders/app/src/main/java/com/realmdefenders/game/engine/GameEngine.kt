package com.realmdefenders.game.engine

import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Events for one-shot effects like sounds.
 */
enum class SoundEvent { SHOOT, HIT, GOLD, WAVE_START, VICTORY, DEFEAT }

/**
 * GameEngine manages the entire state of the running game and exposes it
 * via StateFlow so Compose can observe changes efficiently.
 */
class GameEngine {

    // ── Published state ───────────────────────────────────────────────────────
    data class GameSnapshot(
        val towers: List<TowerEntity> = emptyList(),
        val enemies: List<EnemyEntity> = emptyList(),
        val projectiles: List<ProjectileEntity> = emptyList(),
        val floatingTexts: List<FloatingText> = emptyList(),
        val particles: List<Particle> = emptyList(),
        val gold: Int = 150,
        val lives: Int = 20,
        val score: Int = 0,
        val waveNumber: Int = 1,
        val totalWaves: Int = WAVE_DEFINITIONS.size,
        val state: GameState = GameState.WAVE_PREP,
        val spawnQueue: List<Pair<EnemyType, Float>> = emptyList(),
        val selectedTowerId: Int? = null,
        val selectedTowerType: TowerType? = null,
        val scaledPath: List<Offset> = emptyList(),
        val timeMultiplier: Float = 1f,
        val nextWaveReward: Int = 0,
        val nextWaveEnemies: List<Pair<EnemyType, Int>> = emptyList(),
        // Creative Expansion State
        val ultimateCooldowns: Map<UltimateType, Float> = emptyMap(),
        val energy: Float = 0f,
        val shakeIntensity: Float = 0f,
        val dayNightPhase: Float = 0f, // 0 to 1 (0=midday, 0.5=midnight)
        val difficulty: DifficultyLevel = DifficultyLevel.NORMAL
    )

    private val _state = MutableStateFlow(GameSnapshot())
    val state: StateFlow<GameSnapshot> = _state.asStateFlow()

    private val _events = MutableSharedFlow<SoundEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<SoundEvent> = _events.asSharedFlow()

    var onGameOver: (() -> Unit)? = null

    // internal mutable working copies
    private var towers       = mutableListOf<TowerEntity>()
    private var enemies      = mutableListOf<EnemyEntity>()
    private var projectiles  = mutableListOf<ProjectileEntity>()
    private var floatingTexts= mutableListOf<FloatingText>()
    private var particles    = mutableListOf<Particle>()

    private var gold         = 150
    private var lives        = 20
    private var score        = 0
    private var difficulty   = DifficultyLevel.NORMAL
    private var waveNumber   = 1
    private var gameState    = GameState.WAVE_PREP
    private var timeMultiplier = 1f
 
    private var energy       = 0f
    private var maxEnergy    = 100f
    private var ultimateCooldowns = mutableMapOf<UltimateType, Float>()
    private var shakeIntensity = 0f
    private var dayNightPhase = 0f

    private var nextEntityId = 1
    private fun nextId() = nextEntityId++

    // Wave spawn state
    private var spawnQueue       = mutableListOf<Pair<EnemyType, Float>>()
    private var spawnTimer: Float = 0f
    private var spawnInterval: Float = 1.5f
    private var waveInProgress   = false

    // Scaled path (set when screen size known)
    private var scaledPath: List<Offset> = emptyList()
    private var screenW = 1f
    private var screenH = 1f

    private var selectedTowerId: Int?     = null
    private var selectedTowerType: TowerType? = null

    init {
        restart()
    }

    private fun triggerEffect(event: SoundEvent) {
        _events.tryEmit(event)
    }

    // ── Public API ────────────────────────────────────────────────────────────

    fun setScreenSize(w: Float, h: Float) {
        screenW = w
        screenH = h
        scaledPath = GAME_PATH_NORMALIZED.map { Offset(it.x * w, it.y * h) }
        publishSnapshot()
    }

    fun startWave() {
        val def = WAVE_DEFINITIONS.getOrNull(waveNumber - 1) ?: return
        
        // Linear difficulty scaling: 1x at Wave 1 to 3x at Wave 10
        // m = 1.0 + (w - 1) * (2.0 / (total - 1))
        val total = WAVE_DEFINITIONS.size.toFloat()
        val waveMult = 1f + (waveNumber - 1) * (2f / (total - 1f).coerceAtLeast(1f))
        
        // Difficulty level scaling
        val diffMult = if (difficulty == DifficultyLevel.HARD) 1.4f else if (difficulty == DifficultyLevel.INSANE) 2.0f else 1.0f
        
        val effectiveMult = waveMult * diffMult

        for ((type, count) in def.enemies) {
            repeat((count * diffMult).toInt()) { 
                spawnQueue.add(type to effectiveMult) 
            }
        }
        spawnQueue.shuffle()
        
        if (waveNumber > 1) gold += (30 * difficulty.hpMultiplier).toInt() // Small bonus for each wave sent
        waveNumber++ // Increment immediately so next click sends the next wave
        spawnTimer = 0f
        spawnInterval = def.spawnInterval * difficulty.spawnRateMultiplier
        waveInProgress = true
        gameState = GameState.PLAYING
        triggerEffect(SoundEvent.WAVE_START)
        publishSnapshot()
    }

    fun placeTower(position: Offset, type: TowerType): Boolean {
        if (gold < type.cost) return false
        // Snap to grid removed - place exactly where tapped
        if (!isValidPlacement(position)) return false
        gold -= type.cost
        towers.add(TowerEntity(nextId(), type, position))
        publishSnapshot()
        return true
    }

    fun upgradeTower(towerId: Int, branch: TowerType? = null): Boolean {
        val t = towers.find { it.id == towerId } ?: return false
        if (!t.canUpgrade()) return false
        if (gold < t.upgradeCost) return false
        
        gold -= t.upgradeCost
        val idx = towers.indexOf(t)
        val nextLevel = t.level + 1
        
        // Specialization branch applied at transition to Lvl 3
        val spec = if (nextLevel == 3) branch else t.specialization
        towers[idx] = t.copy(level = nextLevel, specialization = spec)
        
        publishSnapshot()
        return true
    }

    fun useUltimate(type: UltimateType): Boolean {
        if (ultimateCooldowns.getOrDefault(type, 0f) > 0f) return false
        if (energy < type.cost) return false
        
        energy -= type.cost
        when (type) {
            UltimateType.METEOR -> {
                enemies.forEach { 
                    if (it.alive) {
                        it.hp -= 350f
                        spawnParticles(it.position, 0xFFF97316, 8)
                    }
                }
                shakeIntensity = 25f
            }
            UltimateType.FREEZE -> {
                enemies.forEach { it.slowTimer = 5f }
                shakeIntensity = 8f
            }
            UltimateType.GOLD_RUSH -> {
                gold += 250
                triggerEffect(SoundEvent.GOLD)
            }
        }
        ultimateCooldowns[type] = type.cooldown
        publishSnapshot()
        return true
    }

    fun sellTower(towerId: Int) {
        val t = towers.find { it.id == towerId } ?: return
        gold += t.sellValue
        towers.remove(t)
        if (selectedTowerId == towerId) selectedTowerId = null
        publishSnapshot()
    }

    fun selectTower(towerId: Int?) {
        if (selectedTowerId != towerId) {
            selectedTowerId = towerId
            publishSnapshot()
        }
    }

    fun selectTowerType(type: TowerType?) {
        if (selectedTowerType != type) {
            selectedTowerType = type
            selectedTowerId = null
            publishSnapshot()
        }
    }

    fun togglePause() {
        gameState = when (gameState) {
            GameState.PLAYING -> GameState.PAUSED
            GameState.PAUSED  -> GameState.PLAYING
            else -> gameState
        }
        publishSnapshot()
    }

    fun setSpeed(speed: Float) {
        timeMultiplier = speed
        publishSnapshot()
    }

    fun setDifficulty(level: DifficultyLevel) {
        difficulty = level
        publishSnapshot()
    }

    fun restart() {
        towers.clear(); enemies.clear(); projectiles.clear()
        floatingTexts.clear(); particles.clear(); spawnQueue.clear()
        gold = difficulty.startingGold
        lives = difficulty.startingLives
        score = 0; waveNumber = 1
        gameState = GameState.WAVE_PREP
        waveInProgress = false
        selectedTowerId = null; selectedTowerType = null
        publishSnapshot()
    }

    // ── Game Loop ─────────────────────────────────────────────────────────────

    fun update(dt: Float) {
        if (gameState != GameState.PLAYING) return
        if (scaledPath.isEmpty()) return

        // Update Juice
        shakeIntensity = (shakeIntensity - dt * 50f).coerceAtLeast(0f)
        dayNightPhase = (dayNightPhase + dt * 0.01f) % 1.0f
        
        // Update Energy & Cooldowns
        energy = (energy + dt * 4f).coerceAtMost(maxEnergy)
        ultimateCooldowns.keys.toList().forEach { type ->
            val cd = ultimateCooldowns[type] ?: 0f
            if (cd > 0f) ultimateCooldowns[type] = cd - dt
        }

        val scaledDt = dt * timeMultiplier
        var dtClamped = scaledDt.coerceAtMost(0.1f) // cap to avoid physics explosions at high speed

        spawnEnemies(dtClamped)
        moveEnemies(dtClamped)
        updateTowers(dtClamped)
        moveProjectiles(dtClamped)
        updateParticles(dtClamped)
        updateFloatingTexts(dtClamped)
        checkWaveCompletion()
        publishSnapshot()
    }

    // ── Spawn ─────────────────────────────────────────────────────────────────

    private fun spawnEnemies(dt: Float) {
        if (spawnQueue.isEmpty()) return
        spawnTimer -= dt
        if (spawnTimer <= 0f) {
            val (type, waveMult) = spawnQueue.removeAt(0)
            val startPos = scaledPath.firstOrNull() ?: return
            
            val scaledHp = type.maxHp * waveMult
            val scaledSpeed = type.speed * (1f + (waveMult - 1f) * 0.2f) // Speed scales slower (max 1.4x at 3x HP)
            
            enemies.add(EnemyEntity(
                id = nextId(),
                type = type,
                position = startPos,
                maxHp = scaledHp,
                baseSpeed = scaledSpeed,
                waveMultiplier = waveMult
            ))
            
            spawnTimer = spawnInterval * difficulty.spawnRateMultiplier
        }
    }

    // ── Helper: Cache squared ranges ──────────────────────────────────────────
    private val towerRangeSquared = mutableMapOf<Int, Float>()
    private fun getRangeSq(tower: TowerEntity): Float {
        val r = tower.range
        return r * r
    }

    // ── Enemy movement along path ─────────────────────────────────────────────

    private fun moveEnemies(dt: Float) {
        val toRemove = mutableListOf<EnemyEntity>()
        for (enemy in enemies) {
            if (!enemy.alive) { toRemove.add(enemy); continue }
            if (enemy.slowTimer > 0) enemy.slowTimer -= dt

            // Creative Expansion: Special Behaviors
            if (enemy.type == EnemyType.HEALER) {
                // Throttle healing to every ~0.2s instead of every frame
                if (System.currentTimeMillis() % 200 < 50) {
                    enemies.forEach { other ->
                        if (other.alive && other != enemy && (other.position - enemy.position).getDistanceSq() < 19600f) { // 140^2
                            other.hp = (other.hp + dt * 25f).coerceAtMost(other.type.maxHp)
                        }
                    }
                }
            }
            if (enemy.type == EnemyType.BLINKER) {
                if (Random.nextFloat() < 0.008f) { // Random blink forward
                    enemy.pathIndex = (enemy.pathIndex + 1).coerceAtMost(scaledPath.size - 2)
                    enemy.position = scaledPath[enemy.pathIndex]
                }
            }

            // Move along path segments
            var distLeft = enemy.speed * dt
            while (distLeft > 0f && enemy.pathIndex < scaledPath.size - 1) {
                val target = scaledPath[enemy.pathIndex + 1]
                val dir    = Offset(target.x - enemy.position.x, target.y - enemy.position.y)
                val dist   = dir.getDistance()
                if (dist <= distLeft) {
                    enemy.position = target
                    enemy.pathIndex++
                    distLeft -= dist
                } else {
                    val n = dir.normalize()
                    enemy.position = Offset(
                        enemy.position.x + n.x * distLeft,
                        enemy.position.y + n.y * distLeft
                    )
                    distLeft = 0f
                }
            }
            
            // Reached the end
            if (enemy.pathIndex >= scaledPath.size - 1) {
                lives--
                enemy.alive = false
                toRemove.add(enemy)
                spawnParticles(enemy.position, 0xFFEF4444, 10)
                if (lives <= 0 && gameState == GameState.PLAYING) {
                    lives = 0
                    gameState = GameState.DEFEAT
                    onGameOver?.invoke()
                }
            }
        }
        enemies.removeAll(toRemove)
    }

    // ── Tower shooting ────────────────────────────────────────────────────────

    private fun updateTowers(dt: Float) {
        for (i in towers.indices) {
            val tower = towers[i]
            val newCd = (tower.cooldown - dt).coerceAtLeast(0f)
            towers[i] = tower.copy(cooldown = newCd)
            
            if (newCd > 0f) continue

            if (tower.type == TowerType.LIGHTNING) {
                shootLightning(towers[i])
            } else {
                // Optimized targeting: Check if old target is still valid
                var target = enemies.find { it.id == tower.targetId && it.alive && it.position.distanceToSq(tower.position) <= getRangeSq(tower) }
                
                // If no valid target, find a new one
                if (target == null) {
                    target = findTarget(tower)
                    if (target != null) {
                        towers[i] = towers[i].copy(targetId = target.id)
                    } else {
                        towers[i] = towers[i].copy(targetId = null)
                        continue
                    }
                }

                val proj = ProjectileEntity(
                    id        = nextId(),
                    towerId   = tower.id,
                    towerType = tower.type,
                    targetId  = target.id,
                    position  = tower.position,
                    damage    = towers[i].damage
                )
                projectiles.add(proj)
                triggerEffect(SoundEvent.SHOOT)
                towers[i] = towers[i].copy(cooldown = 1f / towers[i].fireRate)
            }
        }
    }

    private fun shootLightning(tower: TowerEntity) {
        val rangeSq = getRangeSq(tower)
        val targets = enemies
            .filter { it.alive && it.position.distanceToSq(tower.position) <= rangeSq }
            .sortedByDescending { it.hp }
            .take(3)
        if (targets.isEmpty()) return
        for (t in targets) {
            applyDamage(t, tower.damage * 0.7f)
        }
        triggerEffect(SoundEvent.SHOOT)
        targets.firstOrNull()?.let { spawnParticles(it.position, 0xFFFFE135, 8) }
        val idx = towers.indexOf(tower)
        if (idx != -1) towers[idx] = tower.copy(cooldown = 1f / tower.fireRate)
    }

    private fun findTarget(tower: TowerEntity): EnemyEntity? {
        val rangeSq = getRangeSq(tower)
        return enemies
            .filter { it.alive && it.position.distanceToSq(tower.position) <= rangeSq }
            .maxByOrNull { it.pathIndex * 10000 + it.hp } // furthest along path
    }

    // ── Projectile movement ───────────────────────────────────────────────────

    private fun moveProjectiles(dt: Float) {
        val toRemove = mutableListOf<ProjectileEntity>()
        for (proj in projectiles) {
            if (!proj.alive) { toRemove.add(proj); continue }
            val target = enemies.find { it.id == proj.targetId && it.alive }
            if (target == null) { toRemove.add(proj); continue }

            val dir  = Offset(target.position.x - proj.position.x, target.position.y - proj.position.y)
            val dist = dir.getDistance()
            val speed = proj.towerType.projectileSpeed

            if (dist <= speed * dt + target.size * 0.5f) {
                // Hit!
                val dmg = if (proj.towerType == TowerType.CANNON) {
                    // splash
                    val splashTargets = enemies.filter {
                        it.alive && it.position.distanceToSq(target.position) <= 4900f // 70^2
                    }
                    splashTargets.forEach { applyDamage(it, proj.damage * 0.6f) }
                    proj.damage
                } else proj.damage

                if (proj.towerType == TowerType.FROST) target.slowTimer = 2.5f
                applyDamage(target, dmg)
                triggerEffect(SoundEvent.HIT)
                spawnParticles(target.position, proj.towerType.color, 6)
                proj.alive = false
                toRemove.add(proj)
            } else {
                val n = dir.normalize()
                proj.position = Offset(
                    proj.position.x + n.x * speed * dt,
                    proj.position.y + n.y * speed * dt
                )
            }
        }
        projectiles.removeAll(toRemove)
    }

    // ── Damage / death ────────────────────────────────────────────────────────

    private fun applyDamage(enemy: EnemyEntity, dmg: Float) {
        enemy.hp -= dmg
        if (enemy.hp <= 0f && enemy.alive) {
            enemy.alive = false
            val reward = (enemy.type.reward * difficulty.hpMultiplier).toInt() // Reward scales slightly with difficulty HP
            gold += reward
            score += reward * 15
            energy = (energy + 3f * difficulty.speedMultiplier).coerceAtMost(maxEnergy) // Energy regen
            
            triggerEffect(SoundEvent.GOLD)
            floatingTexts.add(FloatingText(
                nextId(), "+${reward}g", enemy.position, isGold = true
            ))
            spawnParticles(enemy.position, enemy.type.color, (10 * difficulty.hpMultiplier).toInt())
        }
    }

    // ── Particles & FX ───────────────────────────────────────────────────────

    private fun spawnParticles(pos: Offset, color: Long, count: Int) {
        repeat(count) {
            val angle = Random.nextFloat() * 6.28f
            val speed = Random.nextFloat() * 180f + 60f
            particles.add(Particle(
                id       = nextId(),
                position = pos,
                velocity = Offset(cos(angle) * speed, sin(angle) * speed),
                color    = color,
                size     = Random.nextFloat() * 6f + 4f,
                life     = Random.nextFloat() * 0.5f + 0.4f
            ))
        }
    }

    private fun updateParticles(dt: Float) {
        val dead = mutableListOf<Particle>()
        for (p in particles) {
            p.life -= dt * 1.6f
            if (p.life <= 0f) { dead.add(p); continue }
            p.position = Offset(p.position.x + p.velocity.x * dt, p.position.y + p.velocity.y * dt)
            p.velocity = Offset(p.velocity.x * 0.92f, p.velocity.y * 0.92f)
            p.size *= 0.97f
        }
        particles.removeAll(dead)
    }

    private fun updateFloatingTexts(dt: Float) {
        val dead = mutableListOf<FloatingText>()
        for (ft in floatingTexts) {
            ft.life -= dt * 1.2f
            if (ft.life <= 0f) { dead.add(ft); continue }
            ft.alpha = ft.life.coerceIn(0f, 1f)
            ft.position = Offset(ft.position.x, ft.position.y - 55f * dt)
        }
        floatingTexts.removeAll(dead)
    }

    // ── Wave completion ────────────────────────────────────────────────────────

    private fun checkWaveCompletion() {
        if (!waveInProgress) return
        if (spawnQueue.isNotEmpty()) return
        if (enemies.any { it.alive }) return
        
        // Only trigger victory if NO MORE WAVES left
        if (waveNumber > WAVE_DEFINITIONS.size) {
            waveInProgress = false
            if (gameState == GameState.PLAYING) {
                gameState = GameState.VICTORY
                onGameOver?.invoke()
            }
        } else {
            // In Infinite Flow, we don't reset to WAVE_PREP automatically
            // unless we want to pause. The user said "never pauses".
            // So we just keep waveInProgress = true or false as a flag, 
            // but the game continues in PLAYING state.
        }
    }

    // ── Grid & placement helpers ───────────────────────────────────────────────

    private val cellSize = 64f

    private fun snapToGrid(pos: Offset): Offset {
        val col = (pos.x / cellSize).toInt()
        val row = (pos.y / cellSize).toInt()
        return Offset(col * cellSize + cellSize / 2f, row * cellSize + cellSize / 2f)
    }

    private fun isValidPlacement(pos: Offset): Boolean {
        // Must not overlap path (using safety margin for tower base)
        val towerRadius = 24f
        val pathRadius = 26f // half of path width
        for (i in 0 until scaledPath.size - 1) {
            val a = scaledPath[i]; val b = scaledPath[i + 1]
            if (distToSegment(pos, a, b) < (towerRadius + pathRadius)) return false
        }
        // Must not overlap existing tower
        val minTowerDist = 45f
        if (towers.any { it.position.distanceTo(pos) < minTowerDist }) return false
        // Must be within screen
        if (pos.x < 0 || pos.x > screenW || pos.y < 0 || pos.y > screenH) return false
        return true
    }

    private fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
        val ab = Offset(b.x - a.x, b.y - a.y)
        val ap = Offset(p.x - a.x, p.y - a.y)
        val t  = ((ap.x * ab.x + ap.y * ab.y) / (ab.x * ab.x + ab.y * ab.y + 1e-6f)).coerceIn(0f, 1f)
        val closest = Offset(a.x + ab.x * t, a.y + ab.y * t)
        return p.distanceTo(closest)
    }

    // ── Snapshot publisher ────────────────────────────────────────────────────

    private var lastPublishedTime = 0L
    private fun publishSnapshot() {
        val now = System.currentTimeMillis()
        // Throttle snapshots slightly (max ~60 FPS update to UI state)
        // This reduces list cloning and GC pressure
        if (now - lastPublishedTime < 14) return 
        lastPublishedTime = now

        val nextWave = WAVE_DEFINITIONS.getOrNull(waveNumber - 1)
        _state.value = GameSnapshot(
            towers         = towers.toList(),
            enemies        = enemies.toList(),
            projectiles    = projectiles.toList(),
            floatingTexts  = floatingTexts.toList(),
            particles      = particles.toList(),
            gold           = gold,
            lives          = lives,
            score          = score,
            waveNumber     = waveNumber,
            totalWaves     = WAVE_DEFINITIONS.size,
            state          = gameState,
            spawnQueue     = spawnQueue.toList(),
            selectedTowerId    = selectedTowerId,
            selectedTowerType  = selectedTowerType,
            scaledPath     = scaledPath.toList(),
            timeMultiplier = timeMultiplier,
            nextWaveReward = nextWave?.totalReward ?: 0,
            nextWaveEnemies = nextWave?.enemies ?: emptyList(),
            ultimateCooldowns = ultimateCooldowns.toMap(),
            energy = energy,
            shakeIntensity = shakeIntensity,
            dayNightPhase = dayNightPhase,
            difficulty = difficulty
        )
    }
}

private fun Offset.getDistance(): Float = sqrt(x * x + y * y)
private fun Offset.getDistanceSq(): Float = x * x + y * y

fun Offset.distanceToSq(other: Offset): Float {
    val dx = x - other.x
    val dy = y - other.y
    return dx * dx + dy * dy
}

private fun sqrt(x: Float): Float = kotlin.math.sqrt(x)
