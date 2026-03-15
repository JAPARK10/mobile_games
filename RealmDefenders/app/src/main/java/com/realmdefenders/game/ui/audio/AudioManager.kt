package com.realmdefenders.game.ui.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.realmdefenders.game.R

class AudioManager(context: Context) {
    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(5)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    // Sound IDs (placeholders until R.raw assets are added)
    private var shootSound: Int = -1
    private var hitSound: Int = -1
    private var goldSound: Int = -1
    private var waveStartSound: Int = -1

    init {
        // Example loading logic (commented out as raw resources don't exist yet)
        // shootSound = soundPool.load(context, R.raw.shoot, 1)
    }

    fun playShoot() = play(shootSound)
    fun playHit() = play(hitSound)
    fun playGold() = play(goldSound)
    fun playWaveStart() = play(waveStartSound)

    private fun play(soundId: Int) {
        if (soundId != -1) {
            soundPool.play(soundId, 1f, 1f, 1, 0, 1f)
        }
    }

    fun release() {
        soundPool.release()
    }
}
