package com.realmdefenders.game.engine

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.realmdefenders.game.data.GameDatabase
import com.realmdefenders.game.data.PlayerProgress
import com.realmdefenders.game.ui.audio.AudioManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.util.Log

class GameViewModel(application: Application) : AndroidViewModel(application) {
    init {
        Log.d("RealmDefenders", "GameViewModel: init")
    }

    private val db = try {
        Log.d("RealmDefenders", "GameViewModel: Initializing Database...")
        GameDatabase.getInstance(application)
    } catch (t: Throwable) {
        Log.e("RealmDefenders", "GameViewModel: DB Initialization FAILED", t)
        null
    }
    private val dao = try {
        db?.playerProgressDao()
    } catch (t: Throwable) {
        Log.e("RealmDefenders", "GameViewModel: DAO Acquisition FAILED", t)
        null
    }
    private val audioManager = try {
        Log.d("RealmDefenders", "GameViewModel: Initializing AudioManager...")
        AudioManager(application)
    } catch (t: Throwable) {
        Log.e("RealmDefenders", "GameViewModel: AudioManager Init FAILED", t)
        null
    }

    val engine = GameEngine()
    val state  = engine.state

    private var hasSavedStats = false

    init {
        Log.d("RealmDefenders", "GameViewModel: init block start")
        // Handle Game Events (Sounds)
        viewModelScope.launch {
            Log.d("RealmDefenders", "GameViewModel: starting sound event collection")
            engine.events.collect { event ->
                Log.d("RealmDefenders", "GameViewModel: sound event received: $event")
                when (event) {
                    SoundEvent.SHOOT      -> audioManager?.playShoot()
                    SoundEvent.HIT        -> audioManager?.playHit()
                    SoundEvent.GOLD       -> audioManager?.playGold()
                    SoundEvent.WAVE_START -> audioManager?.playWaveStart()
                    SoundEvent.VICTORY    -> { /* Add specific sound if needed */ }
                    SoundEvent.DEFEAT     -> { /* Add specific sound if needed */ }
                }
            }
        }

        engine.onGameOver = {
            Log.d("RealmDefenders", "GameViewModel: onGameOver triggered")
            if (!hasSavedStats) {
                saveStats()
                hasSavedStats = true
            }
        }
        // Initial high score load (best effort)
        viewModelScope.launch {
            Log.d("RealmDefenders", "GameViewModel: Loading player progress...")
            dao?.getProgress()?.first()?.let {
                Log.d("RealmDefenders", "GameViewModel: Progress loaded - high score: ${it.highScore}")
            }
        }
        Log.d("RealmDefenders", "GameViewModel: init block end")
    }

    private var loopJob: Job? = null
    private var lastTime: Long = 0L
    private var currentW: Float = 0f
    private var currentH: Float = 0f

    fun onScreenReady(w: Float, h: Float) {
        Log.d("RealmDefenders", "GameViewModel: onScreenReady $w x $h")
        if (currentW == w && currentH == h && loopJob?.isActive == true) return
        currentW = w
        currentH = h
        engine.setScreenSize(w, h)
        startLoop()
    }

    private fun startLoop() {
        Log.d("RealmDefenders", "GameViewModel: startLoop")
        loopJob?.cancel()
        lastTime = System.nanoTime()
        loopJob = viewModelScope.launch {
            while (isActive) {
                val now = System.nanoTime()
                val dt  = ((now - lastTime) / 1_000_000_000f)
                lastTime = now
                engine.update(dt)
                delay(16L) // ~60 fps cap
            }
        }
    }

    fun onTap(pos: Offset) {
        val snap = state.value
        when {
            snap.selectedTowerType != null -> {
                engine.placeTower(pos, snap.selectedTowerType)
                engine.selectTowerType(null)
            }
            snap.selectedTowerId != null -> {
                // Deselect if tapping elsewhere
                val tower = snap.towers.find { it.id == snap.selectedTowerId }
                if (tower == null || pos.distanceTo(tower.position) > 60f) {
                    engine.selectTower(null)
                }
            }
            else -> {
                val tapped = snap.towers.minByOrNull { it.position.distanceTo(pos) }
                if (tapped != null && pos.distanceTo(tapped.position) < 60f) {
                    engine.selectTower(tapped.id)
                }
            }
        }
    }

    fun startWave()          = engine.startWave()
    fun togglePause()        = engine.togglePause()
    fun restart() {
        hasSavedStats = false
        engine.restart()
    }
    fun selectTowerType(t: TowerType?) = engine.selectTowerType(t)
    fun upgradeTower(id: Int, branch: TowerType? = null) = engine.upgradeTower(id, branch)
    fun sellTower(id: Int)    = engine.sellTower(id)
    fun selectTower(id: Int?) = engine.selectTower(id)
    fun setSpeed(speed: Float) = engine.setSpeed(speed)
    fun setDifficulty(level: DifficultyLevel) = engine.setDifficulty(level)
    fun useUltimate(type: UltimateType) = engine.useUltimate(type)

    // ── Persistence ─────────────────────────────────────────────────────────────

    fun saveStats() {
        val snap = state.value
        viewModelScope.launch {
            val current = dao?.getProgressOnce() ?: PlayerProgress()
            val updated = current.copy(
                highScore = maxOf(current.highScore, snap.score),
                highestWave = maxOf(current.highestWave, snap.waveNumber),
                totalGamesPlayed = current.totalGamesPlayed + 1,
                totalEnemiesDefeated = current.totalEnemiesDefeated + (snap.score / 10) // Approx
            )
            dao?.upsert(updated)
        }
    }

    override fun onCleared() {
        super.onCleared()
        loopJob?.cancel()
        audioManager?.release()
    }
}
