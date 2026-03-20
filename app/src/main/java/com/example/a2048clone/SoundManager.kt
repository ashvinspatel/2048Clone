package com.example.a2048clone

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log

class SoundManager(private val context: Context) {

    private var soundPool: SoundPool? = null
    private var moveSoundId = 0
    private var mergeSoundId = 0
    private var winSoundId = 0
    private var gameOverSoundId = 0
    private var newGameSoundId = 0

    private var soundsLoaded = false
    private var isMuted = false

    init {
        // Create SoundPool with modern AudioAttributes
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(5)
            .setAudioAttributes(audioAttributes)
            .build()

        // Set listener to know when sounds are loaded
        soundPool?.setOnLoadCompleteListener { _, _, status ->
            if (status == 0) {
                soundsLoaded = true
                Log.d("SoundManager", "Sounds loaded successfully")
            }
        }

        // Load sounds
        loadSounds()
    }

    private fun loadSounds() {
        try {
            // Load your sound files from res/raw
            // Make sure these file names match what you added to res/raw/
            moveSoundId = soundPool?.load(context, R.raw.merge, 1) ?: 0
            mergeSoundId = soundPool?.load(context, R.raw.move, 1) ?: 0
            winSoundId = soundPool?.load(context, R.raw.win, 1) ?: 0
            gameOverSoundId = soundPool?.load(context, R.raw.gameover, 1) ?: 0
            newGameSoundId = soundPool?.load(context, R.raw.newgame, 1) ?: 0

            Log.d("SoundManager", "Sounds loaded: move=$moveSoundId, merge=$mergeSoundId")
        } catch (e: Exception) {
            Log.e("SoundManager", "Error loading sounds: ${e.message}")
        }
    }

    fun playMoveSound() {
        playSound(moveSoundId)
    }

    fun playMergeSound() {
        playSound(mergeSoundId)
    }

    fun playWinSound() {
        playSound(winSoundId)
    }

    fun playGameOverSound() {
        playSound(gameOverSoundId)
    }

    fun playNewGameSound() {
        playSound(newGameSoundId)
    }

    private fun playSound(soundId: Int) {
        if (isMuted) return

        if (soundsLoaded && soundId != 0) {
            soundPool?.play(soundId, 1.0f, 1.0f, 0, 0, 1.0f)
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
    }

    fun toggleMute(): Boolean {
        isMuted = !isMuted
        return isMuted
    }

    fun release() {
        soundPool?.release()
        soundPool = null
    }
}