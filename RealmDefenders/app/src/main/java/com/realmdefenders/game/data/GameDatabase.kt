package com.realmdefenders.game.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

// ── Entity ────────────────────────────────────────────────────────────────────

@Entity(tableName = "player_progress")
data class PlayerProgress(
    @PrimaryKey val id: Int = 1,
    val highScore: Int = 0,
    val highestWave: Int = 0,
    val totalGamesPlayed: Int = 0,
    val totalEnemiesDefeated: Int = 0
)

// ── DAO ────────────────────────────────────────────────────────────────────────

@Dao
interface PlayerProgressDao {
    @Query("SELECT * FROM player_progress WHERE id = 1")
    fun getProgress(): Flow<PlayerProgress?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: PlayerProgress)

    @Query("SELECT * FROM player_progress WHERE id = 1")
    suspend fun getProgressOnce(): PlayerProgress?
}

// ── Database ──────────────────────────────────────────────────────────────────

@Database(entities = [PlayerProgress::class], version = 1, exportSchema = false)
abstract class GameDatabase : RoomDatabase() {
    abstract fun playerProgressDao(): PlayerProgressDao

    companion object {
        @Volatile
        private var INSTANCE: GameDatabase? = null

        fun getInstance(context: Context): GameDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    GameDatabase::class.java,
                    "realm_defenders.db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
